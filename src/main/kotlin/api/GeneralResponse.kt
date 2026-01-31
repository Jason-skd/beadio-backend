package com.github.jasonskd.api

sealed interface GeneralResponse<T> {
    val message: String?
    val data: T?
}