package com.putonaclinic.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Patient::class, Lab::class, LabInvoice::class, Expense::class, Income::class, Appointment::class,
        Specialist::class, SpecialistVisit::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class ClinicDatabase : RoomDatabase() {
    abstract fun patientDao(): PatientDao
    abstract fun labDao(): LabDao
    abstract fun financeDao(): FinanceDao
    abstract fun appointmentDao(): AppointmentDao
    abstract fun specialistDao(): SpecialistDao

    companion object {
        /** v2: visiting specialists and their visits. Existing data is kept. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `specialists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `specialty` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL, " +
                        "`defaultFeeMinor` INTEGER NOT NULL, `notes` TEXT NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `specialist_visits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`specialistId` INTEGER NOT NULL, `startMillis` INTEGER NOT NULL, `durationMinutes` INTEGER NOT NULL, " +
                        "`feeMinor` INTEGER NOT NULL, `paid` INTEGER NOT NULL, `cancelled` INTEGER NOT NULL, `notes` TEXT NOT NULL, " +
                        "FOREIGN KEY(`specialistId`) REFERENCES `specialists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_specialist_visits_specialistId` ON `specialist_visits` (`specialistId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_specialist_visits_startMillis` ON `specialist_visits` (`startMillis`)")
            }
        }

        val MIGRATIONS = arrayOf(MIGRATION_1_2)

        fun create(context: Context, name: String = "clinic.db"): ClinicDatabase =
            Room.databaseBuilder(context, ClinicDatabase::class.java, name)
                .addMigrations(*MIGRATIONS)
                .build()
    }
}
