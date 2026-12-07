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

    @Query("SELECT * FROM appointments WHERE remoteId = :remoteId LIMIT 1")
    suspend fun findByRemoteId(remoteId: String): Appointment?

    @Query("UPDATE appointments SET remoteId = :remoteId WHERE id = :id")
    suspend fun setRemoteId(id: Long, remoteId: String)

    /** Upcoming appointments made in the app before cloud sync was switched on. */
    @Query("SELECT * FROM appointments WHERE remoteId IS NULL AND status = 'SCHEDULED' AND startMillis >= :fromMillis")
    suspend fun unsyncedFrom(fromMillis: Long): List<Appointment>
}

@Dao
interface SpecialistDao {
    @Query(
        """
        SELECT s.id, s.name, s.specialty, s.phone,
               COUNT(v.id) AS visitCount,
               COALESCE(SUM(v.feeMinor), 0) AS totalFeeMinor,
               COALESCE(SUM(CASE WHEN v.paid = 0 THEN v.feeMinor ELSE 0 END), 0) AS unpaidMinor
        FROM specialists s LEFT JOIN specialist_visits v ON v.specialistId = s.id AND v.cancelled = 0
        GROUP BY s.id ORDER BY s.name COLLATE NOCASE
        """
    )
    fun observeWithTotals(): Flow<List<SpecialistWithTotals>>

    @Query("SELECT * FROM specialists ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Specialist>>

    @Query("SELECT * FROM specialists WHERE id = :id")
    fun observe(id: Long): Flow<Specialist?>

    @Upsert
    suspend fun upsert(specialist: Specialist): Long

    @Delete
    suspend fun delete(specialist: Specialist)

    @Query(
        """
        SELECT v.*, s.name AS specialistName, s.specialty AS specialty, s.phone AS specialistPhone
        FROM specialist_visits v JOIN specialists s ON s.id = v.specialistId
        WHERE v.startMillis >= :fromMillis AND v.startMillis < :toMillis
        ORDER BY v.startMillis
        """
    )
    fun observeVisitsBetween(fromMillis: Long, toMillis: Long): Flow<List<VisitWithSpecialist>>

    @Query(
        """
        SELECT v.*, s.name AS specialistName, s.specialty AS specialty, s.phone AS specialistPhone
        FROM specialist_visits v JOIN specialists s ON s.id = v.specialistId
        WHERE v.specialistId = :specialistId ORDER BY v.startMillis DESC
        """
    )
    fun observeVisitsFor(specialistId: Long): Flow<List<VisitWithSpecialist>>

    @Upsert
    suspend fun upsertVisit(visit: SpecialistVisit): Long

    @Delete
    suspend fun deleteVisit(visit: SpecialistVisit)

    @Query("SELECT startMillis, feeMinor FROM specialist_visits WHERE cancelled = 0")
    fun observeVisitFees(): Flow<List<VisitFee>>
}
