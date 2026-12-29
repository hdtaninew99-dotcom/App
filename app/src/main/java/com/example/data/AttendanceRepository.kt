package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AttendanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUser(): FirebaseUser =
        auth.currentUser
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    private fun requireUserId(): String = requireUser().uid

    private fun <T> Flow<T>.logFirestoreErrors(uid: String, operation: OperationType, path: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, operation, path)
            }
            throw error
        }

    // --- User & Role Bootstrap ---
    suspend fun ensureUserProfileAndBootstrap(): Result<UserProfile> {
        val user = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val uid = user.uid
        val email = user.email?.lowercase() ?: ""
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: email.substringBefore("@").ifBlank { "Karyawan HD Tani" }
        val userRef = db.collection("users").document(uid)

        return try {
            val isOwner = email == OWNER_EMAIL && user.isEmailVerified
            val existingAdminDoc = try {
                db.collection("admins").document(uid).get().await().exists()
            } catch (_: Exception) {
                false
            }
            val effectiveIsAdmin = isOwner || existingAdminDoc

            val existingSnap = userRef.get().await()
            if (!existingSnap.exists()) {
                val payload = buildMap<String, Any> {
                    put("uid", uid)
                    put("email", email)
                    put("displayName", displayName.take(120))
                    user.photoUrl?.toString()?.takeIf { it.isNotBlank() && it.length <= 500 }?.let {
                        put("photoUrl", it)
                    }
                    put("role", if (effectiveIsAdmin) UserRole.ADMIN.name else UserRole.EMPLOYEE.name)
                    put("employeeCode", if (effectiveIsAdmin) "HDT-OWNER" else "")
                    put("active", true)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                userRef.set(payload).await()
            } else {
                val currentRole = existingSnap.getString("role") ?: UserRole.EMPLOYEE.name
                val updates = buildMap<String, Any> {
                    put("displayName", displayName.take(120))
                    user.photoUrl?.toString()?.takeIf { it.isNotBlank() && it.length <= 500 }?.let {
                        put("photoUrl", it)
                    }
                    if (effectiveIsAdmin && currentRole != UserRole.ADMIN.name) {
                        put("role", UserRole.ADMIN.name)
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                userRef.update(updates).await()
            }

            // Owner ensures admin registry doc & default WIB work schedule exist
            if (isOwner) {
                val adminRef = db.collection("admins").document(uid)
                if (!adminRef.get().await().exists()) {
                    adminRef.set(
                        mapOf(
                            "uid" to uid,
                            "email" to email,
                            "addedBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            if (effectiveIsAdmin) {
                val defaultSchedRef = db.collection("work_schedules").document("default")
                if (!defaultSchedRef.get().await().exists()) {
                    defaultSchedRef.set(
                        mapOf(
                            "name" to "Jadwal Standar HD Tani",
                            "employeeUserId" to "ALL",
                            "checkInTime" to "08:00",
                            "checkOutTime" to "17:00",
                            "lateToleranceMinutes" to 15L,
                            "workDays" to listOf(1L, 2L, 3L, 4L, 5L, 6L),
                            "timezone" to "Asia/Jakarta",
                            "updatedBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }

            // Link pre-registered employee record matching verified email
            if (email.isNotBlank() && user.isEmailVerified) {
                try {
                    val empSnap = db.collection("employees")
                        .whereEqualTo("email", email)
                        .get()
                        .await()
                    val unlinked = empSnap.documents.firstOrNull { (it.getString("userId") ?: "").isBlank() }
                    if (unlinked != null) {
                        unlinked.reference.update(
                            mapOf(
                                "userId" to uid,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.LIST, "employees")
                }
            }

            val finalProfile = userRef.get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: UserProfile(
                    id = uid,
                    uid = uid,
                    email = email,
                    displayName = displayName,
                    role = if (effectiveIsAdmin) UserRole.ADMIN.name else UserRole.EMPLOYEE.name
                )
            Result.success(finalProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            Result.failure(e)
        }
    }

    // --- Real-time Observers ---
    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        db.collection("users").document(uid)
            .snapshots()
            .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(uid, OperationType.GET, "users/$uid")

    fun observeAllUsers(adminUid: String): Flow<List<UserProfile>> =
        db.collection("users")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.displayName.lowercase() }
            }
            .logFirestoreErrors(adminUid, OperationType.LIST, "users")

    fun observeAdmins(adminUid: String): Flow<List<AdminEntry>> =
        db.collection("admins")
            .snapshots()
            .map { snap -> snap.toObjects(AdminEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .logFirestoreErrors(adminUid, OperationType.LIST, "admins")

    fun observeEmployees(uid: String, isAdmin: Boolean): Flow<List<Employee>> {
        val query = if (isAdmin) {
            db.collection("employees")
        } else {
            db.collection("employees").whereEqualTo("userId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(Employee::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.fullName.lowercase() }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "employees")
    }

    fun observeDefaultSchedule(uid: String): Flow<WorkSchedule> =
        db.collection("work_schedules").document("default")
            .snapshots()
            .map { snap ->
                snap.toObject(WorkSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: WorkSchedule(id = "default")
            }
            .logFirestoreErrors(uid, OperationType.GET, "work_schedules/default")

    fun observeSchedules(uid: String, isAdmin: Boolean): Flow<List<WorkSchedule>> = flow {
        val query = if (isAdmin) {
            db.collection("work_schedules")
        } else {
            db.collection("work_schedules").whereEqualTo("employeeUserId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(WorkSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { if (it.id == "default") "0" else it.name.lowercase() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, "work_schedules")
        )
    }

    fun observeHolidays(uid: String): Flow<List<Holiday>> =
        db.collection("holidays")
            .whereEqualTo("scope", "ALL")
            .snapshots()
            .map { snap ->
                snap.toObjects(Holiday::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.dateKey }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "holidays")

    fun observeAttendance(uid: String, isAdmin: Boolean): Flow<List<AttendanceRecord>> {
        val query = if (isAdmin) {
            db.collection("attendance")
        } else {
            db.collection("attendance").whereEqualTo("userId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<AttendanceRecord> { it.dateKey }.thenByDescending { it.checkInTimeWib })
            }
            .logFirestoreErrors(uid, OperationType.LIST, "attendance")
    }

    fun observeLocations(uid: String, isAdmin: Boolean): Flow<List<AttendanceLocation>> {
        val query = if (isAdmin) {
            db.collection("attendance_locations")
        } else {
            db.collection("attendance_locations").whereEqualTo("userId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(AttendanceLocation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.dateKey }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "attendance_locations")
    }

    fun observeLeaveRequests(uid: String, isAdmin: Boolean): Flow<List<LeaveRequest>> {
        val query = if (isAdmin) {
            db.collection("leave_requests")
        } else {
            db.collection("leave_requests").whereEqualTo("userId", uid)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(LeaveRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "leave_requests")
    }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> =
        db.collection("notifications")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .logFirestoreErrors(uid, OperationType.LIST, "notifications")

    fun observeAuditLogs(adminUid: String): Flow<List<AuditLog>> =
        db.collection("audit_logs")
            .snapshots()
            .map { snap ->
                snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
            }
            .logFirestoreErrors(adminUid, OperationType.LIST, "audit_logs")

    // --- One-Shot Photo & Location Lookup ---
    suspend fun getAttendancePhoto(photoId: String): Result<AttendancePhoto?> {
        if (photoId.isBlank()) return Result.success(null)
        val path = "attendance_photos/$photoId"
        return try {
            val snap = db.collection("attendance_photos").document(photoId).get().await()
            Result.success(snap.toObject(AttendancePhoto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun getAttendanceLocation(locationId: String): Result<AttendanceLocation?> {
        if (locationId.isBlank()) return Result.success(null)
        val path = "attendance_locations/$locationId"
        return try {
            val snap = db.collection("attendance_locations").document(locationId).get().await()
            Result.success(snap.toObject(AttendanceLocation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    // --- Attendance Check-In & Check-Out ---
    suspend fun performCheckIn(
        employeeName: String,
        schedule: WorkSchedule,
        selfieBase64: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        address: String,
        mockSuspected: Boolean
    ): Result<AttendanceRecord> {
        val user = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val uid = user.uid
        val email = (user.email ?: "unknown@hdtani.id").lowercase()
        val dateKey = WibTimeUtils.todayDateKey()
        val checkInHm = WibTimeUtils.currentTimeHm()
        val attendanceId = "${uid}_${dateKey}"
        val photoId = "${attendanceId}_in"
        val locationId = "${attendanceId}_in"

        val lateMinutes = WibTimeUtils.computeLateMinutes(
            checkInHm = checkInHm,
            scheduleCheckInHm = schedule.checkInTime,
            toleranceMinutes = schedule.lateToleranceMinutes.toInt()
        )
        val status = if (lateMinutes > 0L) AttendanceStatus.TERLAMBAT else AttendanceStatus.HADIR
        val safeAddress = address.ifBlank { "%.5f, %.5f".format(latitude, longitude) }.take(300)

        return try {
            require(selfieBase64.length in 20..200000) { "Foto selfie tidak valid atau melebihi batas ukuran." }
            val attendanceRef = db.collection("attendance").document(attendanceId)
            if (attendanceRef.get().await().exists()) {
                return Result.failure(IllegalStateException("Anda sudah melakukan absensi masuk hari ini."))
            }

            // Write isolated photo record first
            db.collection("attendance_photos").document(photoId).set(
                mapOf(
                    "userId" to uid,
                    "attendanceId" to attendanceId,
                    "photoType" to "CHECK_IN",
                    "dateKey" to dateKey,
                    "imageBase64" to selfieBase64,
                    "mimeType" to "image/jpeg",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Write isolated GPS location record
            db.collection("attendance_locations").document(locationId).set(
                mapOf(
                    "userId" to uid,
                    "attendanceId" to attendanceId,
                    "employeeName" to employeeName.take(120).ifBlank { "Karyawan" },
                    "dateKey" to dateKey,
                    "eventType" to "CHECK_IN",
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to accuracyMeters.coerceIn(0.0, 50000.0),
                    "address" to safeAddress,
                    "mockLocationSuspected" to mockSuspected,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Write attendance record (deterministic ID prevents duplicate check-in)
            attendanceRef.set(
                mapOf(
                    "userId" to uid,
                    "employeeName" to employeeName.take(120).ifBlank { "Karyawan" },
                    "employeeEmail" to email.take(160),
                    "dateKey" to dateKey,
                    "checkInTimeWib" to checkInHm,
                    "checkOutTimeWib" to "",
                    "checkInTimestamp" to FieldValue.serverTimestamp(),
                    "workDurationMinutes" to 0L,
                    "lateMinutes" to lateMinutes,
                    "status" to status.name,
                    "checkInAddress" to safeAddress,
                    "checkOutAddress" to "",
                    "checkInMockSuspected" to mockSuspected,
                    "checkOutMockSuspected" to false,
                    "correctionReason" to "",
                    "correctedBy" to "",
                    "photoInId" to photoId,
                    "photoOutId" to "",
                    "locationInId" to locationId,
                    "locationOutId" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            createNotificationInternal(
                recipientUid = uid,
                title = "Absen Masuk Berhasil",
                message = if (lateMinutes > 0) {
                    "Tercatat pukul $checkInHm WIB (terlambat $lateMinutes menit)."
                } else {
                    "Tercatat tepat waktu pukul $checkInHm WIB."
                },
                type = "ATTENDANCE"
            )

            val saved = attendanceRef.get().await()
                .toObject(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: AttendanceRecord(
                    id = attendanceId,
                    userId = uid,
                    employeeName = employeeName,
                    dateKey = dateKey,
                    checkInTimeWib = checkInHm,
                    lateMinutes = lateMinutes,
                    status = status.name,
                    checkInAddress = safeAddress
                )
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "attendance/$attendanceId")
            Result.failure(e)
        }
    }

    suspend fun performCheckOut(
        todayRecord: AttendanceRecord,
        selfieBase64: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        address: String,
        mockSuspected: Boolean
    ): Result<Unit> {
        val user = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val uid = user.uid
        if (todayRecord.id.isBlank() || todayRecord.checkInTimeWib.isBlank()) {
            return Result.failure(IllegalStateException("Anda belum melakukan absensi masuk hari ini."))
        }
        if (todayRecord.checkOutTimeWib.isNotBlank()) {
            return Result.failure(IllegalStateException("Anda sudah melakukan absensi pulang hari ini."))
        }

        val checkOutHm = WibTimeUtils.currentTimeHm()
        val duration = WibTimeUtils.computeWorkDurationMinutes(todayRecord.checkInTimeWib, checkOutHm)
        val attendanceId = todayRecord.id
        val photoId = "${attendanceId}_out"
        val locationId = "${attendanceId}_out"
        val safeAddress = address.ifBlank { "%.5f, %.5f".format(latitude, longitude) }.take(300)

        return try {
            require(selfieBase64.length in 20..200000) { "Foto selfie tidak valid atau melebihi batas ukuran." }

            db.collection("attendance_photos").document(photoId).set(
                mapOf(
                    "userId" to uid,
                    "attendanceId" to attendanceId,
                    "photoType" to "CHECK_OUT",
                    "dateKey" to todayRecord.dateKey,
                    "imageBase64" to selfieBase64,
                    "mimeType" to "image/jpeg",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("attendance_locations").document(locationId).set(
                mapOf(
                    "userId" to uid,
                    "attendanceId" to attendanceId,
                    "employeeName" to todayRecord.employeeName.take(120).ifBlank { "Karyawan" },
                    "dateKey" to todayRecord.dateKey,
                    "eventType" to "CHECK_OUT",
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to accuracyMeters.coerceIn(0.0, 50000.0),
                    "address" to safeAddress,
                    "mockLocationSuspected" to mockSuspected,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("attendance").document(attendanceId).update(
                mapOf(
                    "checkOutTimeWib" to checkOutHm,
                    "checkOutTimestamp" to FieldValue.serverTimestamp(),
                    "workDurationMinutes" to duration,
                    "checkOutAddress" to safeAddress,
                    "checkOutMockSuspected" to mockSuspected,
                    "photoOutId" to photoId,
                    "locationOutId" to locationId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            createNotificationInternal(
                recipientUid = uid,
                title = "Absen Pulang Berhasil",
                message = "Tercatat pukul $checkOutHm WIB. Total durasi ${WibTimeUtils.formatDuration(duration)}.",
                type = "ATTENDANCE"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "attendance/$attendanceId")
            Result.failure(e)
        }
    }

    // --- Admin Attendance Correction + Audit Log ---
    suspend fun correctAttendance(
        record: AttendanceRecord,
        newCheckInHm: String,
        newCheckOutHm: String,
        newStatus: AttendanceStatus,
        reason: String,
        schedule: WorkSchedule
    ): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Alasan koreksi minimal 3 karakter."))
        }
        if (newCheckInHm.isNotBlank() && !WibTimeUtils.isValidHm(newCheckInHm)) {
            return Result.failure(IllegalArgumentException("Format jam masuk harus HH:mm."))
        }
        if (newCheckOutHm.isNotBlank() && !WibTimeUtils.isValidHm(newCheckOutHm)) {
            return Result.failure(IllegalArgumentException("Format jam pulang harus HH:mm."))
        }

        val duration = WibTimeUtils.computeWorkDurationMinutes(newCheckInHm, newCheckOutHm)
        val late = if (newCheckInHm.isNotBlank() && newStatus == AttendanceStatus.TERLAMBAT) {
            WibTimeUtils.computeLateMinutes(newCheckInHm, schedule.checkInTime, schedule.lateToleranceMinutes.toInt())
        } else 0L

        return try {
            db.collection("attendance").document(record.id).update(
                mapOf(
                    "checkInTimeWib" to newCheckInHm,
                    "checkOutTimeWib" to newCheckOutHm,
                    "workDurationMinutes" to duration,
                    "lateMinutes" to late,
                    "status" to newStatus.name,
                    "correctionReason" to cleanReason.take(400),
                    "correctedBy" to admin.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            logAuditInternal(
                actor = admin,
                action = "CORRECTION_ATTENDANCE",
                targetCollection = "attendance",
                targetId = record.id,
                summary = "Koreksi absensi ${record.employeeName} (${record.dateKey}) menjadi ${newStatus.label}",
                reason = cleanReason
            )

            createNotificationInternal(
                recipientUid = record.userId,
                title = "Data Absensi Dikoreksi Admin",
                message = "Absensi ${record.dateKey} diubah menjadi ${newStatus.label}. Alasan: $cleanReason",
                type = "CORRECTION"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "attendance/${record.id}")
            Result.failure(e)
        }
    }

    // --- Employee Management (Admin) ---
    suspend fun saveEmployee(
        existingId: String?,
        userId: String,
        employeeCode: String,
        fullName: String,
        email: String,
        position: String,
        department: String,
        phone: String,
        scheduleId: String,
        active: Boolean
    ): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val cleanName = fullName.trim()
        val cleanEmail = email.trim().lowercase()
        val cleanCode = employeeCode.trim().uppercase()
        if (cleanName.length < 2) return Result.failure(IllegalArgumentException("Nama karyawan minimal 2 karakter."))
        if (!cleanEmail.contains("@") || cleanEmail.length < 5) return Result.failure(IllegalArgumentException("Format email tidak valid."))
        if (cleanCode.isBlank()) return Result.failure(IllegalArgumentException("Kode karyawan wajib diisi."))

        return try {
            val col = db.collection("employees")
            val docRef = if (!existingId.isNullOrBlank()) col.document(existingId) else col.document()
            if (existingId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to userId.trim(),
                        "employeeCode" to cleanCode.take(40),
                        "fullName" to cleanName.take(120),
                        "email" to cleanEmail.take(160),
                        "position" to position.trim().take(80),
                        "department" to department.trim().take(80),
                        "phone" to phone.trim().take(30),
                        "scheduleId" to scheduleId.ifBlank { "default" },
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logAuditInternal(admin, "ADD_EMPLOYEE", "employees", docRef.id, "Tambah karyawan $cleanName ($cleanEmail)", "")
            } else {
                docRef.update(
                    mapOf(
                        "userId" to userId.trim(),
                        "employeeCode" to cleanCode.take(40),
                        "fullName" to cleanName.take(120),
                        "email" to cleanEmail.take(160),
                        "position" to position.trim().take(80),
                        "department" to department.trim().take(80),
                        "phone" to phone.trim().take(30),
                        "scheduleId" to scheduleId.ifBlank { "default" },
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                logAuditInternal(admin, "UPDATE_EMPLOYEE", "employees", docRef.id, "Perbarui data karyawan $cleanName", "")
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "employees/${existingId ?: "new"}")
            Result.failure(e)
        }
    }

    suspend fun deleteEmployee(employee: Employee): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("employees").document(employee.id).delete().await()
            logAuditInternal(admin, "DELETE_EMPLOYEE", "employees", employee.id, "Hapus karyawan ${employee.fullName}", "")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "employees/${employee.id}")
            Result.failure(e)
        }
    }

    suspend fun setUserAdminRole(targetUid: String, targetEmail: String, makeAdmin: Boolean): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (targetUid.isBlank()) return Result.failure(IllegalArgumentException("Akun karyawan belum pernah login."))
        if (targetUid == admin.uid && !makeAdmin) {
            return Result.failure(IllegalStateException("Anda tidak dapat mencabut hak admin akun sendiri."))
        }
        return try {
            val adminRef = db.collection("admins").document(targetUid)
            if (makeAdmin) {
                adminRef.set(
                    mapOf(
                        "uid" to targetUid,
                        "email" to targetEmail.lowercase().take(160),
                        "addedBy" to admin.uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                adminRef.delete().await()
            }
            db.collection("users").document(targetUid).update(
                mapOf(
                    "role" to if (makeAdmin) UserRole.ADMIN.name else UserRole.EMPLOYEE.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditInternal(
                admin,
                if (makeAdmin) "PROMOTE_ADMIN" else "DEMOTE_ADMIN",
                "admins",
                targetUid,
                "${if (makeAdmin) "Angkat" else "Cabut"} akses admin untuk $targetEmail",
                ""
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admins/$targetUid")
            Result.failure(e)
        }
    }

    // --- Work Schedules & Holidays (Admin) ---
    suspend fun saveWorkSchedule(
        scheduleId: String,
        name: String,
        employeeUserId: String,
        checkInTime: String,
        checkOutTime: String,
        lateToleranceMinutes: Long,
        workDays: List<Long>
    ): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!WibTimeUtils.isValidHm(checkInTime) || !WibTimeUtils.isValidHm(checkOutTime)) {
            return Result.failure(IllegalArgumentException("Format jam kerja harus HH:mm (contoh 08:00)."))
        }
        if (workDays.isEmpty()) {
            return Result.failure(IllegalArgumentException("Pilih minimal satu hari kerja."))
        }
        val safeTolerance = lateToleranceMinutes.coerceIn(0L, 180L)
        val docRef = if (scheduleId.isBlank()) {
            db.collection("work_schedules").document()
        } else {
            db.collection("work_schedules").document(scheduleId)
        }

        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "name" to name.trim().take(100).ifBlank { "Jadwal Kerja" },
                        "employeeUserId" to employeeUserId.ifBlank { "ALL" },
                        "checkInTime" to checkInTime,
                        "checkOutTime" to checkOutTime,
                        "lateToleranceMinutes" to safeTolerance,
                        "workDays" to workDays.distinct().sorted().take(7),
                        "timezone" to "Asia/Jakarta",
                        "updatedBy" to admin.uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to name.trim().take(100).ifBlank { "Jadwal Kerja" },
                        "employeeUserId" to employeeUserId.ifBlank { "ALL" },
                        "checkInTime" to checkInTime,
                        "checkOutTime" to checkOutTime,
                        "lateToleranceMinutes" to safeTolerance,
                        "workDays" to workDays.distinct().sorted().take(7),
                        "timezone" to "Asia/Jakarta",
                        "updatedBy" to admin.uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAuditInternal(
                admin,
                "UPDATE_SCHEDULE",
                "work_schedules",
                docRef.id,
                "Simpan jadwal '$name' ($checkInTime–$checkOutTime WIB, toleransi ${safeTolerance}m)",
                ""
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkSchedule(scheduleId: String): Result<Unit> {
        if (scheduleId == "default") {
            return Result.failure(IllegalArgumentException("Jadwal default perusahaan tidak dapat dihapus."))
        }
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("work_schedules").document(scheduleId).delete().await()
            logAuditInternal(admin, "DELETE_SCHEDULE", "work_schedules", scheduleId, "Hapus jadwal khusus", "")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "work_schedules/$scheduleId")
            Result.failure(e)
        }
    }

    suspend fun addHoliday(title: String, dateKey: String, holidayType: HolidayType, note: String): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (title.trim().length < 2) return Result.failure(IllegalArgumentException("Nama hari libur minimal 2 karakter."))
        if (!WibTimeUtils.isValidDateKey(dateKey)) return Result.failure(IllegalArgumentException("Format tanggal harus YYYY-MM-DD."))

        return try {
            val docRef = db.collection("holidays").document()
            docRef.set(
                mapOf(
                    "scope" to "ALL",
                    "title" to title.trim().take(120),
                    "dateKey" to dateKey,
                    "holidayType" to holidayType.name,
                    "note" to note.trim().take(300),
                    "createdBy" to admin.uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAuditInternal(admin, "ADD_HOLIDAY", "holidays", docRef.id, "Tambah hari libur ${title.trim()} ($dateKey)", "")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "holidays")
            Result.failure(e)
        }
    }

    suspend fun deleteHoliday(holiday: Holiday): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            db.collection("holidays").document(holiday.id).delete().await()
            logAuditInternal(admin, "DELETE_HOLIDAY", "holidays", holiday.id, "Hapus hari libur ${holiday.title}", "")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "holidays/${holiday.id}")
            Result.failure(e)
        }
    }

    // --- Leave Requests ---
    suspend fun submitLeaveRequest(
        employeeName: String,
        leaveType: LeaveType,
        startDate: String,
        endDate: String,
        reason: String,
        attachmentBase64: String
    ): Result<Unit> {
        val user = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        if (!WibTimeUtils.isValidDateKey(startDate) || !WibTimeUtils.isValidDateKey(endDate)) {
            return Result.failure(IllegalArgumentException("Format tanggal izin harus YYYY-MM-DD."))
        }
        if (endDate < startDate) {
            return Result.failure(IllegalArgumentException("Tanggal selesai tidak boleh sebelum tanggal mulai."))
        }
        if (reason.trim().length < 3) {
            return Result.failure(IllegalArgumentException("Alasan pengajuan minimal 3 karakter."))
        }
        if (attachmentBase64.length > 200000) {
            return Result.failure(IllegalArgumentException("Ukuran lampiran terlalu besar."))
        }

        return try {
            val docRef = db.collection("leave_requests").document()
            docRef.set(
                mapOf(
                    "userId" to user.uid,
                    "employeeName" to employeeName.take(120).ifBlank { "Karyawan" },
                    "employeeEmail" to (user.email ?: "unknown@hdtani.id").lowercase().take(160),
                    "leaveType" to leaveType.name,
                    "startDate" to startDate,
                    "endDate" to endDate,
                    "reason" to reason.trim().take(600),
                    "attachmentBase64" to attachmentBase64,
                    "status" to LeaveStatus.PENDING.name,
                    "adminNote" to "",
                    "reviewedBy" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            createNotificationInternal(
                recipientUid = user.uid,
                title = "Pengajuan ${leaveType.label} Terkirim",
                message = "Periode $startDate s.d. $endDate menunggu persetujuan admin.",
                type = "LEAVE"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "leave_requests")
            Result.failure(e)
        }
    }

    suspend fun reviewLeaveRequest(
        request: LeaveRequest,
        approve: Boolean,
        adminNote: String
    ): Result<Unit> {
        val admin = try {
            requireUser()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val newStatus = if (approve) LeaveStatus.APPROVED else LeaveStatus.REJECTED
        return try {
            db.collection("leave_requests").document(request.id).update(
                mapOf(
                    "status" to newStatus.name,
                    "adminNote" to adminNote.trim().take(400),
                    "reviewedBy" to admin.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // When approved, also register attendance entries so daily recap counts Izin/Sakit/Cuti
            if (approve) {
                val mappedStatus = when (request.parsedType()) {
                    LeaveType.SAKIT -> AttendanceStatus.SAKIT
                    LeaveType.CUTI -> AttendanceStatus.CUTI
                    LeaveType.IZIN, LeaveType.MENDADAK -> AttendanceStatus.IZIN
                }
                var cursor = request.startDate
                var safety = 0
                while (cursor <= request.endDate && safety < 31) {
                    val attId = "${request.userId}_${cursor}"
                    val attRef = db.collection("attendance").document(attId)
                    if (!attRef.get().await().exists()) {
                        attRef.set(
                            mapOf(
                                "userId" to request.userId,
                                "employeeName" to request.employeeName.take(120),
                                "employeeEmail" to request.employeeEmail.take(160),
                                "dateKey" to cursor,
                                "checkInTimeWib" to "",
                                "checkOutTimeWib" to "",
                                "checkInTimestamp" to FieldValue.serverTimestamp(),
                                "workDurationMinutes" to 0L,
                                "lateMinutes" to 0L,
                                "status" to mappedStatus.name,
                                "checkInAddress" to "-",
                                "checkOutAddress" to "-",
                                "checkInMockSuspected" to false,
                                "checkOutMockSuspected" to false,
                                "correctionReason" to "Pengajuan ${mappedStatus.label} disetujui admin",
                                "correctedBy" to admin.uid,
                                "photoInId" to "",
                                "photoOutId" to "",
                                "locationInId" to "",
                                "locationOutId" to "",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    cursor = WibTimeUtils.shiftDateKey(cursor, 1)
                    safety++
                }
            }

            logAuditInternal(
                admin,
                "REVIEW_LEAVE",
                "leave_requests",
                request.id,
                "${newStatus.label} ${request.parsedType().label} - ${request.employeeName} (${request.startDate})",
                adminNote.trim()
            )
            createNotificationInternal(
                recipientUid = request.userId,
                title = "Pengajuan ${request.parsedType().label} ${newStatus.label}",
                message = if (adminNote.isNotBlank()) "Catatan admin: $adminNote" else "Status diperbarui untuk periode ${request.startDate}.",
                type = "LEAVE"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "leave_requests/${request.id}")
            Result.failure(e)
        }
    }

    suspend fun deletePendingLeave(request: LeaveRequest): Result<Unit> {
        return try {
            requireUserId()
            db.collection("leave_requests").document(request.id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "leave_requests/${request.id}")
            Result.failure(e)
        }
    }

    // --- Notifications ---
    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId)
                .update(mapOf("readFlag" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
            Result.failure(e)
        }
    }

    private suspend fun createNotificationInternal(
        recipientUid: String,
        title: String,
        message: String,
        type: String
    ) {
        try {
            db.collection("notifications").document().set(
                mapOf(
                    "userId" to recipientUid,
                    "title" to title.take(120),
                    "message" to message.take(400),
                    "type" to type,
                    "readFlag" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
        }
    }

    private suspend fun logAuditInternal(
        actor: FirebaseUser,
        action: String,
        targetCollection: String,
        targetId: String,
        summary: String,
        reason: String
    ) {
        try {
            db.collection("audit_logs").document().set(
                mapOf(
                    "actorUid" to actor.uid,
                    "actorEmail" to (actor.email ?: "admin@hdtani.id").lowercase().take(160),
                    "action" to action.take(80),
                    "targetCollection" to targetCollection.take(60),
                    "targetId" to targetId.take(160),
                    "summary" to summary.take(300),
                    "reason" to reason.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "audit_logs")
        }
    }
}
