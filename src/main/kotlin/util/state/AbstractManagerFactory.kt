package util.state

import kotlinx.coroutines.flow.StateFlow

// Manager 生命周期基类
// 提供 getManager/getState/close 的共享实现
abstract class AbstractManagerFactory<M : AutoCloseable, S : State> : AutoCloseable {

    protected var currentManager: M? = null

    protected abstract val managerStateFlow: (M) -> StateFlow<S>
    protected abstract fun notFoundException(): Throwable

    fun getManager(): Result<M> {
        val manager = currentManager ?: return Result.failure(notFoundException())
        return Result.success(manager)
    }

    fun getState(): Result<S> {
        val manager = currentManager ?: return Result.failure(notFoundException())
        return Result.success(managerStateFlow(manager).value)
    }

    override fun close() {
        currentManager?.close()
        currentManager = null
    }
}
