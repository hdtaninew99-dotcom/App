package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceLocation
import com.example.data.AttendancePhoto
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.Employee
import com.example.data.WibTimeUtils
import com.example.ui.components.AttendanceMapPlotCard
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SelfiePreviewDialog
import com.example.ui.components.StatCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintContainer
import com.example.ui.theme.StatusAbsent
import com.example.ui.theme.StatusAbsentBg
import com.example.ui.theme.StatusLate
import com.example.ui.theme.StatusLateBg
import com.example.ui.theme.StatusLeave
import com.example.ui.theme.StatusLeaveBg
import com.example.ui.theme.StatusPermission
import com.example.ui.theme.StatusPermissionBg
import com.example.ui.theme.StatusPresent
import com.example.ui.theme.StatusPresentBg
import com.example.ui.theme.StatusSick
import com.example.ui.theme.StatusSickBg
import com.example.util.DeviceUtils
import kotlinx.coroutines.launch

@Composable
fun AdminDashboardScreen(
    employees: List<Employee>,
    attendanceList: List<AttendanceRecord>,
    locations: List<AttendanceLocation>,
    pendingLeaveCount: Int,
    onLoadPhoto: suspend (String) -> AttendancePhoto?,
    onCorrectAttendance: (AttendanceRecord, String, String, AttendanceStatus, String, (Boolean) -> Unit) -> Unit,
    onOpenLeaveTab: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedDate by remember { mutableStateOf(WibTimeUtils.todayDateKey()) }
    var searchQuery by remember { mutableStateOf("") }
    var detailRecord by remember { mutableStateOf<AttendanceRecord?>(null) }
    var correctionTarget by remember { mutableStateOf<AttendanceRecord?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewSub by remember { mutableStateOf("") }

    val dayRecords = remember(attendanceList, selectedDate) {
        attendanceList.filter { it.dateKey == selectedDate }
    }
    val dayLocations = remember(locations, selectedDate) {
        locations.filter { it.dateKey == selectedDate }
    }
    val activeEmployees = remember(employees) { employees.filter { it.active } }
    val totalEmp = activeEmployees.size.coerceAtLeast(dayRecords.map { it.userId }.distinct().size)

    val countHadir = dayRecords.count { it.status == "HADIR" || it.status == "TERLAMBAT" || it.status == "DIKOREKSI" }
    val countTerlambat = dayRecords.count { it.status == "TERLAMBAT" || it.lateMinutes > 0L }
    val countIzin = dayRecords.count { it.status == "IZIN" }
    val countSakit = dayRecords.count { it.status == "SAKIT" }
    val countCuti = dayRecords.count { it.status == "CUTI" }
    val countBelumHadir = (totalEmp - dayRecords.map { it.userId }.distinct().size).coerceAtLeast(0)

    val filteredRecords = remember(dayRecords, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) dayRecords else dayRecords.filter {
            it.employeeName.lowercase().contains(q) || it.employeeEmail.lowercase().contains(q)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column {
                Text(
                    text = "Dashboard Admin / Owner",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Pantau kehadiran real-time, peta lokasi GPS, foto selfie, dan koreksi data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Date Filter Bar
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    IconButton(onClick = { selectedDate = WibTimeUtils.shiftDateKey(selectedDate, -1) }) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Tanggal sebelumnya")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = WibTimeUtils.formatDateKeyReadable(selectedDate),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$selectedDate (WIB)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { selectedDate = WibTimeUtils.shiftDateKey(selectedDate, 1) }) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Tanggal berikutnya")
                    }
                }
            }
        }

        if (pendingLeaveCount > 0) {
            item {
                Surface(
                    color = StatusLateBg,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLeaveTab)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = StatusLate)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "$pendingLeaveCount pengajuan izin/cuti menunggu persetujuan",
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusLate
                            )
                        }
                        Text("Tinjau", style = MaterialTheme.typography.labelLarge, color = ForestPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // KPI Statistics Grid
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Total Karyawan", totalEmp.toString(), Icons.Default.Groups, ForestPrimary, MintContainer, Modifier.weight(1f))
                StatCard("Hadir", countHadir.toString(), Icons.Default.CheckCircle, StatusPresent, StatusPresentBg, Modifier.weight(1f))
                StatCard("Belum Hadir", countBelumHadir.toString(), Icons.Default.PersonOff, StatusAbsent, StatusAbsentBg, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Terlambat", countTerlambat.toString(), Icons.Default.Timer, StatusLate, StatusLateBg, Modifier.weight(1f))
                StatCard("Izin", countIzin.toString(), Icons.Default.EventBusy, StatusPermission, StatusPermissionBg, Modifier.weight(1f))
                StatCard("Sakit", countSakit.toString(), Icons.Default.LocalHospital, StatusSick, StatusSickBg, Modifier.weight(1f))
                StatCard("Cuti", countCuti.toString(), Icons.Default.Umbrella, StatusLeave, StatusLeaveBg, Modifier.weight(1f))
            }
        }

        // Interactive GPS Map Card
        item {
            AttendanceMapPlotCard(locations = dayLocations)
        }

        // Mock GPS Honest Disclaimer
        item {
            Text(
                text = "Catatan: Pemeriksaan lokasi tidak wajar hanya merupakan indikator teknis perangkat dan tidak menjamin deteksi pemalsuan GPS pada semua kondisi.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Cari nama atau email karyawan...") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_search_input")
            )
        }

        item {
            Text(
                text = "Daftar Absensi (${filteredRecords.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (filteredRecords.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum Ada Absensi",
                    message = "Belum ada data absensi karyawan pada tanggal ${WibTimeUtils.formatDateKeyReadable(selectedDate)}."
                )
            }
        } else {
            items(filteredRecords, key = { it.id }) { rec ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { detailRecord = rec }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.employeeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Masuk ${rec.checkInTimeWib.ifBlank { "-" }}  •  Pulang ${rec.checkOutTimeWib.ifBlank { "-" }}  •  ${WibTimeUtils.formatDuration(rec.workDurationMinutes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(rec.parsedStatus())
                        }
                        if (rec.checkInAddress.isNotBlank() && rec.checkInAddress != "-") {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = rec.checkInAddress,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (rec.checkInMockSuspected || rec.checkOutMockSuspected) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "⚠ Indikasi lokasi tidak wajar terdeteksi oleh sistem",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusAbsent,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    // Detail Attendance Modal
    val activeDetail = detailRecord
    if (activeDetail != null) {
        AlertDialog(
            onDismissRequest = { detailRecord = null },
            title = { Text(activeDetail.employeeName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Tanggal: ${activeDetail.dateKey}")
                    Text("Email: ${activeDetail.employeeEmail}", style = MaterialTheme.typography.bodySmall)
                    Text("Jam Masuk: ${activeDetail.checkInTimeWib.ifBlank { "-" }} WIB")
                    Text("Jam Pulang: ${activeDetail.checkOutTimeWib.ifBlank { "-" }} WIB")
                    Text("Durasi: ${WibTimeUtils.formatDuration(activeDetail.workDurationMinutes)}")
                    Text("Terlambat: ${activeDetail.lateMinutes} menit")
                    Text("Status: ${activeDetail.parsedStatus().label}")
                    Text("Lokasi Masuk: ${activeDetail.checkInAddress.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall)
                    if (activeDetail.checkOutAddress.isNotBlank()) {
                        Text("Lokasi Pulang: ${activeDetail.checkOutAddress}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (activeDetail.correctionReason.isNotBlank()) {
                        Text("Alasan Koreksi: ${activeDetail.correctionReason}", style = MaterialTheme.typography.bodySmall, color = ForestPrimary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (activeDetail.photoInId.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val photo = onLoadPhoto(activeDetail.photoInId)
                                        previewBitmap = photo?.imageBase64?.let { DeviceUtils.decodeBase64ToBitmap(it) }
                                        previewTitle = "Selfie Masuk • ${activeDetail.employeeName}"
                                        previewSub = "${activeDetail.checkInTimeWib} WIB — ${activeDetail.checkInAddress}"
                                    }
                                }
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Masuk")
                            }
                        }
                        if (activeDetail.photoOutId.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        val photo = onLoadPhoto(activeDetail.photoOutId)
                                        previewBitmap = photo?.imageBase64?.let { DeviceUtils.decodeBase64ToBitmap(it) }
                                        previewTitle = "Selfie Pulang • ${activeDetail.employeeName}"
                                        previewSub = "${activeDetail.checkOutTimeWib} WIB — ${activeDetail.checkOutAddress}"
                                    }
                                }
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pulang")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        correctionTarget = activeDetail
                        detailRecord = null
                    }
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Koreksi Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { detailRecord = null }) { Text("Tutup") }
            }
        )
    }

    // Correction Dialog (mandatory reason + logged to audit_logs)
    val activeCorrection = correctionTarget
    if (activeCorrection != null) {
        var checkIn by remember(activeCorrection) { mutableStateOf(activeCorrection.checkInTimeWib) }
        var checkOut by remember(activeCorrection) { mutableStateOf(activeCorrection.checkOutTimeWib) }
        var status by remember(activeCorrection) { mutableStateOf(AttendanceStatus.DIKOREKSI) }
        var reason by remember(activeCorrection) { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { correctionTarget = null },
            title = { Text("Koreksi Absensi") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${activeCorrection.employeeName} (${activeCorrection.dateKey})", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = checkIn,
                        onValueChange = { checkIn = it },
                        label = { Text("Jam Masuk (HH:mm WIB)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = checkOut,
                        onValueChange = { checkOut = it },
                        label = { Text("Jam Pulang (HH:mm WIB)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AttendanceStatus.entries) { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Alasan Koreksi (Wajib)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCorrectAttendance(activeCorrection, checkIn.trim(), checkOut.trim(), status, reason.trim()) { ok ->
                            if (ok) correctionTarget = null
                        }
                    }
                ) {
                    Text("Simpan Koreksi")
                }
            },
            dismissButton = {
                TextButton(onClick = { correctionTarget = null }) { Text("Batal") }
            }
        )
    }

    if (previewTitle != null) {
        SelfiePreviewDialog(
            title = previewTitle ?: "",
            bitmap = previewBitmap,
            subtitle = previewSub,
            onDismiss = { previewTitle = null }
        )
    }
}
