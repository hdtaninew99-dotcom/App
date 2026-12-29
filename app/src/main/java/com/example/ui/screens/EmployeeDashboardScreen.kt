package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AttendanceRecord
import com.example.data.UserProfile
import com.example.data.WibTimeUtils
import com.example.data.WorkSchedule
import com.example.ui.components.CameraSelfieDialog
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HdTaniLogoMark
import com.example.ui.components.StatusBadge
import com.example.ui.components.UserAvatar
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.ForestPrimaryDark
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LeafAccent
import com.example.ui.theme.LimeAccent
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSurface
import com.example.ui.theme.StatusAbsent
import com.example.ui.theme.StatusAbsentBg
import com.example.ui.theme.StatusLate
import com.example.ui.theme.StatusLateBg
import com.example.ui.theme.StatusPresent
import com.example.util.DeviceUtils
import com.example.util.RealGpsResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AttendanceActionType { CHECK_IN, CHECK_OUT }

@Composable
fun EmployeeDashboardScreen(
    profile: UserProfile?,
    currentUserId: String,
    isAdmin: Boolean,
    schedule: WorkSchedule,
    attendanceList: List<AttendanceRecord>,
    unreadNotificationCount: Int,
    isBusy: Boolean,
    onCheckIn: (String, String, Double, Double, Double, String, Boolean, (Boolean) -> Unit) -> Unit,
    onCheckOut: (AttendanceRecord, String, Double, Double, Double, String, Boolean, (Boolean) -> Unit) -> Unit,
    onNavigateLeave: () -> Unit,
    onNavigateHistory: () -> Unit,
    onNavigateNotifications: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Live real-time Asia/Jakarta (WIB) clock
    var currentClockHms by remember { mutableStateOf(WibTimeUtils.currentTimeHms()) }
    var readableDate by remember { mutableStateOf(WibTimeUtils.formatReadableDate()) }
    LaunchedEffect(Unit) {
        while (true) {
            currentClockHms = WibTimeUtils.currentTimeHms()
            readableDate = WibTimeUtils.formatReadableDate()
            delay(1000L)
        }
    }

    val todayKey = WibTimeUtils.todayDateKey()
    val myRecords = remember(attendanceList, currentUserId) {
        attendanceList.filter { it.userId == currentUserId }
    }
    val todayRecord = remember(myRecords, todayKey) {
        myRecords.firstOrNull { it.dateKey == todayKey }
    }

    val hasCameraPerm = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val hasLocationPerm = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    var cameraGranted by remember { mutableStateOf(hasCameraPerm()) }
    var locationGranted by remember { mutableStateOf(hasLocationPerm()) }
    var fetchingGps by remember { mutableStateOf(false) }
    var gpsError by remember { mutableStateOf<String?>(null) }
    var pendingAction by remember { mutableStateOf<AttendanceActionType?>(null) }
    var activeGpsResult by remember { mutableStateOf<RealGpsResult?>(null) }
    var showCameraDialog by remember { mutableStateOf(false) }

    fun proceedWithGpsAndCamera(action: AttendanceActionType) {
        gpsError = null
        fetchingGps = true
        scope.launch {
            val gps = DeviceUtils.fetchCurrentGpsLocation(context)
            fetchingGps = false
            gps.onSuccess { result ->
                activeGpsResult = result
                pendingAction = action
                showCameraDialog = true
            }.onFailure { err ->
                gpsError = err.localizedMessage ?: "Lokasi gagal diperoleh. Silakan coba kembali."
                onShowMessage(gpsError ?: "Gagal memperoleh lokasi.")
            }
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        cameraGranted = results[Manifest.permission.CAMERA] == true || hasCameraPerm()
        locationGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true || hasLocationPerm()
        val action = pendingAction
        if (action != null && cameraGranted && locationGranted) {
            proceedWithGpsAndCamera(action)
        } else if (action != null) {
            gpsError = "Izin Kamera dan GPS wajib diberikan untuk melakukan absensi."
            pendingAction = null
        }
    }

    fun startAttendanceFlow(action: AttendanceActionType) {
        cameraGranted = hasCameraPerm()
        locationGranted = hasLocationPerm()
        pendingAction = action
        if (cameraGranted && locationGranted) {
            proceedWithGpsAndCamera(action)
        } else {
            permissionsLauncher.launch(
                arrayOf(
                    Manifest.permission.CAMERA,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val displayName = profile?.displayName?.ifBlank { "Karyawan HD Tani" } ?: "Karyawan HD Tani"
    val canCheckIn = todayRecord == null
    val canCheckOut = todayRecord != null &&
        todayRecord.checkInTimeWib.isNotBlank() &&
        todayRecord.checkOutTimeWib.isBlank()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Hero Header Card with Indonesian Rice Terrace Backdrop & Real-time WIB Clock
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_hd_tani_hero)
                    } else null
                    AsyncImage(
                        model = R.drawable.img_hd_tani_hero,
                        contentDescription = null,
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        ForestPrimaryDark.copy(alpha = 0.80f),
                                        ForestPrimary.copy(alpha = 0.94f)
                                    )
                                )
                            )
                    )
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                HdTaniLogoMark(size = 40.dp)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "HD TANI ATTENDANCE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LimeAccent,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isAdmin) "Admin / Owner" else "Karyawan",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.82f)
                                    )
                                }
                            }
                            Box {
                                IconButton(
                                    onClick = onNavigateNotifications,
                                    modifier = Modifier.testTag("notifications_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "Notifikasi",
                                        tint = Color.White
                                    )
                                }
                                if (unreadNotificationCount > 0) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 6.dp, end = 6.dp)
                                            .size(18.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(StatusAbsent)
                                    ) {
                                        Text(
                                            text = unreadNotificationCount.coerceAtMost(9).toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatar(profile?.photoUrl, displayName, size = 48.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Halo, $displayName",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = readableDate,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))

                        Surface(
                            color = Color.Black.copy(alpha = 0.28f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp)
                            ) {
                                Text(
                                    text = "$currentClockHms WIB",
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontFamily = JetBrainsMono,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = LimeAccent
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Jadwal: ${schedule.checkInTime} – ${schedule.checkOutTime} WIB (toleransi ${schedule.lateToleranceMinutes}m)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.86f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Camera & GPS Readiness Indicators
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                PermissionStatusChip(
                    label = if (cameraGranted) "Kamera Siap" else "Izin Kamera Belum",
                    ok = cameraGranted,
                    icon = Icons.Default.CameraAlt,
                    onClick = {
                        permissionsLauncher.launch(arrayOf(Manifest.permission.CAMERA))
                    },
                    modifier = Modifier.weight(1f)
                )
                PermissionStatusChip(
                    label = if (locationGranted && DeviceUtils.isLocationEnabled(context)) "GPS Aktif" else "GPS Perlu Izin",
                    ok = locationGranted && DeviceUtils.isLocationEnabled(context),
                    icon = if (locationGranted) Icons.Default.GpsFixed else Icons.Default.GpsOff,
                    onClick = {
                        if (!locationGranted) {
                            permissionsLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else if (!DeviceUtils.isLocationEnabled(context)) {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // GPS Failure Warning Banner if failed
        if (gpsError != null) {
            item {
                Surface(
                    color = StatusAbsentBg,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = StatusAbsent)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lokasi Gagal Diperoleh",
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusAbsent,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = gpsError ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = StatusAbsent
                            )
                        }
                    }
                }
            }
        }

        // Primary Big Action Buttons: ABSEN MASUK & ABSEN PULANG
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Absensi Hari Ini",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (todayRecord != null) {
                            StatusBadge(todayRecord.parsedStatus())
                        } else {
                            Surface(color = StatusAbsentBg, shape = RoundedCornerShape(999.dp)) {
                                Text(
                                    text = "Belum Absen",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusAbsent,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Big Check-In / Check-Out Buttons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = { startAttendanceFlow(AttendanceActionType.CHECK_IN) },
                            enabled = canCheckIn && !fetchingGps && !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ForestPrimary,
                                disabledContainerColor = ForestPrimary.copy(alpha = 0.25f)
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .testTag("check_in_button")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (fetchingGps && pendingAction == AttendanceActionType.CHECK_IN) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Login,
                                        contentDescription = "Absen masuk",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "ABSEN MASUK",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        Button(
                            onClick = { startAttendanceFlow(AttendanceActionType.CHECK_OUT) },
                            enabled = canCheckOut && !fetchingGps && !isBusy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LeafAccent,
                                disabledContainerColor = LeafAccent.copy(alpha = 0.25f)
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .weight(1f)
                                .height(68.dp)
                                .testTag("check_out_button")
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (fetchingGps && pendingAction == AttendanceActionType.CHECK_OUT) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = "Absen pulang",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "ABSEN PULANG",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Today summary boxes
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TodayMetricTile("Jam Masuk", todayRecord?.checkInTimeWib?.ifBlank { "-" } ?: "-", Icons.Default.Schedule, Modifier.weight(1f))
                        TodayMetricTile("Jam Pulang", todayRecord?.checkOutTimeWib?.ifBlank { "-" } ?: "-", Icons.Default.AccessTime, Modifier.weight(1f))
                        TodayMetricTile(
                            "Durasi",
                            WibTimeUtils.formatDuration(todayRecord?.workDurationMinutes ?: 0L),
                            Icons.Default.CheckCircle,
                            Modifier.weight(1f)
                        )
                    }

                    if (todayRecord != null && todayRecord.lateMinutes > 0L) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = StatusLateBg,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = StatusLate, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Terlambat ${todayRecord.lateMinutes} menit dari jadwal ${schedule.checkInTime} WIB (toleransi ${schedule.lateToleranceMinutes}m).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusLate
                                )
                            }
                        }
                    }

                    if (todayRecord != null && todayRecord.checkInTimeWib.isNotBlank() && todayRecord.checkOutTimeWib.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MintContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(10.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusPresent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Absensi hari ini lengkap. Terima kasih telah bekerja hari ini!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ForestPrimary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onNavigateLeave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_leave_button")
                    ) {
                        Icon(Icons.Default.EventNote, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Ajukan Izin / Sakit / Cuti")
                    }
                }
            }
        }

        // Recent Personal Attendance Preview
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Riwayat Terbaru",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onNavigateHistory) {
                    Text("Lihat Semua")
                }
            }
        }

        if (myRecords.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum Ada Riwayat Absensi",
                    message = "Tekan ABSEN MASUK di atas untuk memulai absensi pertama Anda dengan foto selfie dan GPS langsung."
                )
            }
        } else {
            items(myRecords.take(5), key = { it.id }) { rec ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = WibTimeUtils.formatDateKeyReadable(rec.dateKey),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Masuk ${rec.checkInTimeWib.ifBlank { "-" }} • Pulang ${rec.checkOutTimeWib.ifBlank { "-" }} • ${WibTimeUtils.formatDuration(rec.workDurationMinutes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (rec.checkInAddress.isNotBlank() && rec.checkInAddress != "-") {
                                Text(
                                    text = rec.checkInAddress,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(rec.parsedStatus())
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCameraDialog && activeGpsResult != null && pendingAction != null) {
        val gps = activeGpsResult!!
        val action = pendingAction!!
        CameraSelfieDialog(
            title = if (action == AttendanceActionType.CHECK_IN) "Selfie Absen Masuk" else "Selfie Absen Pulang",
            gpsSummary = buildString {
                append("Lokasi: ${gps.address}")
                append("\nKoordinat: ${"%.5f, %.5f".format(gps.latitude, gps.longitude)} (±${"%.0f".format(gps.accuracyMeters)}m)")
                if (gps.mockSuspected) append(" • Perlu verifikasi lokasi")
            },
            isSubmitting = isBusy,
            onDismiss = {
                showCameraDialog = false
                pendingAction = null
            },
            onConfirmSelfie = { base64 ->
                if (action == AttendanceActionType.CHECK_IN) {
                    onCheckIn(
                        displayName,
                        base64,
                        gps.latitude,
                        gps.longitude,
                        gps.accuracyMeters,
                        gps.address,
                        gps.mockSuspected
                    ) { ok ->
                        if (ok) {
                            showCameraDialog = false
                            pendingAction = null
                        }
                    }
                } else {
                    val rec = todayRecord ?: return@CameraSelfieDialog
                    onCheckOut(
                        rec,
                        base64,
                        gps.latitude,
                        gps.longitude,
                        gps.accuracyMeters,
                        gps.address,
                        gps.mockSuspected
                    ) { ok ->
                        if (ok) {
                            showCameraDialog = false
                            pendingAction = null
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun PermissionStatusChip(
    label: String,
    ok: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (ok) MintContainer else StatusLateBg,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (ok) ForestPrimary else StatusLate,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) ForestPrimary else StatusLate,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TodayMetricTile(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MintSurface,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ForestPrimary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = ForestPrimary,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
