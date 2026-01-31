package com.github.jasonskd.api

enum class SessionExceptionType : ExceptionType {
    SESSION_ALREADY_EXISTS,
    SESSION_NOT_FOUND,
    SESSION_NOT_READY
}