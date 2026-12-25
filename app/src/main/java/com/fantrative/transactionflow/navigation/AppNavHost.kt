package com.fantrative.transactionflow.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import com.fantrative.transactionflow.MainUiState
import com.fantrative.transactionflow.MainViewModel
import com.fantrative.transactionflow.ui.screens.accounts.AccountEditScreen
import com.fantrative.transactionflow.ui.screens.accounts.AccountsScreen
import com.fantrative.transactionflow.ui.screens.backup.BackupScreen
import com.fantrative.transactionflow.ui.screens.bills.BillEditScreen
import com.fantrative.transactionflow.ui.screens.bills.BillsScreen
import com.fantrative.transactionflow.ui.screens.budget.BudgetEditScreen
import com.fantrative.transactionflow.ui.screens.budget.BudgetScreen
import com.fantrative.transactionflow.ui.screens.calendar.CalendarScreen
import com.fantrative.transactionflow.ui.screens.categories.CategoriesScreen
import com.fantrative.transactionflow.ui.screens.debts.DebtDetailScreen
import com.fantrative.transactionflow.ui.screens.debts.DebtEditScreen
import com.fantrative.transactionflow.ui.screens.debts.DebtsScreen
import com.fantrative.transactionflow.ui.screens.debts.ReceivableDetailScreen
import com.fantrative.transactionflow.ui.screens.debts.ReceivableEditScreen
import com.fantrative.transactionflow.ui.screens.history.HistoryScreen
import com.fantrative.transactionflow.ui.screens.home.HomeScreen
import com.fantrative.transactionflow.ui.screens.more.MoreScreen
import com.fantrative.transactionflow.ui.screens.onboarding.OnboardingScreen
import com.fantrative.transactionflow.ui.screens.profile.ProfileScreen
import com.fantrative.transactionflow.ui.screens.recurring.RecurringEditScreen
import com.fantrative.transactionflow.ui.screens.recurring.RecurringScreen
import com.fantrative.transactionflow.ui.screens.reports.ReportsScreen
import com.fantrative.transactionflow.ui.screens.savings.SavingsDetailScreen
import com.fantrative.transactionflow.ui.screens.savings.SavingsEditScreen
import com.fantrative.transactionflow.ui.screens.savings.SavingsScreen
import com.fantrative.transactionflow.ui.screens.security.LockScreen
import com.fantrative.transactionflow.ui.screens.security.SecurityScreen
import com.fantrative.transactionflow.ui.screens.settings.NotificationSettingsScreen
import com.fantrative.transactionflow.ui.screens.settings.SettingsScreen
import com.fantrative.transactionflow.ui.screens.subscriptions.SubscriptionEditScreen
import com.fantrative.transactionflow.ui.screens.subscriptions.SubscriptionsScreen
import com.fantrative.transactionflow.ui.screens.sync.SyncInfoScreen
import com.fantrative.transactionflow.ui.screens.transaction.AddTransactionScreen
import com.fantrative.transactionflow.ui.screens.transaction.TransactionDetailScreen
import com.fantrative.transactionflow.ui.screens.transaction.TransferScreen
import com.fantrative.transactionflow.ui.screens.importstatement.ImportStatementScreen

/** Rute yang menampilkan bottom bar (tab utama). */
private val tabRoutes = setOf(Routes.HOME, Routes.REPORTS, Routes.HISTORY, Routes.MORE)

/**
 * Graf navigasi TANPA AUTENTIKASI: aplikasi dibuka langsung ke Dashboard.
 * Onboarding hanya tampil sekali (flag lokal), tidak ada halaman login,
 * tidak ada popup autentikasi, tidak ada gerbang jaringan.
 */
