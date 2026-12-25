package com.fantrative.transactionflow.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fantrative.transactionflow.data.sync.SyncLabel
import com.fantrative.transactionflow.data.sync.SyncStatusUi

/**
 * Indikator kecil status koneksi + sinkronisasi untuk Dashboard.
 * Non-mengganggu (bukan popup); klik membuka halaman Informasi Sinkronisasi.
 */
@Composable
fun SyncStatusChip(status: SyncStatusUi, onClick: () -> Unit) {
    val (icon, label, color) = when (status.label) {
        SyncLabel.SYNCED -> Triple(
            Icons.Filled.Cloud,
            "Tersinkronisasi",
            MaterialTheme.colorScheme.primary,
        )
        SyncLabel.OFFLINE -> Triple(
            Icons.Filled.CloudOff,
            "Mode Offline",
            MaterialTheme.colorScheme.outline,
        )
        SyncLabel.LOCAL_ONLY -> Triple(
            Icons.Filled.CloudOff,
            "Tersimpan lokal",
            MaterialTheme.colorScheme.outline,
        )
        SyncLabel.PENDING -> Triple(
            Icons.Filled.Sync,
            "Menunggu sinkronisasi",
            MaterialTheme.colorScheme.tertiary,
        )
        SyncLabel.SYNCING -> Triple(
            Icons.Filled.Sync,
            "Menyinkronkan data...",
            MaterialTheme.colorScheme.tertiary,
        )
        SyncLabel.FAILED -> Triple(
            Icons.Filled.Warning,
            "Sinkronisasi gagal",
            MaterialTheme.colorScheme.error,
        )
        SyncLabel.CONFLICT -> Triple(
            Icons.Filled.SyncProblem,
            "Perlu pemeriksaan data",
            MaterialTheme.colorScheme.error,
        )
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (status.label == SyncLabel.SYNCING) {
                Spacer(Modifier.width(6.dp))
                LinearProgressIndicator(modifier = Modifier.width(40.dp).padding(end = 0.dp))
            }
        }
    }
}
