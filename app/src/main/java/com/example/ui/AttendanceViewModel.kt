package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminEntry
import com.example.data.AppNotification
import com.example.data.AttendanceLocation
import com.example.data.AttendancePhoto
import com.example.data.AttendanceRecord
import com.example.data.AttendanceRepository
import com.example.data.AttendanceStatus
import com.example.data.AuditLog
import com.example.data.Employee
import com.example.data.Holiday
import com.example.data.HolidayType
import com.example.data.LeaveRequest
import com.example.data.LeaveType
import com.example.data.OWNER_EMAIL
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserRole
import com.example.data.WorkSchedule
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AttendanceViewModel(
    private val repository: AttendanceRepository,
    val currentUserId: String,
    private val initialEmail: String,
    private val initialEmailVerified: Boolean
) : ViewModel() {

    private val _bootstrapReady = MutableStateFlow(false)
    val bootstrapReady: StateFlow<Boolean> = _bootstrapReady.asStateFlow()

    private val _isAdmin = MutableStateFlow(initialEmail.lowercase() == OWNER_EMAIL && initialEmailVerified)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        viewModelScope.launch {
            val result = repository.ensureUserProfileAndBootstrap()
            result.onSuccess { profile ->
                if (profile.parsedRole() == UserRole.ADMIN) {
                    _isAdmin.value = true
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal memuat profil akun."
            }
            _bootstrapReady.value = true
        }
    }

    private fun <T> Flow<T>.toUiState(defaultError: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(UiState.Error(rootError.message ?: defaultError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val userProfile: StateFlow<UiState<UserProfile?>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(null) else repository.observeUserProfile(currentUserId)
        }
        .map<UserProfile?, UiState<UserProfile?>> { profile ->
            if (profile?.parsedRole() == UserRole.ADMIN) {
                _isAdmin.value = true
            }
            UiState.Success(profile)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(UiState.Error(firestoreError?.message ?: error.message ?: "Gagal memuat profil"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val defaultSchedule: StateFlow<UiState<WorkSchedule>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(WorkSchedule(id = "default")) else repository.observeDefaultSchedule(currentUserId)
        }
        .toUiState("Gagal memuat jadwal default")

    val schedules: StateFlow<UiState<List<WorkSchedule>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else isAdmin.flatMapLatest { admin ->
                repository.observeSchedules(currentUserId, admin)
            }
        }
        .toUiState("Gagal memuat daftar jadwal")

    val holidays: StateFlow<UiState<List<Holiday>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else repository.observeHolidays(currentUserId)
        }
        .toUiState("Gagal memuat hari libur")

    val employees: StateFlow<UiState<List<Employee>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else isAdmin.flatMapLatest { admin ->
                repository.observeEmployees(currentUserId, admin)
            }
        }
        .toUiState("Gagal memuat data karyawan")

    val allUsers: StateFlow<UiState<List<UserProfile>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else isAdmin.flatMapLatest { admin ->
                if (admin) repository.observeAllUsers(currentUserId) else flowOf(emptyList())
            }
        }
        .toUiState("Gagal memuat akun pengguna")

    val admins: StateFlow<UiState<List<AdminEntry>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else isAdmin.flatMapLatest { admin ->
                if (admin) repository.observeAdmins(currentUserId) else flowOf(emptyList())
            }
        }
        .toUiState("Gagal memuat daftar admin")

    val attendanceRecords: StateFlow<UiState<List<AttendanceRecord>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else isAdmin.flatMapLatest { admin ->
                repository.observeAttendance(currentUserId, admin)
            }
        }
        .toUiState("Gagal memuat data absensi")

    val attendanceLocations: StateFlow<UiState<List<AttendanceLocation>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else isAdmin.flatMapLatest { admin ->
                repository.observeLocations(currentUserId, admin)
            }
        }
        .toUiState("Gagal memuat lokasi absensi")

    val leaveRequests: StateFlow<UiState<List<LeaveRequest>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else isAdmin.flatMapLatest { admin ->
                repository.observeLeaveRequests(currentUserId, admin)
            }
        }
        .toUiState("Gagal memuat pengajuan izin")

    val notifications: StateFlow<UiState<List<AppNotification>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else repository.observeNotifications(currentUserId)
        }
        .toUiState("Gagal memuat notifikasi")

    val auditLogs: StateFlow<UiState<List<AuditLog>>> = _bootstrapReady
        .flatMapLatest { ready ->
            if (!ready) flowOf(emptyList()) else isAdmin.flatMapLatest { admin ->
                if (admin) repository.observeAuditLogs(currentUserId) else flowOf(emptyList())
            }
        }
        .toUiState("Gagal memuat audit log")

    fun activeScheduleForCurrentUser(): WorkSchedule {
        val custom = (schedules.value as? UiState.Success)?.data
            ?.firstOrNull { it.employeeUserId == currentUserId }
        val fallback = (defaultSchedule.value as? UiState.Success)?.data ?: WorkSchedule(id = "default")
        return custom ?: fallback
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    // --- Actions ---
    fun checkIn(
        employeeName: String,
        selfieBase64: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        address: String,
        mockSuspected: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.performCheckIn(
                employeeName = employeeName,
                schedule = activeScheduleForCurrentUser(),
                selfieBase64 = selfieBase64,
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                address = address,
                mockSuspected = mockSuspected
            )
            _isBusy.value = false
            result.onSuccess { rec ->
                val note = if (rec.lateMinutes > 0) " (terlambat ${rec.lateMinutes} menit)" else " (tepat waktu)"
                _snackbarMessage.value = "Absen masuk berhasil pukul ${rec.checkInTimeWib} WIB$note"
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal menyimpan absensi masuk."
                onComplete(false)
            }
        }
    }

    fun checkOut(
        todayRecord: AttendanceRecord,
        selfieBase64: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        address: String,
        mockSuspected: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.performCheckOut(
                todayRecord = todayRecord,
                selfieBase64 = selfieBase64,
                latitude = latitude,
                longitude = longitude,
                accuracyMeters = accuracyMeters,
                address = address,
                mockSuspected = mockSuspected
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Absen pulang berhasil disimpan ke server."
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal menyimpan absensi pulang."
                onComplete(false)
            }
        }
    }

    fun correctAttendance(
        record: AttendanceRecord,
        newCheckInHm: String,
        newCheckOutHm: String,
        newStatus: AttendanceStatus,
        reason: String,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val sched = (defaultSchedule.value as? UiState.Success)?.data ?: WorkSchedule()
            val result = repository.correctAttendance(record, newCheckInHm, newCheckOutHm, newStatus, reason, sched)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Koreksi absensi berhasil disimpan & dicatat di Audit Log."
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal mengoreksi absensi."
                onComplete(false)
            }
        }
    }

    fun submitLeave(
        employeeName: String,
        leaveType: LeaveType,
        startDate: String,
        endDate: String,
        reason: String,
        attachmentBase64: String,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.submitLeaveRequest(employeeName, leaveType, startDate, endDate, reason, attachmentBase64)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Pengajuan ${leaveType.label} berhasil dikirim."
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal mengirim pengajuan."
                onComplete(false)
            }
        }
    }

    fun reviewLeave(request: LeaveRequest, approve: Boolean, note: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.reviewLeaveRequest(request, approve, note)
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = if (approve) "Pengajuan disetujui." else "Pengajuan ditolak."
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal memproses pengajuan."
            }
        }
    }

    fun deletePendingLeave(request: LeaveRequest) {
        viewModelScope.launch {
            repository.deletePendingLeave(request)
                .onSuccess { _snackbarMessage.value = "Pengajuan dibatalkan." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Gagal membatalkan pengajuan." }
        }
    }

    fun saveEmployee(
        existingId: String?,
        userId: String,
        employeeCode: String,
        fullName: String,
        email: String,
        position: String,
        department: String,
        phone: String,
        scheduleId: String,
        active: Boolean,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveEmployee(
                existingId, userId, employeeCode, fullName, email, position, department, phone, scheduleId, active
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Data karyawan berhasil disimpan."
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal menyimpan karyawan."
                onComplete(false)
            }
        }
    }

    fun deleteEmployee(employee: Employee) {
        viewModelScope.launch {
            repository.deleteEmployee(employee)
                .onSuccess { _snackbarMessage.value = "Karyawan ${employee.fullName} dihapus." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Gagal menghapus karyawan." }
        }
    }

    fun toggleAdminRole(targetUid: String, targetEmail: String, makeAdmin: Boolean) {
        viewModelScope.launch {
            repository.setUserAdminRole(targetUid, targetEmail, makeAdmin)
                .onSuccess {
                    _snackbarMessage.value = if (makeAdmin) "Akses Admin diberikan." else "Akses Admin dicabut."
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Gagal memperbarui akses admin." }
        }
    }

    fun saveSchedule(
        scheduleId: String,
        name: String,
        employeeUserId: String,
        checkInTime: String,
        checkOutTime: String,
        lateToleranceMinutes: Long,
        workDays: List<Long>,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveWorkSchedule(
                scheduleId, name, employeeUserId, checkInTime, checkOutTime, lateToleranceMinutes, workDays
            )
            _isBusy.value = false
            result.onSuccess {
                _snackbarMessage.value = "Jadwal kerja WIB berhasil disimpan."
                onComplete(true)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Gagal menyimpan jadwal."
                onComplete(false)
            }
        }
    }

    fun deleteSchedule(scheduleId: String) {
        viewModelScope.launch {
            repository.deleteWorkSchedule(scheduleId)
                .onSuccess { _snackbarMessage.value = "Jadwal khusus dihapus." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Gagal menghapus jadwal." }
        }
    }

    fun addHoliday(title: String, dateKey: String, holidayType: HolidayType, note: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            repository.addHoliday(title, dateKey, holidayType, note)
                .onSuccess {
                    _snackbarMessage.value = "Hari libur berhasil ditambahkan."
                    onComplete(true)
                }
                .onFailure {
                    _snackbarMessage.value = it.localizedMessage ?: "Gagal menambah hari libur."
                    onComplete(false)
                }
        }
    }

    fun deleteHoliday(holiday: Holiday) {
        viewModelScope.launch {
            repository.deleteHoliday(holiday)
                .onSuccess { _snackbarMessage.value = "Hari libur dihapus." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Gagal menghapus hari libur." }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    suspend fun loadPhoto(photoId: String): AttendancePhoto? =
        repository.getAttendancePhoto(photoId).getOrNull()

    suspend fun loadLocation(locationId: String): AttendanceLocation? =
        repository.getAttendanceLocation(locationId).getOrNull()

    companion object {
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
