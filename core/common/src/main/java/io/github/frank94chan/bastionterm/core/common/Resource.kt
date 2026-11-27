package io.github.frank94chan.bastionterm.core.common

sealed interface Resource<out T> {
    data class Success<T>(val data: T) : Resource<T>
    data class Error(val throwable: Throwable, val message: String = throwable.message ?: "Unknown Error") : Resource<Nothing>
    data object Loading : Resource<Nothing>
}

inline fun <T> Resource<T>.onSuccess(action: (value: T) -> Unit): Resource<T> {
    if (this is Resource.Success) action(data)
    return this
}

inline fun <T> Resource<T>.onError(action: (throwable: Throwable, message: String) -> Unit): Resource<T> {
    if (this is Resource.Error) action(throwable, message)
    return this
}
