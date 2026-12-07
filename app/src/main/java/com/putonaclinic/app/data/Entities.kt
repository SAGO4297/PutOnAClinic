package com.putonaclinic.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * All money values are stored in minor units (paise / cents) to avoid floating point errors.
 * Calendar dates are stored as epoch days (LocalDate.toEpochDay()), date-times as epoch millis.
 */

@Entity(tableName = "patients", indices = [Index(value = ["phone"])])
data class Patient(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Normalised phone, e.g. +919876543210. Used to match WhatsApp bookings later. */
    val phone: String,
    val email: String = "",
    val notes: String = "",
    /** Where the record came from: MANUAL, CONTACTS, WHATSAPP. */
    val source: String = SOURCE_MANUAL,
    val createdAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val SOURCE_MANUAL = "MANUAL"
        const val SOURCE_CONTACTS = "CONTACTS"
        const val SOURCE_WHATSAPP = "WHATSAPP"
    }
}

@Entity(tableName = "labs")
data class Lab(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val contactPerson: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
)

@Entity(
    tableName = "lab_invoices",
    foreignKeys = [
        ForeignKey(entity = Lab::class, parentColumns = ["id"], childColumns = ["labId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("labId"), Index("dateEpochDay")],
)
data class LabInvoice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val labId: Long,
    val invoiceNumber: String = "",
    val description: String = "",
    val patientName: String = "",
    val amountMinor: Long,
    val dateEpochDay: Long,
    val paid: Boolean = false,
)

@Entity(tableName = "expenses", indices = [Index("dateEpochDay")])
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val description: String = "",
    val amountMinor: Long,
    val dateEpochDay: Long,
)

@Entity(tableName = "incomes", indices = [Index("dateEpochDay")])
data class Income(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val source: String,
    val patientName: String = "",
    val description: String = "",
    val amountMinor: Long,
    val dateEpochDay: Long,
)

@Entity(
    tableName = "appointments",
    foreignKeys = [
        ForeignKey(entity = Patient::class, parentColumns = ["id"], childColumns = ["patientId"], onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index("patientId"), Index("startMillis"), Index(value = ["remoteId"], unique = true)],
)
data class Appointment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val patientId: Long?,
    /** Denormalised so the calendar still shows something if the patient is deleted. */
    val patientName: String,
    val patientPhone: String,
    val startMillis: Long,
    val durationMinutes: Int = 15,
    val notes: String = "",
    /** SCHEDULED, COMPLETED, CANCELLED. */
    val status: String = STATUS_SCHEDULED,
    /** MANUAL or WHATSAPP. */
    val source: String = Patient.SOURCE_MANUAL,
    val reminderSentAt: Long? = null,
    /** Firestore document id once the appointment is synced with the cloud (WhatsApp bookings, or pushed from the app). */
    val remoteId: String? = null,
) {
    companion object {
        const val STATUS_SCHEDULED = "SCHEDULED"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}

/** A dated money movement, used to build the income vs expense chart. */
data class DatedAmount(val dateEpochDay: Long, val amountMinor: Long)

data class LabWithTotals(
    val id: Long,
    val name: String,
    val phone: String,
    val contactPerson: String,
    val invoiceCount: Int,
    val totalMinor: Long,
    val unpaidMinor: Long,
)

/** A visiting specialist doctor (e.g. a dermatologist who comes in on Saturdays). */
@Entity(tableName = "specialists")
data class Specialist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val specialty: String = "",
    val phone: String = "",
    val email: String = "",
    /** Usual fee the clinic pays per visit, pre-filled when a visit is added. */
    val defaultFeeMinor: Long = 0,
    val notes: String = "",
)

/**
 * One visit of a specialist to the clinic. The fee is what the clinic pays the specialist,
 * so it counts as an expense on the visit date (cancelled visits are excluded).
 */
@Entity(
    tableName = "specialist_visits",
    foreignKeys = [
        ForeignKey(entity = Specialist::class, parentColumns = ["id"], childColumns = ["specialistId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("specialistId"), Index("startMillis")],
)
data class SpecialistVisit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val specialistId: Long,
    val startMillis: Long,
    val durationMinutes: Int = 120,
    val feeMinor: Long = 0,
    val paid: Boolean = false,
    val cancelled: Boolean = false,
    val notes: String = "",
)

data class VisitWithSpecialist(
    @androidx.room.Embedded val visit: SpecialistVisit,
    val specialistName: String,
    val specialty: String,
    val specialistPhone: String,
)

data class VisitFee(val startMillis: Long, val feeMinor: Long)

data class SpecialistWithTotals(
    val id: Long,
    val name: String,
    val specialty: String,
    val phone: String,
    val visitCount: Int,
    val totalFeeMinor: Long,
    val unpaidMinor: Long,
)
