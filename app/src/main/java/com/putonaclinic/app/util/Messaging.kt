package com.putonaclinic.app.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.putonaclinic.app.domain.PhoneNumbers

/**
 * Phase 1 reminders: open the phone's SMS app or WhatsApp with the message already filled in,
 * so the doctor just taps Send. No backend or API keys required.
 * Phase 2 will add fully automatic reminders through the WhatsApp Cloud API / an SMS gateway.
 */
object Messaging {
    fun openSms(context: Context, phone: String, message: String): Boolean {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone)))
            .putExtra("sms_body", message)
        return launch(context, intent, "No SMS app found")
    }

    fun openWhatsApp(context: Context, phone: String, message: String): Boolean {
        if (!PhoneNumbers.isValid(phone)) {
            Toast.makeText(context, "$phone doesn't look like a valid mobile number. Fix it in Patients first.", Toast.LENGTH_LONG).show()
            return false
        }
        val uri = Uri.parse("https://wa.me/" + PhoneNumbers.waId(phone) + "?text=" + Uri.encode(message))
        return launch(context, Intent(Intent.ACTION_VIEW, uri), "WhatsApp is not installed")
    }

    fun dial(context: Context, phone: String): Boolean =
        launch(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone))), "No phone app found")

    private fun launch(context: Context, intent: Intent, error: String): Boolean = try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
        false
    }
}
