package com.putonaclinic.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Builds a database exactly as version 1 of the app created it, then opens it with the current
 * app. Room re-checks every table after migrating, so a wrong migration fails this test
 * instead of crashing the doctor's phone (or wiping their data).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationTest {

    private val v1Schema = listOf(
        "CREATE TABLE IF NOT EXISTS `patients` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL, `notes` TEXT NOT NULL, `source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_patients_phone` ON `patients` (`phone`)",
        "CREATE TABLE IF NOT EXISTS `labs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `contactPerson` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL, `address` TEXT NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `lab_invoices` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `labId` INTEGER NOT NULL, `invoiceNumber` TEXT NOT NULL, `description` TEXT NOT NULL, `patientName` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `dateEpochDay` INTEGER NOT NULL, `paid` INTEGER NOT NULL, FOREIGN KEY(`labId`) REFERENCES `labs`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX IF NOT EXISTS `index_lab_invoices_labId` ON `lab_invoices` (`labId`)",
        "CREATE INDEX IF NOT EXISTS `index_lab_invoices_dateEpochDay` ON `lab_invoices` (`dateEpochDay`)",
        "CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `category` TEXT NOT NULL, `description` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `dateEpochDay` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_expenses_dateEpochDay` ON `expenses` (`dateEpochDay`)",
        "CREATE TABLE IF NOT EXISTS `incomes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `source` TEXT NOT NULL, `patientName` TEXT NOT NULL, `description` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `dateEpochDay` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_incomes_dateEpochDay` ON `incomes` (`dateEpochDay`)",
        "CREATE TABLE IF NOT EXISTS `appointments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `patientId` INTEGER, `patientName` TEXT NOT NULL, `patientPhone` TEXT NOT NULL, `startMillis` INTEGER NOT NULL, `durationMinutes` INTEGER NOT NULL, `notes` TEXT NOT NULL, `status` TEXT NOT NULL, `source` TEXT NOT NULL, `reminderSentAt` INTEGER, FOREIGN KEY(`patientId`) REFERENCES `patients`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
        "CREATE INDEX IF NOT EXISTS `index_appointments_patientId` ON `appointments` (`patientId`)",
        "CREATE INDEX IF NOT EXISTS `index_appointments_startMillis` ON `appointments` (`startMillis`)",
    )

    @Test
    fun migrateFromV1KeepsDataAndAddsNewTables() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()

        SQLiteDatabase.openOrCreateDatabase(file, null).use { raw ->
            v1Schema.forEach { raw.execSQL(it) }
            raw.execSQL("INSERT INTO patients (name, phone, email, notes, source, createdAt) VALUES ('Asha', '+919876543210', '', '', 'MANUAL', 0)")
            raw.execSQL("INSERT INTO appointments (patientId, patientName, patientPhone, startMillis, durationMinutes, notes, status, source, reminderSentAt) VALUES (1, 'Asha', '+919876543210', 5000, 15, '', 'SCHEDULED', 'MANUAL', NULL)")
            raw.execSQL("INSERT INTO incomes (source, patientName, description, amountMinor, dateEpochDay) VALUES ('Consultation', 'Asha', '', 50000, 20000)")
            raw.version = 1
        }

        val db = ClinicDatabase.create(context, name)
        try {
            runBlocking {
                assertEquals("Asha", db.patientDao().findByPhone("+919876543210")?.name)
                assertEquals(1, db.financeDao().observeIncomes().first().size)

                val specialistId = db.specialistDao().upsert(Specialist(name = "Dr. Rao", specialty = "Dermatology", defaultFeeMinor = 300000))
                db.specialistDao().upsertVisit(SpecialistVisit(specialistId = specialistId, startMillis = 1_000L, feeMinor = 300000))
                val visits = db.specialistDao().observeVisitsBetween(0, 10_000).first()
                assertEquals("Dr. Rao", visits.single().specialistName)
                assertEquals(300000L, db.specialistDao().observeVisitFees().first().single().feeMinor)

                // v3: existing appointments survive and can be linked to a cloud document.
                val appt = db.appointmentDao().unsyncedFrom(0).single()
                db.appointmentDao().setRemoteId(appt.id, "app-test")
                assertEquals("Asha", db.appointmentDao().findByRemoteId("app-test")?.patientName)
            }
        } finally {
            db.close()
        }
    }
}
