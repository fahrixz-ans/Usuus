package com.fantrative.transactionflow.ui.screens.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.fantrative.transactionflow.domain.auth.OtpPolicy
import kotlinx.coroutines.delay

/**
 * Layar OTP dua fase: input nomor (default Indonesia +62) lalu
 * verifikasi 6 digit dengan hitung mundur kirim ulang.
 *
 * @param linkMode true = menghubungkan nomor ke akun aktif (mode tamu);
 *                 false = login/registrasi mandiri dengan nomor.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun PhoneAuthScreen(
    navController: NavHostController,
    linkMode: Boolean,
    viewModel: PhoneAuthViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()

    // Selesai (login sukses / nomor terhubung) → kembali ke asal.
    LaunchedEffect(Unit) {
        viewModel.doneEvent.collect { navController.popBackStack() }
    }

    // Hitung mundur kirim ulang: kurangi satu tiap detik.
    LaunchedEffect(state.resendSeconds) {
        if (state.resendSeconds > 0) {
            delay(1000)
            viewModel.tick()
        }
    }

    AuthMonoTheme(themeMode = themeMode) {
        AuthScreenScaffold {
            Row(modifier = Modifier.fillMaxWidth()) {
                IconButton(
                    onClick = {
                        if (state.phase == PhoneAuthPhase.OTP) {
                            viewModel.backToEntry()
                        } else {
                            navController.popBackStack()
                        }
                    }
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (state.phase == PhoneAuthPhase.OTP) {
                            "Kembali ke input nomor"
                        } else {
                            "Kembali"
                        },
                    )
                }
            }

            AnimatedContent(
                targetState = state.phase,
                transitionSpec = {
                    if (reducedMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        (slideInHorizontally(tween(260)) { it / 4 } + fadeIn(tween(260)))
                            .togetherWith(
                                slideOutHorizontally(tween(200)) { -it / 4 } +
                                    fadeOut(tween(200))
                            )
                    }
                },
                label = "phone-phase",
            ) { phase ->
                when (phase) {
                    PhoneAuthPhase.ENTRY -> PhoneEntryPhase(
                        state = state,
                        viewModel = viewModel,
                        linkMode = linkMode,
                    )

                    PhoneAuthPhase.OTP -> OtpVerifyPhase(
                        state = state,
                        viewModel = viewModel,
                        linkMode = linkMode,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            AuthFooter()
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PhoneEntryPhase(
    state: PhoneAuthUiState,
    viewModel: PhoneAuthViewModel,
    linkMode: Boolean,
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(4.dp))
        AuthTitle(
            title = "Masuk dengan Nomor Telepon",
            description = "Kami akan mengirim kode verifikasi via SMS." +
                if (linkMode) " Nomor ini akan dihubungkan ke akun Anda." else "",
        )
        Spacer(Modifier.height(20.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            CountryCodePicker(
                selected = state.country,
                onSelect = viewModel::onCountryChange,
            )
            AuthTextField(
                label = "Nomor Telepon",
                value = state.nationalNumber,
                onValueChange = viewModel::onNumberChange,
                leadingIcon = Icons.Filled.PhoneIphone,
                keyboardType = KeyboardType.Phone,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Contoh: 81234567890 (tanpa 0 depan).",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AuthErrorText(message = state.error)
        Spacer(Modifier.height(16.dp))

        AuthPrimaryButton(
            text = "Kirim Kode OTP",
            onClick = {
                val activity = context as? android.app.Activity ?: return@AuthPrimaryButton
                viewModel.send(activity, linkMode)
            },
            enabled = state.nationalNumber.isNotBlank() && !state.sending,
            loading = state.sending,
        )
    }
}

@Composable
private fun OtpVerifyPhase(
    state: PhoneAuthUiState,
    viewModel: PhoneAuthViewModel,
    linkMode: Boolean,
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(4.dp))
        AuthTitle(
            title = "Verifikasi Nomor",
            description = "Masukkan kode OTP yang dikirim melalui SMS.",
        )
        Spacer(Modifier.height(16.dp))

        Text(
            text = state.maskedPhone,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(20.dp))

        OtpBoxes(
            code = state.otp,
            onCodeChange = viewModel::onOtpChange,
            enabled = !state.verifying,
            isError = state.otpError != null,
        )
        Spacer(Modifier.height(10.dp))
        AuthErrorText(message = state.otpError)
        AuthInfoText(message = if (state.otpError == null) state.info else null)
        AuthErrorText(message = state.error)

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (state.resendSeconds > 0) {
                    "Kirim ulang dalam ${state.resendSeconds} detik"
                } else {
                    "Belum menerima kode?"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (OtpPolicy.canResend(state.resendSeconds)) {
                TextButton(
                    onClick = {
                        val activity =
                            context as? android.app.Activity ?: return@TextButton
                        viewModel.resend(activity, linkMode)
                    },
                    enabled = !state.sending,
                ) {
                    Text("Kirim Ulang Kode")
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        AuthPrimaryButton(
            text = "Verifikasi dan Lanjutkan",
            onClick = { viewModel.verify(linkMode) },
            enabled = state.otp.length == OtpPolicy.OTP_LENGTH &&
                !state.verifying && !state.sending,
            loading = state.verifying,
        )
    }
}
