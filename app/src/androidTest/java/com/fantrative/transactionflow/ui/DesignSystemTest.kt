package com.fantrative.transactionflow.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fantrative.transactionflow.domain.model.Transaction
import com.fantrative.transactionflow.domain.model.TransactionType
import com.fantrative.transactionflow.ui.components.EmptyState
import com.fantrative.transactionflow.ui.components.TransactionListItem
import com.fantrative.transactionflow.ui.theme.TransactionFlowTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

/**
 * Pengujian UI komponen desain: kondisi kosong dan item transaksi
 * menampilkan teks yang benar (Bahasa Indonesia + format Rupiah).
 */
@RunWith(AndroidJUnit4::class)
class DesignSystemTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test
    fun emptyStateMenampilkanJudulDanSubJudul() {
        composeRule.setContent {
            TransactionFlowTheme {
                EmptyState(title = "Belum ada transaksi", subtitle = "Catat transaksi pertamamu")
            }
        }
        composeRule.onNodeWithText("Belum ada transaksi").assertIsDisplayed()
        composeRule.onNodeWithText("Catat transaksi pertamamu").assertIsDisplayed()
    }

    @Test
    fun transactionListItemMenampilkanNominal() {
        val tx = Transaction(
            id = "t1",
            type = TransactionType.EXPENSE,
            amount = 12_500,
            name = "Kopi sore",
            categoryId = "c1",
            categoryName = "Makanan & Minuman",
            accountId = "a1",
            accountName = "Saldo",
            date = LocalDate.of(2025, 12, 24),
            time = LocalTime.of(16, 0),
        )
        composeRule.setContent {
            TransactionFlowTheme {
                TransactionListItem(transaction = tx, onClick = {})
            }
        }
        composeRule.onNodeWithText("Kopi sore").assertIsDisplayed()
        composeRule.onNodeWithText("-Rp12.500").assertIsDisplayed()
    }
}
