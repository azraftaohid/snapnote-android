package me.azraftaohid.snapnote.core.common

import kotlinx.coroutines.CancellationException

sealed interface AppResult<out T> {
    data class Success<out T>(
        val value: T,
    ) : AppResult<T>

    data class Error(
        val cause: Throwable,
        val message: String? = cause.message,
    ) : AppResult<Nothing>
}

inline fun <T> runAppCatching(block: () -> T): AppResult<T> =
    try {
        AppResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        AppResult.Error(e)
    }
