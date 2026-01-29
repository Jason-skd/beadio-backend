package com.github.jason_skd.infrastructure.persistence.impl

import com.github.jason_skd.infrastructure.persistence.Persistent
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.nio.file.Path
import kotlin.io.path.*

open class JsonPersistent<T>(private val serializer: KSerializer<T>, private val path: Path) : Persistent<T> {
    private val json = Json { prettyPrint = true }

    override fun read(): Result<T> = runCatching {
        val context = path.readText()
        json.decodeFromString(serializer, context)
    }

    override fun update(entity: T): Result<Unit> = runCatching {
        path.createParentDirectories()
        val context = json.encodeToString(serializer, entity)
        path.writeText(context)
    }

    override fun hasEntity(): Boolean {
        return path.exists()
    }

    override fun delete(): Result<Unit> = runCatching {
        path.deleteExisting()
    }
}