@Composable
fun AppNavHost(
    uiState: MainUiState,
    mainViewModel: MainViewModel,
    onUnlocked: () -> Unit,
    onUnlockFailed: (String) -> Unit,
) {
    val navController: NavHostController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in tabRoutes

    val startDestination = if (!uiState.settings.onboardingDone) {
        Routes.ONBOARDING
    } else {
        Routes.HOME
    }

    MainScaffold(
        navController = navController,
        showBottomBar = showBottomBar,
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.padding(padding),
            ) {
                // ---------------- Pengantar (sekali) ----------------
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(
                        onDone = {
                            mainViewModel.setOnboardingDone()
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        },
                    )
                }

                // ---------------- Tab utama ----------------
                composable(
                    Routes.HOME,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://home" }),
                ) {
                    HomeScreen(navController = navController)
                }
                composable(
                    Routes.REPORTS,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://reports" }),
                ) {
                    ReportsScreen(navController = navController)
                }
                composable(
                    Routes.HISTORY,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://history" }),
                ) {
                    HistoryScreen(navController = navController)
                }
                composable(
                    Routes.MORE,
                ) {
                    MoreScreen(navController = navController)
                }

                // ---------------- Informasi sinkronisasi ----------------
                composable(Routes.SYNC_INFO) {
                    SyncInfoScreen(navController = navController)
                }

                // ---------------- Transaksi ----------------
                composable(
                    route = Routes.ADD_TRANSACTION,
                    arguments = listOf(
                        navArgument(Routes.ARG_EDIT_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                    deepLinks = listOf(
                        navDeepLink { uriPattern = "transactionflow://transaction/add" },
                        navDeepLink { uriPattern = "transactionflow://transaction/edit/{editId}" },
                    ),
                ) { entry ->
                    AddTransactionScreen(
                        navController = navController,
                        editId = entry.arguments?.getString(Routes.ARG_EDIT_ID).orEmpty(),
                    )
                }
                composable(
                    route = Routes.TRANSACTION_DETAIL,
                    arguments = listOf(
                        navArgument(Routes.ARG_TRANSACTION_ID) { type = NavType.StringType }
                    ),
                    deepLinks = listOf(
                        navDeepLink {
                            uriPattern = "transactionflow://transaction/detail/{transactionId}"
                        }
                    ),
                ) { entry ->
                    TransactionDetailScreen(
                        navController = navController,
                        transactionId = entry.arguments?.getString(Routes.ARG_TRANSACTION_ID)
                            .orEmpty(),
                    )
                }
                composable(Routes.TRANSFER) {
                    TransferScreen(navController = navController)
                }

                // ---------------- Akun ----------------
                composable(
                    Routes.ACCOUNTS,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://accounts" }),
                ) {
                    AccountsScreen(navController = navController)
                }
                composable(
                    route = Routes.ACCOUNT_EDIT,
                    arguments = listOf(
                        navArgument(Routes.ARG_ACCOUNT_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                ) { entry ->
                    AccountEditScreen(
                        navController = navController,
                        accountId = entry.arguments?.getString(Routes.ARG_ACCOUNT_ID).orEmpty(),
                    )
                }

                // ---------------- Anggaran & tabungan ----------------
                composable(
                    Routes.BUDGET,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://budget" }),
                ) {
                    BudgetScreen(navController = navController)
                }
                composable(
                    route = Routes.BUDGET_EDIT,
                    arguments = listOf(
                        navArgument(Routes.ARG_BUDGET_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                ) { entry ->
                    BudgetEditScreen(
                        navController = navController,
                        budgetId = entry.arguments?.getString(Routes.ARG_BUDGET_ID).orEmpty(),
                    )
                }
                composable(
                    Routes.SAVINGS,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://savings" }),
                ) {
                    SavingsScreen(navController = navController)
                }
                composable(
                    route = Routes.SAVINGS_EDIT,
                    arguments = listOf(
                        navArgument(Routes.ARG_GOAL_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                ) { entry ->
                    SavingsEditScreen(
                        navController = navController,
                        goalId = entry.arguments?.getString(Routes.ARG_GOAL_ID).orEmpty(),
                    )
                }
                composable(
                    route = Routes.SAVINGS_DETAIL,
                    arguments = listOf(
                        navArgument(Routes.ARG_GOAL_ID) { type = NavType.StringType }
                    ),
                ) { entry ->
                    SavingsDetailScreen(
                        navController = navController,
                        goalId = entry.arguments?.getString(Routes.ARG_GOAL_ID).orEmpty(),
                    )
                }

                // ---------------- Utang, piutang, tagihan, langganan ----------------
                composable(
                    Routes.DEBTS,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://debts" }),
                ) {
                    DebtsScreen(navController = navController)
                }
                composable(
                    route = Routes.DEBT_EDIT,
                    arguments = listOf(
                        navArgument(Routes.ARG_DEBT_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                ) { entry ->
                    DebtEditScreen(
                        navController = navController,
                        debtId = entry.arguments?.getString(Routes.ARG_DEBT_ID).orEmpty(),
                    )
                }
                composable(
                    route = Routes.DEBT_DETAIL,
                    arguments = listOf(
                        navArgument(Routes.ARG_DEBT_ID) { type = NavType.StringType }
                    ),
                ) { entry ->
                    DebtDetailScreen(
                        navController = navController,
                        debtId = entry.arguments?.getString(Routes.ARG_DEBT_ID).orEmpty(),
                    )
                }
                composable(
                    route = Routes.RECEIVABLE_EDIT,
                    arguments = listOf(
                        navArgument(Routes.ARG_RECEIVABLE_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                ) { entry ->
                    ReceivableEditScreen(
                        navController = navController,
                        receivableId = entry.arguments?.getString(Routes.ARG_RECEIVABLE_ID)
                            .orEmpty(),
                    )
                }
                composable(
                    route = Routes.RECEIVABLE_DETAIL,
                    arguments = listOf(
                        navArgument(Routes.ARG_RECEIVABLE_ID) { type = NavType.StringType }
                    ),
                ) { entry ->
                    ReceivableDetailScreen(
                        navController = navController,
                        receivableId = entry.arguments?.getString(Routes.ARG_RECEIVABLE_ID)
                            .orEmpty(),
                    )
                }
                composable(
                    Routes.BILLS,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://bills" }),
                ) {
                    BillsScreen(navController = navController)
                }
                composable(
                    route = Routes.BILL_EDIT,
                    arguments = listOf(
                        navArgument(Routes.ARG_BILL_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                ) { entry ->
                    BillEditScreen(
                        navController = navController,
                        billId = entry.arguments?.getString(Routes.ARG_BILL_ID).orEmpty(),
                    )
                }
                composable(
                    Routes.SUBSCRIPTIONS,
                    deepLinks = listOf(
                        navDeepLink { uriPattern = "transactionflow://subscriptions" }
                    ),
                ) {
                    SubscriptionsScreen(navController = navController)
                }
                composable(
                    route = Routes.SUBSCRIPTION_EDIT,
                    arguments = listOf(
                        navArgument(Routes.ARG_SUBSCRIPTION_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                ) { entry ->
                    SubscriptionEditScreen(
                        navController = navController,
                        subscriptionId = entry.arguments
                            ?.getString(Routes.ARG_SUBSCRIPTION_ID).orEmpty(),
                    )
                }

                // ---------------- Lainnya ----------------
                composable(
                    Routes.CALENDAR,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://calendar" }),
                ) {
                    CalendarScreen(navController = navController)
                }
                composable(Routes.RECURRING) {
                    RecurringScreen(navController = navController)
                }
                composable(
                    route = Routes.RECURRING_EDIT,
                    arguments = listOf(
                        navArgument(Routes.ARG_RECURRING_ID) {
                            type = NavType.StringType
                            defaultValue = ""
                        }
                    ),
                ) { entry ->
                    RecurringEditScreen(
                        navController = navController,
                        recurringId = entry.arguments?.getString(Routes.ARG_RECURRING_ID)
                            .orEmpty(),
                    )
                }
                composable(Routes.CATEGORIES) {
                    CategoriesScreen(navController = navController)
                }
                composable(
                    Routes.BACKUP,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://backup" }),
                ) {
                    BackupScreen(navController = navController)
                }
                composable(
                    Routes.SECURITY,
                    deepLinks = listOf(navDeepLink { uriPattern = "transactionflow://security" }),
                ) {
                    SecurityScreen(navController = navController)
                }
                composable(
                    Routes.NOTIFICATION_SETTINGS,
                    deepLinks = listOf(
                        navDeepLink { uriPattern = "transactionflow://settings/notifications" }
                    ),
                ) {
                    NotificationSettingsScreen(navController = navController)
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(navController = navController)
                }
                composable(Routes.PROFILE) {
                    ProfileScreen(navController = navController)
                }
                composable(Routes.IMPORT_STATEMENT) {
                    ImportStatementScreen(navController = navController)
                }
            }

            // Layar kunci (overlay) bila PIN/biometrik aktif dan terkunci.
            val needLock = uiState.locked &&
                (uiState.settings.pinEnabled || uiState.settings.biometricEnabled)
            if (needLock) {
                LockScreen(
                    biometricEnabled = uiState.settings.biometricEnabled,
                    onUnlocked = onUnlocked,
                    onUnlockFailed = onUnlockFailed,
                )
            }
        }
    }
}
