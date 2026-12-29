package com.example.ui.screens

import android.graphics.Bitmap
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AttendancePhoto
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.WibTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SelfiePreviewDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintSurface
import com.example.ui.theme.StatusAbsent
import com.example.ui.theme.StatusLate
import com.example.util.DeviceUtils
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    currentUserId: String,
    attendanceList: List<AttendanceRecord>,
    onLoadPhoto: suspend (String) -> AttendancePhoto?
) {
    val scope = rememberCoroutineScope()
    var selectedFilter by remember { mutableStateOf<AttendanceStatus?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewSub by remember { mutableStateOf("") }

    val personal = remember(attendanceList, currentUserId) {
        attendanceList.filter { it.userId == currentUserId }
    }
    val filtered = remember(personal, selectedFilter) {
        if (selectedFilter == null) personal else personal.filter { it.parsedStatus() == selectedFilter }
    }
    val totalMinutes = remember(personal) { personal.sumOf { it.workDurationMinutes } }
    val totalLate = remember(personal) { personal.count { it.lateMinutes > 0L } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column {
                Text(
                    text = "Riwayat Absensi Pribadi",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Total ${personal.size} hari • ${WibTimeUtils.formatDuration(totalMinutes)} jam kerja • $totalLate terlambat",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { selectedFilter = null },
                        label = { Text("Semua") }
                    )
                }
                items(AttendanceStatus.entries) { st ->
                    FilterChip(
                        selected = selectedFilter == st,
                        onClick = { selectedFilter = if (selectedFilter == st) null else st },
                        label = { Text(st.label) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum Ada Catatan",
                    message = "Catatan absensi masuk dan pulang Anda akan tampil secara otomatis di sini."
                )
            }
        } else {
            items(filtered, key = { it.id }) { rec ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = WibTimeUtils.formatDateKeyReadable(rec.dateKey),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = rec.dateKey,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusBadge(rec.parsedStatus())
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TimeBox("Masuk", rec.checkInTimeWib.ifBlank { "-" }, Modifier.weight(1f))
                            TimeBox("Pulang", rec.checkOutTimeWib.ifBlank { "-" }, Modifier.weight(1f))
                            TimeBox("Durasi", WibTimeUtils.formatDuration(rec.workDurationMinutes), Modifier.weight(1f))
                        }
                        if (rec.lateMinutes > 0L) {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = StatusLate, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Terlambat ${rec.lateMinutes} menit",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusLate
                                )
                            }
                        }
                        if (rec.checkInAddress.isNotBlank() && rec.checkInAddress != "-") {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = ForestPrimary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = rec.checkInAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (rec.correctionReason.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = StatusAbsent, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Catatan koreksi: ${rec.correctionReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (rec.photoInId.isNotBlank() || rec.photoOutId.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (rec.photoInId.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val photo = onLoadPhoto(rec.photoInId)
                                                previewBitmap = photo?.imageBase64?.let { DeviceUtils.decodeBase64ToBitmap(it) }
                                                previewTitle = "Selfie Masuk • ${rec.dateKey}"
                                                previewSub = "${rec.checkInTimeWib} WIB — ${rec.checkInAddress}"
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Foto Masuk")
                                    }
                                }
                                if (rec.photoOutId.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val photo = onLoadPhoto(rec.photoOutId)
                                                previewBitmap = photo?.imageBase64?.let { DeviceUtils.decodeBase64ToBitmap(it) }
                                                previewTitle = "Selfie Pulang • ${rec.dateKey}"
                                                previewSub = "${rec.checkOutTimeWib} WIB — ${rec.checkOutAddress}"
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Foto Pulang")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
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

@Composable
private fun TimeBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = MintSurface,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                fontWeight = FontWeight.Bold,
                color = ForestPrimary
            )
        }
    }
}
