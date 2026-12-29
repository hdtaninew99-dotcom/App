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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AdminEntry
import com.example.data.Employee
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.MintContainer
import com.example.ui.theme.StatusAbsent
import com.example.ui.theme.StatusAbsentBg

@Composable
fun EmployeesScreen(
    employees: List<Employee>,
    allUsers: List<UserProfile>,
    admins: List<AdminEntry>,
    currentUserId: String,
    isBusy: Boolean,
    onSaveEmployee: (String?, String, String, String, String, String, String, String, String, Boolean, (Boolean) -> Unit) -> Unit,
    onDeleteEmployee: (Employee) -> Unit,
    onToggleAdminRole: (String, String, Boolean) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var editingEmployee by remember { mutableStateOf<Employee?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deleteConfirm by remember { mutableStateOf<Employee?>(null) }

    val adminUids = remember(admins) { admins.map { it.uid }.toSet() }
    val filtered = remember(employees, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) employees else employees.filter {
            it.fullName.lowercase().contains(q) ||
                it.email.lowercase().contains(q) ||
                it.employeeCode.lowercase().contains(q)
        }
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
                        text = "Kelola Karyawan",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${employees.size} terdaftar • Kapasitas 10–20+ karyawan HD Tani",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_employee_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tambah")
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Cari nama, kode, atau email karyawan...") },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum Ada Karyawan",
                    message = "Tekan Tambah untuk mendaftarkan karyawan dengan email Google mereka. Saat karyawan login pertama kali, akun akan otomatis terhubung.",
                    showIllustration = false
                )
            }
        } else {
            items(filtered, key = { it.id }) { emp ->
                val isEmpAdmin = emp.userId.isNotBlank() && emp.userId in adminUids
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        UserAvatar(null, emp.fullName, size = 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = emp.fullName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isEmpAdmin) {
                                    Surface(color = MintContainer, shape = MaterialTheme.shapes.small) {
                                        Text(
                                            text = "ADMIN",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ForestPrimary,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (!emp.active) {
                                    Surface(color = StatusAbsentBg, shape = MaterialTheme.shapes.small) {
                                        Text(
                                            text = "NONAKTIF",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusAbsent,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${emp.employeeCode} • ${emp.position.ifBlank { "Staf" }} ${if (emp.department.isNotBlank()) "(${emp.department})" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = emp.email + if (emp.userId.isBlank()) " (Belum login)" else " • Terhubung",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (emp.userId.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else ForestPrimary
                            )
                        }
                        if (emp.userId.isNotBlank() && emp.userId != currentUserId) {
                            IconButton(
                                onClick = { onToggleAdminRole(emp.userId, emp.email, !isEmpAdmin) }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = if (isEmpAdmin) "Cabut admin" else "Jadikan admin",
                                    tint = if (isEmpAdmin) ForestPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { editingEmployee = emp }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit karyawan")
                        }
                        IconButton(onClick = { deleteConfirm = emp }) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus karyawan", tint = StatusAbsent)
                        }
                    }
                }
            }
        }

        // Registered Google Accounts section for quick linking / role control
        if (allUsers.isNotEmpty()) {
            item {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Akun Google Pernah Login (${allUsers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(allUsers, key = { it.uid }) { user ->
                val isUAdmin = user.uid in adminUids || user.role == "ADMIN"
                Card(
                    shape = MaterialTheme.shapes.small,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        UserAvatar(user.photoUrl, user.displayName, size = 36.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(user.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (user.uid != currentUserId) {
                            TextButton(onClick = { onToggleAdminRole(user.uid, user.email, !isUAdmin) }) {
                                Text(if (isUAdmin) "Cabut Admin" else "Jadikan Admin")
                            }
                        } else {
                            Text("Anda", style = MaterialTheme.typography.labelSmall, color = ForestPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddDialog || editingEmployee != null) {
        val target = editingEmployee
        var code by remember(target) { mutableStateOf(target?.employeeCode ?: "HDT-${(employees.size + 1).toString().padStart(3, '0')}") }
        var fullName by remember(target) { mutableStateOf(target?.fullName ?: "") }
        var email by remember(target) { mutableStateOf(target?.email ?: "") }
        var position by remember(target) { mutableStateOf(target?.position ?: "Staf Lapangan") }
        var department by remember(target) { mutableStateOf(target?.department ?: "Operasional") }
        var phone by remember(target) { mutableStateOf(target?.phone ?: "") }
        var active by remember(target) { mutableStateOf(target?.active ?: true) }

        AlertDialog(
            onDismissRequest = {
                showAddDialog = false
                editingEmployee = null
            },
            title = { Text(if (target == null) "Tambah Karyawan Baru" else "Edit Karyawan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Kode Karyawan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Nama Lengkap") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email Google Karyawan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = position, onValueChange = { position = it }, label = { Text("Jabatan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = department, onValueChange = { department = it }, label = { Text("Divisi") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("No. HP (Opsional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Status Aktif")
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        val linkedUid = target?.userId?.ifBlank {
                            allUsers.firstOrNull { it.email.equals(email.trim(), ignoreCase = true) }?.uid ?: ""
                        } ?: (allUsers.firstOrNull { it.email.equals(email.trim(), ignoreCase = true) }?.uid ?: "")
                        onSaveEmployee(
                            target?.id,
                            linkedUid,
                            code,
                            fullName,
                            email,
                            position,
                            department,
                            phone,
                            target?.scheduleId ?: "default",
                            active
                        ) { ok ->
                            if (ok) {
                                showAddDialog = false
                                editingEmployee = null
                            }
                        }
                    }
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAddDialog = false
                    editingEmployee = null
                }) { Text("Batal") }
            }
        )
    }

    val del = deleteConfirm
    if (del != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirm = null },
            title = { Text("Hapus Karyawan?") },
            text = { Text("Hapus data master karyawan ${del.fullName} (${del.email})? Riwayat absensi lama tetap tersimpan.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEmployee(del)
                        deleteConfirm = null
                    }
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirm = null }) { Text("Batal") }
            }
        )
    }
}
