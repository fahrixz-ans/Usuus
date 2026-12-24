package com.fantrative.transactionflow.navigation

/**
 * Seluruh route navigasi. Deep link notifikasi memakai URI
 * transactionflow://... yang dipetakan ke route yang sama.
 */
object Routes {
    // Auth & pengantar
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val FORGOT_PASSWORD = "forgot_password"
    const val VERIFY_EMAIL = "verify_email"
    const val PHONE_AUTH = "phone_auth?linkMode={linkMode}"
    const val CONNECT_ACCOUNT = "connect_account"
    const val AUTH_CENTER = "auth_center"

    // Tab utama (bottom nav 5 bagian)
    const val HOME = "home"
    const val REPORTS = "reports"
    const val ADD_TRANSACTION_TAB = "add_tab"
    const val HISTORY = "history"
    const val MORE = "more"

    // Transaksi
    const val ADD_TRANSACTION = "add_transaction?editId={editId}"
    const val TRANSACTION_DETAIL = "transaction_detail/{transactionId}"
    const val TRANSFER = "transfer"

    // Akun
    const val ACCOUNTS = "accounts"
    const val ACCOUNT_EDIT = "account_edit?accountId={accountId}"

    // Anggaran & tabungan
    const val BUDGET = "budget"
    const val BUDGET_EDIT = "budget_edit?budgetId={budgetId}"
    const val SAVINGS = "savings"
    const val SAVINGS_EDIT = "savings_edit?goalId={goalId}"
    const val SAVINGS_DETAIL = "savings_detail/{goalId}"

    // Utang, piutang, tagihan, langganan
    const val DEBTS = "debts"
    const val DEBT_EDIT = "debt_edit?debtId={debtId}"
    const val DEBT_DETAIL = "debt_detail/{debtId}"
    const val RECEIVABLE_EDIT = "receivable_edit?receivableId={receivableId}"
    const val RECEIVABLE_DETAIL = "receivable_detail/{receivableId}"
    const val BILLS = "bills"
    const val BILL_EDIT = "bill_edit?billId={billId}"
    const val SUBSCRIPTIONS = "subscriptions"
    const val SUBSCRIPTION_EDIT = "subscription_edit?subscriptionId={subscriptionId}"

    // Lainnya
    const val CALENDAR = "calendar"
    const val RECURRING = "recurring"
    const val RECURRING_EDIT = "recurring_edit?recurringId={recurringId}"
    const val CATEGORIES = "categories"
    const val BACKUP = "backup"
    const val SECURITY = "security"
    const val NOTIFICATION_SETTINGS = "notification_settings"
    const val SETTINGS = "settings"
    const val PROFILE = "profile"

    // Helper argumen opsional
    const val ARG_EDIT_ID = "editId"
    const val ARG_TRANSACTION_ID = "transactionId"
    const val ARG_ACCOUNT_ID = "accountId"
    const val ARG_BUDGET_ID = "budgetId"
    const val ARG_GOAL_ID = "goalId"
    const val ARG_DEBT_ID = "debtId"
    const val ARG_RECEIVABLE_ID = "receivableId"
    const val ARG_BILL_ID = "billId"
    const val ARG_SUBSCRIPTION_ID = "subscriptionId"
    const val ARG_RECURRING_ID = "recurringId"
    const val ARG_LINK_MODE = "linkMode"

    /** Layar OTP: mode login (false) atau hubungkan ke akun tamu (true). */
    fun phoneAuth(linkMode: Boolean = false): String =
        "phone_auth?linkMode=$linkMode"

    fun addTransaction(editId: String? = null): String =
        if (editId == null) "add_transaction?editId=" else "add_transaction?editId=$editId"

    fun transactionDetail(id: String) = "transaction_detail/$id"

    fun accountEdit(accountId: String? = null): String =
        if (accountId == null) "account_edit?accountId=" else "account_edit?accountId=$accountId"

    fun budgetEdit(budgetId: String? = null): String =
        if (budgetId == null) "budget_edit?budgetId=" else "budget_edit?budgetId=$budgetId"

    fun savingsEdit(goalId: String? = null): String =
        if (goalId == null) "savings_edit?goalId=" else "savings_edit?goalId=$goalId"

    fun savingsDetail(goalId: String) = "savings_detail/$goalId"

    fun debtEdit(debtId: String? = null): String =
        if (debtId == null) "debt_edit?debtId=" else "debt_edit?debtId=$debtId"

    fun debtDetail(debtId: String) = "debt_detail/$debtId"

    fun receivableEdit(receivableId: String? = null): String =
        if (receivableId == null) "receivable_edit?receivableId="
        else "receivable_edit?receivableId=$receivableId"

    fun receivableDetail(receivableId: String) = "receivable_detail/$receivableId"

    fun billEdit(billId: String? = null): String =
        if (billId == null) "bill_edit?billId=" else "bill_edit?billId=$billId"

    fun subscriptionEdit(subscriptionId: String? = null): String =
        if (subscriptionId == null) "subscription_edit?subscriptionId="
        else "subscription_edit?subscriptionId=$subscriptionId"

    fun recurringEdit(recurringId: String? = null): String =
        if (recurringId == null) "recurring_edit?recurringId="
        else "recurring_edit?recurringId=$recurringId"
}
