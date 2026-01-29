package com.github.jason_skd.infrastructure.persistence

interface Persistent<T> {
    fun read(): Result<T>
    fun update(entity: T): Result<Unit>
    fun hasEntity(): Boolean
    fun delete(): Result<Unit>
}