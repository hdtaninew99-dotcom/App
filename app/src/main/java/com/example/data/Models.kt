package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole {
    ADMIN,
    EMPLOYEE;

    companion object {
        fun fromRaw(raw: String?): UserRole =
            entries.firstOrNull { it.name == raw } ?: EMPLOYEE
    }
}

enum class AttendanceStatus(val label: String) {
    HADIR("Hadir"),
    TERLAMBAT("Terlambat"),
    IZIN("Izin"),
    SAKIT("Sakit"),
    CUTI("Cuti"),
    DIKOREKSI("Dikoreksi");

    companion object {
        fun fromRaw(raw: String?): AttendanceStatus =
            entries.firstOrNull { it.name == raw } ?: HADIR
    }
}

enum class LeaveType(val label: String) {
    IZIN("Izin Pribadi"),
    SAKIT("Sakit"),
    CUTI("Cuti"),
    MENDADAK("Keperluan Mendadak");

    companion object {
        fun fromRaw(raw: String?): LeaveType =
            entries.firstOrNull { it.name == raw } ?: IZIN
    }
}

enum class LeaveStatus(val label: String) {
    PENDING("Menunggu"),
    APPROVED("Disetujui"),
    REJECTED("Ditolak");

    companion object {
        fun fromRaw(raw: String?): LeaveStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class HolidayType(val label: String) {
    NASIONAL("Libur Nasional"),
    PERUSAHAAN("Libur Perusahaan");

    companion object {
        fun fromRaw(raw: String?): HolidayType =
            entries.firstOrNull { it.name == raw } ?: PERUSAHAAN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val role: String = UserRole.EMPLOYEE.name,
    val employeeCode: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedRole(): UserRole = UserRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class AdminEntry(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val addedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Employee(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeCode: String = "",
    val fullName: String = "",
    val email: String = "",
    val position: String = "",
    val department: String = "",
    val phone: String = "",
    val scheduleId: String = "default",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WorkSchedule(
    @DocumentId val id: String = "",
    val name: String = "Jadwal Standar HD Tani",
    val employeeUserId: String = "ALL",
    val checkInTime: String = "08:00",
    val checkOutTime: String = "17:00",
    val lateToleranceMinutes: Long = 15L,
    val workDays: List<Long> = listOf(1L, 2L, 3L, 4L, 5L, 6L),
    val timezone: String = "Asia/Jakarta",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Holiday(
    @DocumentId val id: String = "",
    val scope: String = "ALL",
    val title: String = "",
    val dateKey: String = "",
    val holidayType: String = HolidayType.NASIONAL.name,
    val note: String = "",
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val employeeEmail: String = "",
    val dateKey: String = "",
    val checkInTimeWib: String = "",
    val checkOutTimeWib: String = "",
    @ServerTimestamp val checkInTimestamp: Timestamp? = null,
    val checkOutTimestamp: Timestamp? = null,
    val workDurationMinutes: Long = 0L,
    val lateMinutes: Long = 0L,
    val status: String = AttendanceStatus.HADIR.name,
    val checkInAddress: String = "",
    val checkOutAddress: String = "",
    val checkInMockSuspected: Boolean = false,
    val checkOutMockSuspected: Boolean = false,
    val correctionReason: String = "",
    val correctedBy: String = "",
    val photoInId: String = "",
    val photoOutId: String = "",
    val locationInId: String = "",
    val locationOutId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedStatus(): AttendanceStatus = AttendanceStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class AttendancePhoto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val attendanceId: String = "",
    val photoType: String = "CHECK_IN",
    val dateKey: String = "",
    val imageBase64: String = "",
    val mimeType: String = "image/jpeg",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceLocation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val attendanceId: String = "",
    val employeeName: String = "",
    val dateKey: String = "",
    val eventType: String = "CHECK_IN",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val address: String = "",
    val mockLocationSuspected: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LeaveRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeName: String = "",
    val employeeEmail: String = "",
    val leaveType: String = LeaveType.IZIN.name,
    val startDate: String = "",
    val endDate: String = "",
    val reason: String = "",
    val attachmentBase64: String = "",
    val status: String = LeaveStatus.PENDING.name,
    val adminNote: String = "",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun parsedType(): LeaveType = LeaveType.fromRaw(leaveType)
    fun parsedStatus(): LeaveStatus = LeaveStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val message: String = "",
    val type: String = "SYSTEM",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetCollection: String = "",
    val targetId: String = "",
    val summary: String = "",
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
