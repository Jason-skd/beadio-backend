package infrastructure.persistent

interface Persistent<T> {
    fun read(): Result<T>
    fun create(entity: T): Result<Unit>
    fun hasEntity(): Boolean
    fun delete(): Result<Unit>

    /**
     * 原子性地读取-修改-写入
     * transform 函数在持有文件锁的情况下执行，确保整个操作的原子性
     */
    fun update(transform: (T) -> T): Result<Unit>
}