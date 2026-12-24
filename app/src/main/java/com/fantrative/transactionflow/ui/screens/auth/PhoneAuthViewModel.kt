package com.fantrative.transactionflow.ui.screens.auth

import android.app.Activity
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fantrative.transactionflow.core.AppResult
import com.fantrative.transactionflow.core.PhoneUtils
import com.fantrative.transactionflow.domain.auth.OtpPolicy
import com.fantrative.transactionflow.domain.model.ThemeMode
import com.fantrative.transactionflow.domain.repository.AuthRepository
import com.fantrative.transactionflow.domain.repository.PhoneAuthEvent
import com.fantrative.transactionflow.domain.repository.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Fase layar OTP. */
enum class PhoneAuthPhase { ENTRY, OTP }

/** Status UI layar OTP. */
data class PhoneAuthUiState(
    val country: PhoneUtils.CountryOption = PhoneUtils.DEFAULT_COUNTRY,
    val nationalNumber: String = "",
    val phase: PhoneAuthPhase = PhoneAuthPhase.ENTRY,
    /** Nomor tersamar yang ditampilkan pada fase OTP. */
    val maskedPhone: String = "",
    val verificationId: String? = null,
    val otp: String = "",
    val resendSeconds: Int = 0,
    val verifyAttempts: Int = 0,
    val sending: Boolean = false,
    val verifying: Boolean = false,
    val error: String? = null,
    val otpError: String? = null,
    val info: String? = null,
)

/**
 * ViewModel OTP: kirim kode, verifikasi, hitung mundur kirim ulang,
 * dan pembatasan percobaan (selain anti-abuse bawaan Firebase).
 */
@HiltViewModel
class PhoneAuthViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val authRepository: AuthRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PhoneAuthUiState())
    val uiState: StateFlow<PhoneAuthUiState> = _uiState.asStateFlow()

    /** Dikirim ketika login/linking berhasil. */
    private val _doneEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val doneEvent: SharedFlow<Unit> = _doneEvent.asSharedFlow()

    val themeMode: StateFlow<ThemeMode> = settingsRepository.settings
        .map { it.themeMode }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, ThemeMode.SYSTEM)

    fun onCountryChange(country: PhoneUtils.CountryOption) {
        _uiState.update { it.copy(country = country, error = null) }
    }

    fun onNumberChange(value: String) {
        _uiState.update {
            it.copy(nationalNumber = value.filter { c -> c.isDigit() }, error = null)
        }
    }

    fun onOtpChange(value: String) {
        _uiState.update { it.copy(otp = value, otpError = null) }
    }

    /** Dipanggil layar tiap detik untuk mengurangi hitung mundur. */
    fun tick() {
        val seconds = _uiState.value.resendSeconds
        if (seconds > 0) _uiState.update { it.copy(resendSeconds = seconds - 1) }
    }

    /** Kirim kode OTP ke nomor yang dimasukkan. */
    fun send(activity: Activity, linkMode: Boolean) {
        val state = _uiState.value
        if (state.sending || state.verifying) return
        val e164 = PhoneUtils.normalizeToE164(state.nationalNumber, state.country)
        if (e164 == null) {
            _uiState.update {
                it.copy(
                    error = "Nomor telepon tidak valid. " +
                        "Periksa kode negara dan jumlah digit nomor Anda."
                )
            }
            return
        }
        _uiState.update { it.copy(sending = true, error = null, info = null) }
        authRepository.startPhoneVerification(
            activity = activity,
            e164 = e164,
            linkMode = linkMode,
        ) { event ->
            when (event) {
                is PhoneAuthEvent.CodeSent -> _uiState.update {
                    it.copy(
                        sending = false,
                        phase = PhoneAuthPhase.OTP,
                        verificationId = event.verificationId,
                        maskedPhone = PhoneUtils.maskPhone(e164),
                        resendSeconds = OtpPolicy.RESEND_SECONDS,
                        otp = "",
                        verifyAttempts = 0,
                        otpError = null,
                        info = "Kode OTP dikirim ke ${PhoneUtils.maskPhone(e164)}.",
                    )
                }

                is PhoneAuthEvent.AutoVerified -> {
                    _uiState.update { it.copy(sending = false, verifying = false) }
                    viewModelScope.launch { _doneEvent.emit(Unit) }
                }

                is PhoneAuthEvent.Failed -> _uiState.update {
                    it.copy(sending = false, error = event.message)
                }
            }
        }
    }

    /** Kirim ulang kode ke nomor yang sama (hanya setelah hitung mundur habis). */
    fun resend(activity: Activity, linkMode: Boolean) {
        if (!OtpPolicy.canResend(_uiState.value.resendSeconds)) return
        send(activity, linkMode)
    }

    /** Verifikasi kode OTP. */
    fun verify(linkMode: Boolean) {
        val state = _uiState.value
        if (state.verifying || state.sending) return
        val verificationId = state.verificationId ?: return
        if (OtpPolicy.isAttemptLimitReached(state.verifyAttempts)) {
            _uiState.update {
                it.copy(
                    otpError = "Terlalu banyak percobaan gagal. " +
                        "Silakan minta kode baru."
                )
            }
            return
        }
        if (state.otp.length < OtpPolicy.OTP_LENGTH) {
            _uiState.update {
                it.copy(otpError = "Masukkan 6 digit kode OTP.")
            }
            return
        }
        _uiState.update { it.copy(verifying = true, otpError = null, error = null) }
        viewModelScope.launch {
            val result = if (linkMode) {
                authRepository.verifyOtpAndLink(verificationId, state.otp)
            } else {
                authRepository.verifyOtpAndSignIn(verificationId, state.otp)
            }
            when (result) {
                is AppResult.Success<*> -> {
                    _uiState.update { it.copy(verifying = false) }
                    _doneEvent.emit(Unit)
                }

                is AppResult.Failure -> {
                    val attempts = _uiState.value.verifyAttempts + 1
                    _uiState.update {
                        it.copy(
                            verifying = false,
                            verifyAttempts = attempts,
                            otp = "",
                            otpError = result.message,
                        )
                    }
                }
            }
        }
    }

    /** Kembali dari fase OTP ke fase nomor (tanpa menghapus nomor). */
    fun backToEntry() {
        _uiState.update {
            it.copy(
                phase = PhoneAuthPhase.ENTRY,
                verificationId = null,
                otp = "",
                otpError = null,
                resendSeconds = 0,
            )
        }
    }
}
