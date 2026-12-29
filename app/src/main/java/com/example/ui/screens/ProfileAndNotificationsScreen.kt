package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppNotification
import com.example.data.OWNER_EMAIL
import com.example.data.UserProfile
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSurface
import com.example.ui.theme.StatusAbsent

@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    onMarkRead: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Column {
                Text(
                    text = "Notifikasi",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Ketuk notifikasi untuk menandai sudah dibaca.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (notifications.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "Belum Ada Notifikasi",
                    message = "Pemberitahuan absensi berhasil, persetujuan izin, dan koreksi admin akan tampil di sini.",
                    showIllustration = false
                )
            }
        } else {
            items(notifications, key = { it.id }) { notif ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(
                        containerColor = if (notif.readFlag) MaterialTheme.colorScheme.surface else MintContainer
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { if (!notif.readFlag) onMarkRead(notif.id) }
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(
                            imageVector = if (notif.readFlag) Icons.Default.CheckCircle else Icons.Default.Notifications,
                            contentDescription = null,
                            tint = ForestPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (notif.readFlag) FontWeight.Medium else FontWeight.Bold
                            )
                            Text(
                                text = notif.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun ProfileScreen(
    profile: UserProfile?,
    email: String,
    isAdmin: Boolean,
    onSignOut: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Text(
                text = "Profil & Panduan",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    UserAvatar(profile?.photoUrl, profile?.displayName ?: email, size = 72.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = profile?.displayName?.ifBlank { "Pengguna HD Tani" } ?: "Pengguna HD Tani",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(color = MintContainer, shape = MaterialTheme.shapes.small) {
                        Text(
                            text = if (isAdmin) "ROLE: ADMIN / OWNER" else "ROLE: KARYAWAN",
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        // Security Summary Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = ForestPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Keamanan & Privasi Data", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text("• Autentikasi Google terverifikasi (tanpa password plaintext).", style = MaterialTheme.typography.bodySmall)
                    Text("• Data karyawan terisolasi per akun melalui aturan database server.", style = MaterialTheme.typography.bodySmall)
                    Text("• GPS hanya diambil saat tombol Absen Masuk / Pulang ditekan.", style = MaterialTheme.typography.bodySmall)
                    Text("• Perubahan oleh admin otomatis dicatat di Audit Log permanen.", style = MaterialTheme.typography.bodySmall)
                    Text("• Foto selfie terkompresi disimpan aman pada koleksi terlindungi.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Setup Guide Card
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MintSurface)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MenuBook, contentDescription = null, tint = ForestPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Panduan Singkat Penggunaan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text("1. Akun Admin pertama: $OWNER_EMAIL (otomatis mendapat akses penuh Owner).", style = MaterialTheme.typography.bodySmall)
                    Text("2. Tambah karyawan: Buka menu Karyawan → Tambah → masukkan email Google karyawan.", style = MaterialTheme.typography.bodySmall)
                    Text("3. Karyawan login: Cukup masuk dengan email Google masing-masing, akun akan terhubung otomatis.", style = MaterialTheme.typography.bodySmall)
                    Text("4. Jadwal kerja: Buka menu Jadwal untuk mengatur jam masuk/pulang WIB, toleransi terlambat, dan hari libur.", style = MaterialTheme.typography.bodySmall)
                    Text("5. Laporan: Buka menu Laporan untuk mengunduh Excel (.csv), PDF, atau mencetak.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusAbsent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Keluar dari Akun Google", fontWeight = FontWeight.Bold)
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
