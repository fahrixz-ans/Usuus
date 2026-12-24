package com.fantrative.transactionflow.core

/**
 * Wrapper hasil operasi dengan pesan galat siap tampil (Bahasa Indonesia).
 * Seluruh helper (dataOrNull, onSuccess, dst.) adalah MEMBER sehingga cukup
 * mengimpor AppResult tanpa impor tambahan.
 */
sealed interface AppResult<out T> {

    data class Success<T>(val data: T) : AppResult<T> {
        override fun dataOrNull(): T = data
    }

    data class Failure(val message: String, val cause: Throwable? = null) : AppResult<Nothing> {
        override fun dataOrNull(): Nothing? = null
    }

    fun dataOrNull(): T?

    fun getOrNull(): T? = dataOrNull()

    fun <R> map(transform: (T) -> R): AppResult<R> = when (this) {
        is Success -> Success(transform(data))
        is Failure -> this
    }

    suspend fun onSuccess(block: suspend (T) -> Unit): AppResult<T> {
        if (this is Success) block(data)
        return this
    }

    suspend fun onFailure(block: suspend (String) -> Unit): AppResult<T> {
        if (this is Failure) block(message)
        return this
    }

    companion object {
        fun <T> success(data: T): AppResult<T> = Success(data)
        fun failure(message: String, cause: Throwable? = null): AppResult<Nothing> =
            Failure(message, cause)
    }
}

/** Menjalankan blok suspend dan menangkap exception menjadi Failure. */
suspend fun <T> appResult(fallbackMessage: String, block: suspend () -> T): AppResult<T> =
    try {
        AppResult.Success(block())
    } catch (t: Throwable) {
        if (t is kotlinx.coroutines.CancellationException) throw t
        AppResult.Failure(t.message?.takeIf { it.isNotBlank() } ?: fallbackMessage, t)
    }
