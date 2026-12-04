package com.putonaclinic.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [Patient::class, Lab::class, LabInvoice::class, Expense::class, Income::class, Appointment::class],
    version = 1,
    exportSchema = true,
)
abstract class ClinicDatabase : RoomDatabase() {
    abstract fun patientDao(): PatientDao
    abstract fun labDao(): LabDao
    abstract fun financeDao(): FinanceDao
    abstract fun appointmentDao(): AppointmentDao

    companion object {
        fun create(context: Context): ClinicDatabase =
            Room.databaseBuilder(context, ClinicDatabase::class.java, "clinic.db").build()
    }
}
