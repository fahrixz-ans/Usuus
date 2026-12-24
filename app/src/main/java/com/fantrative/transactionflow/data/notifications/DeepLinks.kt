package com.fantrative.transactionflow.data.notifications

/** Deep link URI aplikasi: transactionflow://... (dipakai notifikasi). */
object DeepLinks {

    const val SCHEME = "transactionflow"

    const val HOME = "$SCHEME://home"
    const val ADD_TRANSACTION = "$SCHEME://transaction/add"
    const val HISTORY = "$SCHEME://history"
    const val REPORTS = "$SCHEME://reports"
    const val CALENDAR = "$SCHEME://calendar"
    const val ACCOUNTS = "$SCHEME://accounts"
    const val BUDGET = "$SCHEME://budget"
    const val SAVINGS = "$SCHEME://savings"
    const val DEBTS = "$SCHEME://debts"
    const val BILLS = "$SCHEME://bills"
    const val SUBSCRIPTIONS = "$SCHEME://subscriptions"
    const val BACKUP = "$SCHEME://backup"
    const val SECURITY = "$SCHEME://security"
    const val NOTIFICATION_SETTINGS = "$SCHEME://settings/notifications"

    fun transactionDetail(id: String) = "$SCHEME://transaction/detail/$id"
}
