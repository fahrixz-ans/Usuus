package com.fantrative.transactionflow

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.fantrative.transactionflow.navigation.AppNavHost
import com.fantrative.transactionflow.ui.theme.TransactionFlowTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { viewModel.uiState.value.isLoading }

        // Sembunyikan isi layar di recent apps bila penguncian aktif.
        lifecycleScope.launch {
            repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                viewModel.uiState
                    .map { it.settings.pinEnabled || it.settings.biometricEnabled }
                    .distinctUntilChanged()
                    .collect { secure ->
                        if (secure) {
                            window.setFlags(
                                WindowManager.LayoutParams.FLAG_SECURE,
                                WindowManager.LayoutParams.FLAG_SECURE,
                            )
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                        }
                    }
            }
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            TransactionFlowTheme(themeMode = state.settings.themeMode) {
                AppNavHost(
                    uiState = state,
                    mainViewModel = viewModel,
                    onUnlocked = viewModel::onUnlocked,
                    onUnlockFailed = viewModel::onUnlockFailed,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppStarted()
    }

    override fun onStop() {
        super.onStop()
        viewModel.onAppBackgrounded()
    }
}
