package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.MainViewModel
import com.fantrative.transactionflow.domain.repository.AuthState
import com.fantrative.transactionflow.navigation.Routes
import kotlinx.coroutines.delay

/**
 * Layar pembuka: logo dua panah + nama aplikasi + tagline.
 * Setelah 900 ms pengguna diarahkan ke onboarding (instalasi pertama)
 * atau langsung ke layar masuk.
 */
@Composable
fun SplashScreen(navController: NavHostController, mainViewModel: MainViewModel) {
    LaunchedEffect(Unit) {
        delay(900)
        // Navigasi hanya sekali. Pengguna yang sudah terautentikasi tidak akan
        // melihat layar ini — root host langsung memulai di HOME. Cabang di
        // bawah hanya fallback defensif bila status berubah saat splash tampil.
        val state = mainViewModel.uiState.value
        if (state.authState !is AuthState.Authenticated) {
            if (!state.settings.onboardingDone) {
                navController.navigate(Routes.ONBOARDING) {
                    popUpTo(Routes.SPLASH) { inclusive = true }
                }
            } else {
                navController.navigate(Routes.LOGIN) {
                    popUpTo(Routes.SPLASH) { inclusive = true }
                }
            }
        } else {
            navController.navigate(Routes.HOME) {
                popUpTo(Routes.SPLASH) { inclusive = true }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(96.dp),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Transaction Flow",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Catat. Analisis. Kendalikan uangmu.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
