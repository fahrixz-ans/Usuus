package com.fantrative.transactionflow.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fantrative.transactionflow.navigation.MainScaffold
import com.fantrative.transactionflow.ui.theme.TransactionFlowTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pengujian UI navigasi utama: lima bagian bottom nav
 * (Beranda, Laporan, TAMBAH, Riwayat, Lainnya) dan perpindahan tab.
 */
@RunWith(AndroidJUnit4::class)
class MainNavigationTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun limaNavigasiUtamaTampil() {
        composeRule.setContent {
            TransactionFlowTheme {
                val navController = rememberNavController()
                MainScaffold(navController = navController, showBottomBar = true) { }
            }
        }
        composeRule.onNodeWithText("Beranda").assertIsDisplayed()
        composeRule.onNodeWithText("Laporan").assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat").assertIsDisplayed()
        composeRule.onNodeWithText("Lainnya").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Tambah Transaksi").assertIsDisplayed()
    }

    @Test
    fun perpindahanTabBerhasil() {
        var navigasi = ""
        composeRule.setContent {
            TransactionFlowTheme {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = "home",
                ) {
                    composable("home") { }
                    composable("history") { }
                }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    navController.addOnDestinationChangedListener { _, destination, _ ->
                        navigasi = destination.route ?: ""
                    }
                }
                MainScaffold(navController = navController, showBottomBar = true) { }
            }
        }
        composeRule.onNodeWithText("Riwayat").performClick()
        composeRule.waitForIdle()
        assertTrue(navigasi == "history")
    }
}
