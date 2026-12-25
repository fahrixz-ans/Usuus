package com.fantrative.transactionflow.ui.screens.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.core.DateUtils
import com.fantrative.transactionflow.data.sync.SyncLabel
import com.fantrative.transactionflow.data.sync.SyncStatusUi
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Halaman Informasi Sinkronisasi: status koneksi, waktu sinkronisasi
 * terakhir, jumlah antrean tertunda/gagal, tombol coba lagi, penanganan
 * konflik, dan penjelasan yang mudah dipahami.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncInfoScreen(
    navController: NavHostController,
    viewModel: SyncInfoViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val status by viewModel.status.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Informasi Sinkronisasi") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatusCard(status)
            QueueCard(status)
            if (status.label == SyncLabel.CONFLICT) {
                ConflictCard(onResolve = viewModel::resolveConflictsUseLocal)
            }
            if (status.failedCount > 0 || status.lastError != null) {
                ErrorCard(status, onRetry = viewModel::retrySync)
            }
            ExplanationCard()
        }
    }
}

@Composable
private fun StatusCard(status: SyncStatusUi) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Status", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            InfoRow(
                "Koneksi",
                if (status.online) "Tersambung ke internet" else "Tidak ada jaringan (Mode Offline)",
            )
            InfoRow(
                "Penyimpanan cloud",
                if (status.cloudAvailable) "Firestore aktif" else "Tidak tersedia — data tersimpan di perangkat",
            )
            InfoRow(
                "Sinkronisasi terakhir",
                if (status.lastSyncAt > 0) {
                    DateTimeFormatter.ofPattern("d MMM yyyy, HH.mm")
                        .withZone(ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(status.lastSyncAt))
                } else {
                    "Belum pernah"
                },
            )
        }
    }
}

@Composable
private fun QueueCard(status: SyncStatusUi) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Antrean", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            InfoRow("Menunggu sinkronisasi", "${status.pendingCount} item")
            InfoRow("Gagal (menunggu dicoba ulang)", "${status.failedCount} item")
            InfoRow("Perlu pemeriksaan data", "${status.conflictCount} item")
        }
    }
}

@Composable
private fun ConflictCard(onResolve: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Ada data yang berbeda antara perangkat ini dan cloud.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                "Data di perangkat ini tetap dipakai dan tidak hilang. " +
                    "Untuk menyelesaikan, unggah versi perangkat ini ke cloud.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Button(onClick = onResolve) {
                Text("Gunakan data perangkat ini")
            }
        }
    }
}

@Composable
private fun ErrorCard(status: SyncStatusUi, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Sinkronisasi gagal",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                status.lastError ?: "Terjadi kesalahan jaringan. Semua data tetap aman di perangkat ini.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            OutlinedButton(onClick = onRetry) { Text("Coba lagi") }
        }
    }
}

@Composable
private fun ExplanationCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                "Cara kerja penyimpanan data",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "• Setiap transaksi disimpan lebih dulu ke database di perangkat ini — " +
                    "bisa dipakai penuh tanpa internet.\n" +
                    "• Saat internet tersedia, perubahan dikirim otomatis ke cloud sebagai cadangan.\n" +
                    "• Status \"Tersinkronisasi\" hanya diberikan setelah cloud mengonfirmasi tersimpan.\n" +
                    "• Antrean yang gagal tidak pernah dibuang; aplikasi akan mencoba ulang otomatis.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(0.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
