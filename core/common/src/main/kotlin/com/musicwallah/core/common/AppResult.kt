package com.musicwallah.core.common

import kotlinx.coroutines.CancellationException

sealed interface AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>
    data class Error(
        val message: String,
        val cause: Throwable? = null,
        val code: ErrorCode = ErrorCode.UNKNOWN,
    ) : AppResult<Nothing>
}

enum class ErrorCode {
    NETWORK,
    RATE_LIMITED,
    RECAPTCHA_REQUIRED,
    UNAVAILABLE,
    AUTH_REQUIRED,
    PARSE_ERROR,
    UNKNOWN,
}

inline fun <T> appRunCatching(
    defaultCode: ErrorCode = ErrorCode.UNKNOWN,
    block: () -> T,
): AppResult<T> {
    return try {
        AppResult.Success(block())
    } catch (ce: CancellationException) {
        throw ce
    } catch (t: Throwable) {
        AppResult.Error(
            message = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName,
            cause = t,
            code = defaultCode,
        )
    }
}

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(transform(data))
    is AppResult.Error -> this
}

inline fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.data
