package infrastructure.persistent

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.*

open class JsonPersistent<T>(private val serializer: KSerializer<T>, path: Path) : Persistent<T> {
    private val json = Json { prettyPrint = true }

    companion object {
        private val baseDir: Path? = System.getProperty("beadio.data.dir")?.let { Path(it) }

        // 文件路径级别的锁，确保不同实例访问同一文件时互斥
        private val fileLocks = ConcurrentHashMap<Path, Any>()

        private fun getLock(path: Path): Any {
            // normalize() 确保相对路径和绝对路径指向同一文件时用同一个锁
            return fileLocks.getOrPut(path.normalize()) { Any() }
        }
    }

    private val path: Path = baseDir?.resolve(path) ?: path

    override fun read(): Result<T> = runCatching {
        synchronized(getLock(path)) {
            val context = path.readText()
            json.decodeFromString(serializer, context)
        }
    }

    override fun create(entity: T): Result<Unit> = runCatching {
        synchronized(getLock(path)) {
            path.createParentDirectories()
            val context = json.encodeToString(serializer, entity)
            path.writeText(context)
        }
    }

    override fun hasEntity(): Boolean {
        // hasEntity 是只读操作，但为了与其他操作互斥，也需要加锁
        synchronized(getLock(path)) {
            return path.exists()
        }
    }

    override fun delete(): Result<Unit> = runCatching {
        synchronized(getLock(path)) {
            path.deleteExisting()
        }
    }

    override fun update(transform: (T) -> T): Result<Unit> = runCatching {
        synchronized(getLock(path)) {
            val context = path.readText()
            val current = json.decodeFromString(serializer, context)
            val updated = transform(current)
            val newContext = json.encodeToString(serializer, updated)
            path.writeText(newContext)
        }
    }
}