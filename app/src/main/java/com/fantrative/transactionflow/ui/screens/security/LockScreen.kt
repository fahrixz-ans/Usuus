package com.fantrative.transactionflow.ui.screens.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.security.AppLockManager
import com.fantrative.transactionflow.security.BiometricHelper
import com.fantrative.transactionflow.security.PinManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LockViewModel @Inject constructor(
    private val pinManager: PinManager,
    private val appLockManager: AppLockManager,
    val biometricHelper: BiometricHelper,
) : ViewModel() {

    private val _input = MutableStateFlow("")
    val input = _input.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun press(digit: String) {
        if (_input.value.length >= 6) return
        _input.value = _input.value + digit
        if (_input.value.length >= 4) {
            submit()
        }
    }

    fun backspace() {
        _input.value = _input.value.dropLast(1)
    }

    private fun submit() {
        viewModelScope.launch {
            val ok = pinManager.verifyPin(_input.value)
            if (ok) {
                _input.value = ""
                _error.value = null
                appLockManager.onUnlocked()
            } else {
                _input.value = ""
                _error.value = "PIN salah. Coba lagi."
                appLockManager.onUnlockFailed("PIN salah")
            }
        }
    }

    fun unlockWithBiometric(activity: FragmentActivity) {
        biometricHelper.showPrompt(
            activity = activity,
            title = "Buka Transaction Flow",
            subtitle = "Gunakan biometrik untuk melanjutkan",
            negativeButtonText = "Gunakan PIN",
            onSuccess = {
                _error.value = null
                appLockManager.onUnlocked()
            },
            onError = { message ->
                _error.value = message
                appLockManager.onUnlockFailed("Biometrik gagal")
            },
        )
    }
}

/** Layar kunci: PIN pad + tombol biometrik. */
@Composable
fun LockScreen(
    biometricEnabled: Boolean,
    onUnlocked: () -> Unit,
    onUnlockFailed: (String) -> Unit,
    viewModel: LockViewModel = hiltViewModel(),
) {
    val input by viewModel.input.collectAsState()
    val error by viewModel.error.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Transaction Flow terkunci",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Masukkan PIN Anda untuk melanjutkan",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))

        // Titik indikator PIN.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(6) { index ->
                val filled = index < input.length
                Surface(
                    shape = CircleShape,
                    color = if (filled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(14.dp),
                ) {}
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = error ?: "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary,
        )
        Spacer(Modifier.height(24.dp))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("", "0", "<"),
        )
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    row.forEach { key ->
                        when {
                            key == "<" -> IconButton(onClick = viewModel::backspace) {
                                Icon(
                                    Icons.Filled.Backspace,
                                    contentDescription = "Hapus",
                                )
                            }
                            key.isEmpty() -> Spacer(Modifier.size(72.dp))
                            else -> IconButton(
                                onClick = { viewModel.press(key) },
                                modifier = Modifier.size(72.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = key,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (biometricEnabled) {
            Spacer(Modifier.height(16.dp))
            IconButton(onClick = {
                (context as? FragmentActivity)?.let { activity ->
                    viewModel.unlockWithBiometric(activity)
                } ?: onUnlockFailed("Biometrik tidak tersedia")
            }) {
                Icon(
                    imageVector = Icons.Filled.Fingerprint,
                    contentDescription = "Buka dengan biometrik",
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
