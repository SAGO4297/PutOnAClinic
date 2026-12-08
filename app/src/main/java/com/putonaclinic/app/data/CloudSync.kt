package com.putonaclinic.app.data

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Keeps the local calendar in step with the cloud (Firestore `appointments`), which is where the
 * WhatsApp booking server writes. Room stays the source the UI reads from, so the app still works offline.
 *
 * - Pull: every booking from 30 days ago onwards is copied into Room. New phone numbers become patients.
 * - Push: appointments made or changed in the app are written to Firestore, so WhatsApp can't book
 *   a slot the doctor already filled and the server can send automatic reminders for them too.
 *
 * Sign-in is with Google or a phone number (SMS code), so it works again on a new phone with no
 * passwords. Firestore rules only let emails / phone numbers listed in settings/clinic read or write.
 */
class CloudSync(
    private val context: Context,
    db: ClinicDatabase,
    private val scope: CoroutineScope,
    /** Clinic and doctor name from the app's settings, used when a new clinic is created in the cloud. */
    private val clinicDefaults: () -> Pair<String, String>,
) {

    sealed interface State {
        /** This build has no google-services.json, so there is nothing to sync with. */
        data object NotConfigured : State
        data object SignedOut : State
        /** [account] is the Google email or the phone number used to sign in. */
        data class SignedIn(
            val account: String,
            val uid: String,
            val problem: String? = null,
            /** Null until the server has told us which clinic this account belongs to. */
            val clinicId: String? = null,
            val whatsappNumber: String = "",
            val whatsappConnected: Boolean = false,
        ) : State
    }

    private val apptDao = db.appointmentDao()
    private val patientDao = db.patientDao()
    private val applyLock = Mutex()

    private val configured = FirebaseApp.getApps(context).isNotEmpty()
    private val auth: FirebaseAuth? = if (configured) FirebaseAuth.getInstance() else null
    private val firestore: FirebaseFirestore? = if (configured) FirebaseFirestore.getInstance() else null
    private val functions: FirebaseFunctions? = if (configured) FirebaseFunctions.getInstance(REGION) else null
    private var registration: ListenerRegistration? = null

    /** clinics/{clinicId} for the signed-in doctor; appointments sync under it. */
    @Volatile private var clinicPath: String? = null

    private val _state = MutableStateFlow<State>(if (configured) State.SignedOut else State.NotConfigured)
    val state: StateFlow<State> = _state.asStateFlow()

    fun start() {
        val auth = auth ?: return
        auth.addAuthStateListener { a ->
            val user = a.currentUser
            if (user == null) {
                stopListening()
                clinicPath = null
                _state.value = State.SignedOut
            } else {
                val current = _state.value
                if (current !is State.SignedIn || current.uid != user.uid) {
                    _state.value = State.SignedIn(user.email?.takeIf { it.isNotBlank() } ?: user.phoneNumber.orEmpty(), user.uid)
                    scope.launch { loadClinic() }
                }
            }
        }
    }

    /** Shows the phone's Google accounts and signs in with the one chosen. Returns an error message, or null. */
    suspend fun signInWithGoogle(activity: Activity): String? {
        val auth = auth ?: return NOT_SET_UP
        val clientId = webClientId()
            ?: return "Google sign-in isn't switched on yet. Enable Google in Firebase Authentication and update google-services.json."
        val option = GetGoogleIdOption.Builder()
            .setServerClientId(clientId)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(true)
            .build()
        return try {
            val result = CredentialManager.create(activity)
                .getCredential(activity, GetCredentialRequest.Builder().addCredentialOption(option).build())
            val credential = result.credential
            if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                return "That account type isn't supported. Please choose a Google account."
            }
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            null
        } catch (e: GetCredentialCancellationException) {
            null
        } catch (e: NoCredentialException) {
            "No Google account on this phone. Add one in the phone's Settings, or sign in with your phone number."
        } catch (e: Exception) {
            e.message ?: "Google sign-in failed"
        }
    }

    /**
     * Texts a one-time code to [phoneE164] (e.g. +919876543210). On many phones Android reads the SMS
     * and signs in by itself; otherwise [codeSent] gives the id to pass to [confirmCode].
     */
    fun sendCode(activity: Activity, phoneE164: String, codeSent: (verificationId: String) -> Unit, onError: (String) -> Unit) {
        val auth = auth ?: return onError(NOT_SET_UP)
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                auth.signInWithCredential(credential).addOnFailureListener { onError(it.message ?: "Sign-in failed") }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                onError(e.message ?: "Couldn't send the code")
            }

            override fun onCodeSent(verificationId: String, token: PhoneAuthProvider.ForceResendingToken) {
                codeSent(verificationId)
            }
        }
        PhoneAuthProvider.verifyPhoneNumber(
            PhoneAuthOptions.newBuilder(auth)
                .setPhoneNumber(phoneE164)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)
                .build(),
        )
    }

    /** Signs in with the 6-digit SMS code. Returns an error message, or null. */
    suspend fun confirmCode(verificationId: String, code: String): String? {
        val auth = auth ?: return NOT_SET_UP
        if (code.length < 6) return "Enter the 6-digit code"
        return try {
            auth.signInWithCredential(PhoneAuthProvider.getCredential(verificationId, code)).await()
            null
        } catch (e: Exception) {
            e.message ?: "That code didn't work"
        }
    }

    /** OAuth client id that the google-services plugin generates once Google sign-in is enabled. */
    private fun webClientId(): String? {
        val res = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        return if (res == 0) null else context.getString(res).ifBlank { null }
    }

    /** Restarts syncing after a problem, and refreshes the clinic's WhatsApp status (e.g. after connecting). */
    fun retry() {
        if (auth?.currentUser != null) {
            clearProblem()
            scope.launch { loadClinic() }
        }
    }

    /** Asks the server which clinic this account belongs to (it creates one the first time), then starts syncing. */
    private suspend fun loadClinic() {
        val fns = functions ?: return
        try {
            val (clinicName, doctorName) = clinicDefaults()
            val result = fns.getHttpsCallable("myClinic")
                .call(mapOf("clinicName" to clinicName, "doctorName" to doctorName)).await()
            val data = result.getData() as? Map<*, *> ?: error("Unexpected reply from the server")
            val clinicId = data["clinicId"] as? String ?: error("The server didn't return a clinic")
            clinicPath = "clinics/$clinicId"
            val current = _state.value
            if (current is State.SignedIn) {
                _state.value = current.copy(
                    problem = null,
                    clinicId = clinicId,
                    whatsappNumber = data["whatsappNumber"] as? String ?: "",
                    whatsappConnected = data["whatsappConnected"] as? Boolean ?: false,
                )
            }
            stopListening()
            startListening()
        } catch (e: Exception) {
            report(e)
        }
    }

    /** Returns the link to Meta's signup page for this clinic, or throws with a readable message. */
    suspend fun whatsAppSignupUrl(): String {
        val fns = functions ?: error(NOT_SET_UP)
        val result = fns.getHttpsCallable("startWhatsAppSignup").call(emptyMap<String, Any>()).await()
        return (result.getData() as? Map<*, *>)?.get("url") as? String ?: error("The server didn't return a link")
    }

    fun signOut() {
        auth?.signOut()
    }

    /** Sends an appointment saved in the app to the cloud. Does nothing when not signed in. */
    fun push(appointment: Appointment) {
        val fs = firestore ?: return
        val base = clinicPath ?: return
        if (auth?.currentUser == null) return
        scope.launch {
            try {
                val remoteId = appointment.remoteId ?: "app-${UUID.randomUUID()}"
                val data = mutableMapOf<String, Any?>(
                    "id" to remoteId,
                    "patientName" to appointment.patientName,
                    "patientPhone" to appointment.patientPhone,
                    "startMillis" to appointment.startMillis,
                    "durationMinutes" to appointment.durationMinutes,
                    "status" to appointment.status,
                    "source" to appointment.source,
                    "notes" to appointment.notes,
                    "reminderSentAt" to appointment.reminderSentAt,
                )
                if (appointment.remoteId == null) {
                    data["createdAt"] = System.currentTimeMillis()
                    apptDao.setRemoteId(appointment.id, remoteId)
                }
                fs.collection("$base/$APPOINTMENTS").document(remoteId).set(data, SetOptions.merge()).await()
            } catch (e: Exception) {
                report(e)
            }
        }
    }

    /** A deleted appointment is cancelled in the cloud, which frees the slot for WhatsApp booking. */
    fun cancelRemote(appointment: Appointment) {
        val fs = firestore ?: return
        val remoteId = appointment.remoteId ?: return
        val base = clinicPath ?: return
        if (auth?.currentUser == null) return
        scope.launch {
            try {
                fs.collection("$base/$APPOINTMENTS").document(remoteId).update("status", Appointment.STATUS_CANCELLED).await()
            } catch (e: Exception) {
                report(e)
            }
        }
    }

    private fun startListening() {
        val fs = firestore ?: return
        val base = clinicPath ?: return
        if (registration != null) return
        val from = System.currentTimeMillis() - PAST_WINDOW_MILLIS
        registration = fs.collection("$base/$APPOINTMENTS")
            .whereGreaterThanOrEqualTo("startMillis", from)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    // Firestore stops a listener after an error; Settings offers "Try again".
                    stopListening()
                    report(error)
                    return@addSnapshotListener
                }
                clearProblem()
                val changes = snapshot?.documentChanges.orEmpty()
                    .filter { it.type != DocumentChange.Type.REMOVED && !it.document.metadata.hasPendingWrites() }
                    .map { it.document.id to it.document.data }
                if (changes.isNotEmpty()) scope.launch { changes.forEach { (id, data) -> applyRemote(id, data) } }
            }
        // Appointments made in the app before sign-in go up once, so they block those WhatsApp slots.
        scope.launch {
            apptDao.unsyncedFrom(System.currentTimeMillis()).forEach { push(it) }
        }
    }

    private fun stopListening() {
        registration?.remove()
        registration = null
    }

    private suspend fun applyRemote(remoteId: String, data: Map<String, Any?>) = applyLock.withLock {
        val phone = data["patientPhone"] as? String ?: return@withLock
        val startMillis = (data["startMillis"] as? Number)?.toLong() ?: return@withLock
        val name = (data["patientName"] as? String).orEmpty().ifBlank { phone }
        val status = data["status"] as? String ?: Appointment.STATUS_SCHEDULED
        val existing = apptDao.findByRemoteId(remoteId)
        // A booking cancelled before this phone ever saw it doesn't need to appear.
        if (existing == null && status == Appointment.STATUS_CANCELLED) return@withLock

        val patientId = existing?.patientId ?: (
            patientDao.findByPhone(phone)
                ?: Patient(name = name, phone = phone, source = Patient.SOURCE_WHATSAPP).let { it.copy(id = patientDao.upsert(it)) }
            ).id

        val merged = (existing ?: Appointment(patientId = patientId, patientName = name, patientPhone = phone, startMillis = startMillis))
            .copy(
                patientId = patientId,
                patientName = name,
                patientPhone = phone,
                startMillis = startMillis,
                durationMinutes = (data["durationMinutes"] as? Number)?.toInt() ?: existing?.durationMinutes ?: 15,
                notes = data["notes"] as? String ?: existing?.notes.orEmpty(),
                status = status,
                source = data["source"] as? String ?: Patient.SOURCE_WHATSAPP,
                reminderSentAt = (data["reminderSentAt"] as? Number)?.toLong() ?: existing?.reminderSentAt,
                remoteId = remoteId,
            )
        if (merged != existing) apptDao.upsert(merged)
        Unit
    }

    private fun report(e: Exception) {
        Log.w(TAG, "Cloud sync problem", e)
        val message = if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            "This account can't open the clinic's bookings. Tap Try again; if it keeps happening, ask the clinic owner to add your email or number."
        } else if (e is FirebaseFunctionsException && e.code == FirebaseFunctionsException.Code.NOT_FOUND) {
            "The clinic server is out of date. Deploy the latest functions, then tap Try again."
        } else {
            e.message ?: "Sync failed"
        }
        val current = _state.value
        if (current is State.SignedIn) _state.value = current.copy(problem = message)
    }

    private fun clearProblem() {
        val current = _state.value
        if (current is State.SignedIn && current.problem != null) _state.value = current.copy(problem = null)
    }

    private companion object {
        const val TAG = "CloudSync"
        const val NOT_SET_UP = "Cloud sync isn't set up in this version of the app"
        const val APPOINTMENTS = "appointments"
        const val REGION = "asia-south1"
        const val PAST_WINDOW_MILLIS = 30L * 24 * 60 * 60 * 1000
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) {
            @Suppress("UNCHECKED_CAST")
            cont.resume(task.result as T)
        } else {
            cont.resumeWithException(task.exception ?: IllegalStateException("Firebase request failed"))
        }
    }
}
