package com.putonaclinic.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PatientDao {
    @Query("SELECT * FROM patients ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Patient>>

    @Query("SELECT * FROM patients WHERE id = :id")
    suspend fun get(id: Long): Patient?

    @Query("SELECT * FROM patients WHERE phone = :phone LIMIT 1")
    suspend fun findByPhone(phone: String): Patient?

    @Query("SELECT phone FROM patients")
    suspend fun allPhones(): List<String>

    @Upsert
    suspend fun upsert(patient: Patient): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(patients: List<Patient>): List<Long>

    @Delete
    suspend fun delete(patient: Patient)
}

@Dao
interface LabDao {
    @Query(
        """
        SELECT l.id, l.name, l.phone, l.contactPerson,
               COUNT(i.id) AS invoiceCount,
               COALESCE(SUM(i.amountMinor), 0) AS totalMinor,
               COALESCE(SUM(CASE WHEN i.paid = 0 THEN i.amountMinor ELSE 0 END), 0) AS unpaidMinor
        FROM labs l LEFT JOIN lab_invoices i ON i.labId = l.id
        GROUP BY l.id ORDER BY l.name COLLATE NOCASE
        """
    )
    fun observeWithTotals(): Flow<List<LabWithTotals>>

    @Query("SELECT * FROM labs ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Lab>>

    @Query("SELECT * FROM labs WHERE id = :id")
    fun observe(id: Long): Flow<Lab?>

    @Upsert
    suspend fun upsert(lab: Lab): Long

    @Delete
    suspend fun delete(lab: Lab)

    @Query("SELECT * FROM lab_invoices WHERE labId = :labId ORDER BY dateEpochDay DESC")
    fun observeInvoices(labId: Long): Flow<List<LabInvoice>>

    @Upsert
    suspend fun upsertInvoice(invoice: LabInvoice): Long

    @Update
    suspend fun updateInvoice(invoice: LabInvoice)

    @Delete
    suspend fun deleteInvoice(invoice: LabInvoice)

    @Query("SELECT dateEpochDay, amountMinor FROM lab_invoices")
    fun observeInvoiceAmounts(): Flow<List<DatedAmount>>
}

@Dao
interface FinanceDao {
    @Query("SELECT * FROM expenses ORDER BY dateEpochDay DESC, id DESC")
    fun observeExpenses(): Flow<List<Expense>>

    @Query("SELECT * FROM incomes ORDER BY dateEpochDay DESC, id DESC")
    fun observeIncomes(): Flow<List<Income>>

    @Upsert
    suspend fun upsertExpense(expense: Expense): Long

    @Upsert
    suspend fun upsertIncome(income: Income): Long

    @Delete
    suspend fun deleteExpense(expense: Expense)

    @Delete
    suspend fun deleteIncome(income: Income)

    @Query("SELECT dateEpochDay, amountMinor FROM expenses")
    fun observeExpenseAmounts(): Flow<List<DatedAmount>>

    @Query("SELECT dateEpochDay, amountMinor FROM incomes")
    fun observeIncomeAmounts(): Flow<List<DatedAmount>>
}

@Dao
interface AppointmentDao {
    @Query("SELECT * FROM appointments WHERE startMillis >= :fromMillis AND startMillis < :toMillis ORDER BY startMillis")
    fun observeBetween(fromMillis: Long, toMillis: Long): Flow<List<Appointment>>

    @Query("SELECT * FROM appointments WHERE id = :id")
    suspend fun get(id: Long): Appointment?

    @Upsert
    suspend fun upsert(appointment: Appointment): Long

    @Delete
    suspend fun delete(appointment: Appointment)

    @Query("UPDATE appointments SET reminderSentAt = :at WHERE id = :id")
    suspend fun markReminderSent(id: Long, at: Long)
}
