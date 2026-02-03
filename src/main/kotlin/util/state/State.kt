package util.state

/**
 * 状态标记接口
 * 所有状态机的状态类应实现此接口
 */
interface State {
    val displayName: String
}

/**
 * 失败状态标记接口
 * 状态机中的 Failed 状态应实现此接口
 */
interface FailedState : State {
    val exception: Throwable
}
