package com.fantrative.transactionflow.ui

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fantrative.transactionflow.ui.screens.auth.LoginScreen
import com.fantrative.transactionflow.ui.theme.TransactionFlowTheme
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pengujian UI alur login (dijalankan di perangkat/emulator:
 * ./gradlew connectedDebugAndroidTest).
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class LoginScreenTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun setContent() {
        composeRule.setContent {
            TransactionFlowTheme {
                LoginScreen(
                    navController = androidx.navigation.compose.rememberNavController(),
                    onLoginSuccess = {},
                )
            }
        }
    }

    @Test
    fun tombolMasukNonaktifSaatFormKosong() {
        setContent()
        composeRule.onNodeWithText("Masuk").assertIsNotEnabled()
    }

    @Test
    fun emailTidakValidMenampilkanPesan() {
        setContent()
        composeRule.onNodeWithText("Email").performTextInput("budi@invalid")
        composeRule.onNodeWithText("Password").performTextInput("rahasia123")
        composeRule.onNodeWithText("Masuk").performClick()
        composeRule.onNodeWithText("Format email tidak valid.").assertExists()
    }

    @Test
    fun formValidMengaktifkanTombol() {
        setContent()
        composeRule.onNodeWithText("Email").performTextInput("budi@example.com")
        composeRule.onNodeWithText("Password").performTextInput("rahasia123")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Masuk").assertIsEnabled()
    }

    @Test
    fun tombolTeleponDanTamuTersedia() {
        setContent()
        composeRule.onNodeWithText("Lanjutkan dengan Nomor Telepon").assertExists()
        composeRule.onNodeWithText("Lanjutkan sebagai Tamu").assertExists()
    }

    @Test
    fun tombolGoogleTersembunyiBilaBelumDikonfigurasi() {
        // google-services.json pengujian tidak memuat default_web_client_id,
        // sehingga tombol Google wajib tidak ditampilkan (bukan tombol palsu).
        setContent()
        composeRule.onNodeWithText("Lanjutkan dengan Google").assertDoesNotExist()
    }

    @Test
    fun dialogTamuBatalTetapDiLogin() {
        setContent()
        composeRule.onNodeWithText("Lanjutkan sebagai Tamu").performClick()
        composeRule.onNodeWithText("Lanjutkan sebagai Tamu?").assertExists()
        composeRule.onNodeWithText("Batal").performClick()
        composeRule.onNodeWithText("Lanjutkan sebagai Tamu?").assertDoesNotExist()
    }

    @Test
    fun footerDanSubjudulSesuaiDesain() {
        setContent()
        composeRule.onNodeWithText("Selamat Datang").assertExists()
        composeRule.onNodeWithText("Your Personal Finance Companion").assertExists()
        composeRule.onNodeWithText("Transaction Flow · Personal Finance").assertExists()
    }
}
