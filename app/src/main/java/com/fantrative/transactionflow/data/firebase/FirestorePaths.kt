package com.fantrative.transactionflow.data.firebase

import com.google.firebase.firestore.FirebaseFirestore

/** Seluruh path Firestore terpusat di sini (users/{uid}/...). */
object FirestorePaths {

    fun userDoc(uid: String) = "users/$uid"

    fun accounts(uid: String) = "users/$uid/accounts"

    fun account(uid: String, id: String) = "users/$uid/accounts/$id"

    fun transactions(uid: String) = "users/$uid/transactions"

    fun transaction(uid: String, id: String) = "users/$uid/transactions/$id"

    fun categories(uid: String) = "users/$uid/categories"

    fun category(uid: String, id: String) = "users/$uid/categories/$id"

    fun budgets(uid: String) = "users/$uid/budgets"

    fun budget(uid: String, id: String) = "users/$uid/budgets/$id"

    fun savingsGoals(uid: String) = "users/$uid/savings_goals"

    fun savingsGoal(uid: String, id: String) = "users/$uid/savings_goals/$id"

    fun savingsContributions(uid: String, goalId: String) =
        "users/$uid/savings_goals/$goalId/contributions"

    fun debts(uid: String) = "users/$uid/debts"

    fun debt(uid: String, id: String) = "users/$uid/debts/$id"

    fun debtPayments(uid: String, debtId: String) = "users/$uid/debts/$debtId/payments"

    fun receivables(uid: String) = "users/$uid/receivables"

    fun receivable(uid: String, id: String) = "users/$uid/receivables/$id"

    fun receivablePayments(uid: String, receivableId: String) =
        "users/$uid/receivables/$receivableId/payments"

    fun bills(uid: String) = "users/$uid/bills"

    fun bill(uid: String, id: String) = "users/$uid/bills/$id"

    fun subscriptions(uid: String) = "users/$uid/subscriptions"

    fun subscription(uid: String, id: String) = "users/$uid/subscriptions/$id"

    fun recurringTransactions(uid: String) = "users/$uid/recurring_transactions"

    fun recurringTransaction(uid: String, id: String) =
        "users/$uid/recurring_transactions/$id"

    fun transfers(uid: String) = "users/$uid/transfers"

    fun transfer(uid: String, id: String) = "users/$uid/transfers/$id"

    fun auditLogs(uid: String) = "users/$uid/audit_logs"

    fun backupsMetadata(uid: String) = "users/$uid/backups_metadata"

    fun settingsDoc(uid: String) = "users/$uid/settings/main"

    fun notificationSettingsDoc(uid: String) = "users/$uid/notification_settings/main"

    fun collection(db: FirebaseFirestore, path: String) = db.collection(path)
}
