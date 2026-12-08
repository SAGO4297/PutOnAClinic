package com.putonaclinic.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ReminderMessage {
    private val dateFmt = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
    private val timeFmt = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

    /** Fills {patient}, {doctor}, {clinic}, {date} and {time} placeholders in the template. */
    fun build(
        template: String,
        patientName: String,
        doctorName: String,
        clinicName: String,
        startMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val dt = Instant.ofEpochMilli(startMillis).atZone(zone)
        return template
            .replace("{patient}", patientName)
            .replace("{doctor}", doctorName.ifBlank { "the doctor" })
            .replace("{clinic}", clinicName.ifBlank { "our clinic" })
            .replace("{date}", dt.format(dateFmt))
            .replace("{time}", dt.format(timeFmt))
    }
}
