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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.Employee
import com.example.data.Holiday
import com.example.data.HolidayType
import com.example.data.WibTimeUtils
import com.example.data.WorkSchedule
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusAbsent

@Composable
fun ScheduleScreen(
    defaultSchedule: WorkSchedule,
    schedules: List<WorkSchedule>,
    employees: List<Employee>,
    holidays: List<Holiday>,
    isBusy: Boolean,
    onSaveSchedule: (String, String, String, String, String, Long, List<Long>, (Boolean) -> Unit) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onAddHoliday: (String, String, HolidayType, String, (Boolean) -> Unit) -> Unit,
    onDeleteHoliday: (Holiday) -> Unit
) {
    var checkIn by remember { mutableStateOf(defaultSchedule.checkInTime) }
    var checkOut by remember { mutableStateOf(defaultSchedule.checkOutTime) }
    var tolerance by remember { mutableStateOf(defaultSchedule.lateToleranceMinutes.toString()) }
    var workDays by remember { mutableStateOf(defaultSchedule.workDays.toSet()) }

    LaunchedEffect(defaultSchedule) {
        checkIn = defaultSchedule.checkInTime
        checkOut = defaultSchedule.checkOutTime
        tolerance = defaultSchedule.lateToleranceMinutes.toString()
        workDays = defaultSchedule.workDays.toSet()
    }

    var showCustomScheduleDialog by remember { mutableStateOf(false) }
    var showHolidayDialog by remember { mutableStateOf(false) }

    val customSchedules = remember(schedules) { schedules.filter { it.id != "default" } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column {
                Text(
                    text = "Jadwal Kerja & Hari Libur",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Seluruh jam kerja menggunakan zona waktu Asia/Jakarta (WIB).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Default Company Schedule Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = ForestPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Jadwal Standar HD Tani",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = checkIn,
                            onValueChange = { checkIn = it },
                            label = { Text("Jam Masuk (WIB)") },
                            placeholder = { Text("08:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = checkOut,
                            onValueChange = { checkOut = it },
                            label = { Text("Jam Pulang (WIB)") },
                            placeholder = { Text("17:00") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = tolerance,
                        onValueChange = { tolerance = it.filter { c -> c.isDigit() } },
                        label = { Text("Toleransi Keterlambatan (Menit)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Hari Kerja Aktif", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items((1..7).toList()) { day ->
                            val dayLong = day.toLong()
                            val selected = dayLong in workDays
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    workDays = if (selected) workDays - dayLong else workDays + dayLong
                                },
                                label = { Text(WibTimeUtils.dayLabel(day)) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onSaveSchedule(
                                "default",
                                "Jadwal Standar HD Tani",
                                "ALL",
                                checkIn.trim(),
                                checkOut.trim(),
                                tolerance.toLongOrNull() ?: 15L,
                                workDays.toList().sorted()
                            ) {}
                        },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_default_schedule_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simpan Jadwal Standar")
                    }
                }
            }
        }

        // Per-Employee Custom Schedules
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Jadwal Khusus Karyawan (${customSchedules.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(onClick = { showCustomScheduleDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah")
                }
            }
        }

        items(customSchedules, key = { it.id }) { sched ->
            val empName = employees.firstOrNull { it.userId == sched.employeeUserId }?.fullName ?: sched.employeeUserId
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(sched.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Karyawan: $empName", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${sched.checkInTime} – ${sched.checkOutTime} WIB • Toleransi ${sched.lateToleranceMinutes}m",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = ForestPrimary
                        )
                    }
                    IconButton(onClick = { onDeleteSchedule(sched.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus jadwal", tint = StatusAbsent)
                    }
                }
            }
        }

        // Holidays Section
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Event, contentDescription = null, tint = ForestPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Hari Libur (${holidays.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(onClick = { showHolidayDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah")
                }
            }
        }

        items(holidays, key = { it.id }) { holiday ->
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(holiday.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "${WibTimeUtils.formatDateKeyReadable(holiday.dateKey)} (${holiday.dateKey})",
                            style = MaterialTheme.typography.bodySmall,
                            color = ForestPrimary
                        )
                        if (holiday.note.isNotBlank()) {
                            Text(holiday.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { onDeleteHoliday(holiday) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus hari libur", tint = StatusAbsent)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCustomScheduleDialog) {
        val linkedEmployees = employees.filter { it.userId.isNotBlank() }
        var selectedUid by remember { mutableStateOf(linkedEmployees.firstOrNull()?.userId ?: "") }
        var name by remember { mutableStateOf("Shift Khusus") }
        var cin by remember { mutableStateOf("07:30") }
        var cout by remember { mutableStateOf("16:30") }
        var tol by remember { mutableStateOf("15") }

        AlertDialog(
            onDismissRequest = { showCustomScheduleDialog = false },
            title = { Text("Tambah Jadwal Khusus Karyawan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Jadwal") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (linkedEmployees.isEmpty()) {
                        Text("Belum ada karyawan yang sudah login untuk diberi jadwal khusus.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(linkedEmployees) { emp ->
                                FilterChip(
                                    selected = selectedUid == emp.userId,
                                    onClick = { selectedUid = emp.userId },
                                    label = { Text(emp.fullName) }
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = cin, onValueChange = { cin = it }, label = { Text("Masuk") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = cout, onValueChange = { cout = it }, label = { Text("Pulang") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = tol, onValueChange = { tol = it.filter { c -> c.isDigit() } }, label = { Text("Toleransi (Menit)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedUid.isNotBlank(),
                    onClick = {
                        onSaveSchedule("", name, selectedUid, cin.trim(), cout.trim(), tol.toLongOrNull() ?: 15L, listOf(1L, 2L, 3L, 4L, 5L, 6L)) { ok ->
                            if (ok) showCustomScheduleDialog = false
                        }
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomScheduleDialog = false }) { Text("Batal") }
            }
        )
    }

    if (showHolidayDialog) {
        var title by remember { mutableStateOf("") }
        var dateKey by remember { mutableStateOf(WibTimeUtils.todayDateKey()) }
        var type by remember { mutableStateOf(HolidayType.NASIONAL) }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showHolidayDialog = false },
            title = { Text("Tambah Hari Libur") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nama Hari Libur") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dateKey, onValueChange = { dateKey = it }, label = { Text("Tanggal (YYYY-MM-DD)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HolidayType.entries.forEach { ht ->
                            FilterChip(selected = type == ht, onClick = { type = ht }, label = { Text(ht.label) })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Catatan (Opsional)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddHoliday(title, dateKey.trim(), type, note) { ok ->
                            if (ok) showHolidayDialog = false
                        }
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showHolidayDialog = false }) { Text("Batal") }
            }
        )
    }
}
