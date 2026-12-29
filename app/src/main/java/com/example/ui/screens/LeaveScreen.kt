package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.LeaveRequest
import com.example.data.LeaveStatus
import com.example.data.LeaveType
import com.example.data.WibTimeUtils
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LeaveStatusBadge
import com.example.ui.components.SelfiePreviewDialog
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.StatusAbsent
import com.example.ui.theme.StatusPresent
import com.example.util.DeviceUtils
import kotlinx.coroutines.launch

@Composable
fun LeaveScreen(
    employeeName: String,
    currentUserId: String,
    isAdmin: Boolean,
    requests: List<LeaveRequest>,
    isBusy: Boolean,
    onSubmitLeave: (String, LeaveType, String, String, String, String, (Boolean) -> Unit) -> Unit,
    onReviewLeave: (LeaveRequest, Boolean, String) -> Unit,
    onDeletePending: (LeaveRequest) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showForm by remember { mutableStateOf(false) }
    var selectedType by remember { mutableStateOf(LeaveType.IZIN) }
    var startDate by remember { mutableStateOf(WibTimeUtils.todayDateKey()) }
    var endDate by remember { mutableStateOf(WibTimeUtils.todayDateKey()) }
    var reason by remember { mutableStateOf("") }
    var attachmentBase64 by remember { mutableStateOf("") }
    var reviewTarget by remember { mutableStateOf<Pair<LeaveRequest, Boolean>?>(null) }
    var adminNote by remember { mutableStateOf("") }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewTitle by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = DeviceUtils.compressUriToBase64(context, uri)
                res.onSuccess {
                    attachmentBase64 = it
                    onShowMessage("Bukti pendukung berhasil dilampirkan.")
                }.onFailure {
                    onShowMessage(it.localizedMessage ?: "Gagal memuat lampiran gambar.")
                }
            }
        }
    }

    val visibleRequests = remember(requests, currentUserId, isAdmin) {
        if (isAdmin) requests else requests.filter { it.userId == currentUserId }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAdmin) "Kelola Izin & Cuti" else "Pengajuan Izin & Cuti",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Izin pribadi, sakit, cuti, dan keperluan mendadak.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showForm = !showForm },
                    modifier = Modifier.testTag("toggle_leave_form_button")
                ) {
                    Icon(if (showForm) Icons.Default.Close else Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (showForm) "Tutup" else "Ajukan")
                }
            }
        }

        if (showForm) {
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
                        Text(
                            text = "Form Pengajuan Baru",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(LeaveType.entries) { type ->
                                FilterChip(
                                    selected = selectedType == type,
                                    onClick = { selectedType = type },
                                    label = { Text(type.label) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = startDate,
                                onValueChange = { startDate = it },
                                label = { Text("Tanggal Mulai") },
                                placeholder = { Text("YYYY-MM-DD") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = endDate,
                                onValueChange = { endDate = it },
                                label = { Text("Tanggal Selesai") },
                                placeholder = { Text("YYYY-MM-DD") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text("Alasan Pengajuan") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("leave_reason_input")
                        )
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (attachmentBase64.isNotBlank()) "Bukti Terlampir (Ganti Foto)" else "Unggah Bukti Pendukung (Opsional)"
                            )
                        }
                        Button(
                            onClick = {
                                onSubmitLeave(
                                    employeeName,
                                    selectedType,
                                    startDate.trim(),
                                    endDate.trim(),
                                    reason.trim(),
                                    attachmentBase64
                                ) { ok ->
                                    if (ok) {
                                        showForm = false
                                        reason = ""
                                        attachmentBase64 = ""
                                    }
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = ForestPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("submit_leave_button")
                        ) {
                            Text("Kirim Pengajuan")
                        }
                    }
                }
            }
        }

        if (visibleRequests.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum Ada Pengajuan",
                    message = "Pengajuan izin, sakit, cuti, atau keperluan mendadak akan tampil beserta status persetujuan admin."
                )
            }
        } else {
            items(visibleRequests, key = { it.id }) { req ->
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
                                    text = "${req.parsedType().label} • ${req.employeeName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${req.startDate} s.d. ${req.endDate}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LeaveStatusBadge(req.parsedStatus())
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = req.reason,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (req.adminNote.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Catatan Admin: ${req.adminNote}",
                                style = MaterialTheme.typography.bodySmall,
                                color = ForestPrimary
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (req.attachmentBase64.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        previewBitmap = DeviceUtils.decodeBase64ToBitmap(req.attachmentBase64)
                                        previewTitle = "Bukti ${req.parsedType().label} • ${req.employeeName}"
                                    }
                                ) {
                                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Lihat Bukti")
                                }
                            }
                            if (req.userId == currentUserId && req.parsedStatus() == LeaveStatus.PENDING) {
                                IconButton(onClick = { onDeletePending(req) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Batalkan pengajuan", tint = StatusAbsent)
                                }
                            }
                            Spacer(Modifier.weight(1f))
                            if (isAdmin && req.parsedStatus() == LeaveStatus.PENDING) {
                                OutlinedButton(
                                    onClick = {
                                        adminNote = ""
                                        reviewTarget = req to false
                                    }
                                ) {
                                    Text("Tolak", color = StatusAbsent)
                                }
                                Button(
                                    onClick = {
                                        adminNote = ""
                                        reviewTarget = req to true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusPresent)
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Setujui")
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    val pendingReview = reviewTarget
    if (pendingReview != null) {
        val (req, approve) = pendingReview
        AlertDialog(
            onDismissRequest = { reviewTarget = null },
            title = { Text(if (approve) "Setujui Pengajuan" else "Tolak Pengajuan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${req.employeeName} — ${req.parsedType().label} (${req.startDate} s.d. ${req.endDate})")
                    OutlinedTextField(
                        value = adminNote,
                        onValueChange = { adminNote = it },
                        label = { Text("Catatan Admin (Opsional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onReviewLeave(req, approve, adminNote)
                        reviewTarget = null
                    }
                ) {
                    Text(if (approve) "Setujui" else "Tolak")
                }
            },
            dismissButton = {
                TextButton(onClick = { reviewTarget = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (previewTitle != null) {
        SelfiePreviewDialog(
            title = previewTitle ?: "",
            bitmap = previewBitmap,
            subtitle = "Lampiran bukti pendukung pengajuan izin/cuti.",
            onDismiss = { previewTitle = null }
        )
    }
}
