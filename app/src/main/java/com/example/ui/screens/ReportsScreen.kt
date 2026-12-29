package com.example.ui.screens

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
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceRecord
import com.example.data.AuditLog
import com.example.data.WibTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MintSurface
import com.example.util.ReportExporter

private enum class ReportMode(val label: String) {
    HARIAN("Harian"),
    MINGGUAN("Mingguan"),
    BULANAN("Bulanan"),
    PER_KARYAWAN("Per Karyawan"),
    KETERLAMBATAN("Rekap Terlambat"),
    IZIN_SAKIT("Izin & Sakit"),
    JAM_KERJA("Total Jam Kerja"),
    AUDIT_LOG("Audit Log")
}

@Composable
fun ReportsScreen(
    attendanceList: List<AttendanceRecord>,
    auditLogs: List<AuditLog>,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(ReportMode.HARIAN) }
    var nameFilter by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf(WibTimeUtils.todayDateKey()) }

    val filteredRecords = remember(attendanceList, mode, nameFilter, dateFilter) {
        val q = nameFilter.trim().lowercase()
        val refDate = if (WibTimeUtils.isValidDateKey(dateFilter)) dateFilter else WibTimeUtils.todayDateKey()
        val byPeriod = when (mode) {
            ReportMode.HARIAN -> attendanceList.filter { it.dateKey == refDate }
            ReportMode.MINGGUAN -> attendanceList.filter { WibTimeUtils.isDateInLastNDays(it.dateKey, refDate, 7) }
            ReportMode.BULANAN -> attendanceList.filter { it.dateKey.startsWith(WibTimeUtils.monthPrefix(refDate)) }
            ReportMode.KETERLAMBATAN -> attendanceList.filter { it.lateMinutes > 0L || it.status == "TERLAMBAT" }
            ReportMode.IZIN_SAKIT -> attendanceList.filter { it.status in listOf("IZIN", "SAKIT", "CUTI") }
            ReportMode.PER_KARYAWAN, ReportMode.JAM_KERJA -> attendanceList
            ReportMode.AUDIT_LOG -> emptyList()
        }
        if (q.isBlank()) byPeriod else byPeriod.filter {
            it.employeeName.lowercase().contains(q) || it.employeeEmail.lowercase().contains(q)
        }
    }

    val totalWorkMinutes = remember(filteredRecords) { filteredRecords.sumOf { it.workDurationMinutes } }
    val totalLateCount = remember(filteredRecords) { filteredRecords.count { it.lateMinutes > 0L } }
    val totalLeaveCount = remember(filteredRecords) { filteredRecords.count { it.status in listOf("IZIN", "SAKIT", "CUTI") } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column {
                Text(
                    text = "Laporan Otomatis & Audit Log",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Export Excel (.csv), Export PDF, dan cetak langsung dari perangkat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReportMode.entries) { m ->
                    FilterChip(
                        selected = mode == m,
                        onClick = { mode = m },
                        label = { Text(m.label) }
                    )
                }
            }
        }

        if (mode != ReportMode.AUDIT_LOG) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = nameFilter,
                        onValueChange = { nameFilter = it },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        label = { Text("Filter Nama") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = dateFilter,
                        onValueChange = { dateFilter = it },
                        label = { Text("Tanggal Acuan") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Export Actions Row
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            val res = ReportExporter.exportExcelCsv(
                                context,
                                "Laporan ${mode.label} HD Tani",
                                filteredRecords
                            )
                            res.onSuccess { file ->
                                ReportExporter.shareFile(context, file, "text/csv", "Bagikan Laporan Excel (CSV)")
                            }.onFailure {
                                onShowMessage("Gagal membuat file Excel/CSV: ${it.localizedMessage}")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ForestPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_excel_button")
                    ) {
                        Icon(Icons.Default.TableView, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Excel", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val res = ReportExporter.exportPdf(
                                context,
                                "Laporan ${mode.label}",
                                "Periode acuan: $dateFilter • Total: ${filteredRecords.size} data",
                                filteredRecords
                            )
                            res.onSuccess { file ->
                                ReportExporter.shareFile(context, file, "application/pdf", "Bagikan Laporan PDF")
                            }.onFailure {
                                onShowMessage("Gagal membuat PDF: ${it.localizedMessage}")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val res = ReportExporter.exportPdf(
                                context,
                                "Laporan ${mode.label}",
                                "Periode acuan: $dateFilter • Total: ${filteredRecords.size} data",
                                filteredRecords
                            )
                            res.onSuccess { file ->
                                ReportExporter.printPdfFile(context, file, "HD_Tani_${mode.label}")
                            }.onFailure {
                                onShowMessage("Gagal mencetak laporan: ${it.localizedMessage}")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("print_report_button")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cetak", maxLines = 1)
                    }
                }
            }

            // Summary banner
            item {
                Surface(
                    color = MintSurface,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        SummaryPill("Total Data", "${filteredRecords.size}")
                        SummaryPill("Terlambat", "$totalLateCount")
                        SummaryPill("Izin/Sakit/Cuti", "$totalLeaveCount")
                        SummaryPill("Jam Kerja", WibTimeUtils.formatDuration(totalWorkMinutes))
                    }
                }
            }

            if (mode == ReportMode.JAM_KERJA || mode == ReportMode.PER_KARYAWAN) {
                val grouped = filteredRecords.groupBy { it.employeeName }
                if (grouped.isEmpty()) {
                    item {
                        EmptyStateCard("Data Laporan Kosong", "Ubah filter tanggal atau nama karyawan untuk melihat rekap.")
                    }
                } else {
                    items(grouped.entries.toList()) { (empName, recs) ->
                        val sumMin = recs.sumOf { it.workDurationMinutes }
                        val late = recs.count { it.lateMinutes > 0L }
                        val leave = recs.count { it.status in listOf("IZIN", "SAKIT", "CUTI") }
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(empName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${recs.size} hari tercatat • $late terlambat • $leave izin/sakit/cuti",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = WibTimeUtils.formatDuration(sumMin),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    color = ForestPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                if (filteredRecords.isEmpty()) {
                    item {
                        EmptyStateCard("Data Laporan Kosong", "Tidak ada data absensi sesuai filter ${mode.label}.")
                    }
                } else {
                    items(filteredRecords, key = { it.id }) { rec ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.employeeName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${rec.dateKey} • ${rec.checkInTimeWib.ifBlank { "-" }} – ${rec.checkOutTimeWib.ifBlank { "-" }} (${WibTimeUtils.formatDuration(rec.workDurationMinutes)})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (rec.lateMinutes > 0L) {
                                        Text(
                                            "Terlambat ${rec.lateMinutes} menit",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                                StatusBadge(rec.parsedStatus())
                            }
                        }
                    }
                }
            }
        } else {
            // Audit Log Tab
            if (auditLogs.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Belum Ada Audit Log",
                        message = "Setiap koreksi absensi, perubahan jadwal, pengelolaan karyawan, dan persetujuan izin akan terekam permanen di sini.",
                        showIllustration = false
                    )
                }
            } else {
                items(auditLogs, key = { it.id }) { log ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp)
                        ) {
                            Icon(Icons.Default.HistoryEdu, contentDescription = null, tint = ForestPrimary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.summary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    "${log.action} • ${log.actorEmail}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ForestPrimary
                                )
                                if (log.reason.isNotBlank()) {
                                    Text("Alasan: ${log.reason}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun SummaryPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = ForestPrimary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
