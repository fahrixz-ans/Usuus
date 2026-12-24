package com.fantrative.transactionflow.ui.screens.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fantrative.transactionflow.ui.components.TFCard

/**
 * Tampilan pengganti (bukan crash) ketika google-services.json belum ada.
 * Menjelaskan langkah konfigurasi Firebase yang harus dilakukan pengembang.
 */
@Composable
fun FirebaseSetupScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Build,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.height(56.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Firebase Belum Dikonfigurasi",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(24.dp))
        TFCard {
            Text(
                text = "Aplikasi dapat dikompilasi, namun fitur login dan penyimpanan " +
                    "memerlukan konfigurasi Firebase yang asli. Ikuti langkah berikut:",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "1. Buka console.firebase.google.com dan buat proyek baru.\n" +
                    "2. Tambahkan aplikasi Android dengan package name " +
                    "\"com.fantrative.transactionflow\".\n" +
                    "3. Unduh berkas google-services.json.\n" +
                    "4. Letakkan berkas tersebut di folder app/ pada proyek ini.\n" +
                    "5. Di Firebase Console > Authentication, aktifkan metode " +
                    "Email/Password dan Google.\n" +
                    "6. Buat database Cloud Firestore.\n" +
                    "7. Build ulang aplikasi.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = "Detail lengkap tersedia di berkas FIREBASE_SETUP.md pada " +
                    "akar proyek, termasuk Firestore Security Rules yang harus " +
                    "ditempelkan ke konsol.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
