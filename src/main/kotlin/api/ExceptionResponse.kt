package com.github.jasonskd.api

sealed interface ExceptionResponse<T> : GeneralResponse<T> {
    val exceptionType: ExceptionType
}