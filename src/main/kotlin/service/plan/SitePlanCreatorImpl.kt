package service.plan

import com.microsoft.playwright.Page
import domain.Course
import infrastructure.fetcher.CourseFetcher
import infrastructure.fetcher.VideoFetcher
import infrastructure.session.SessionHost
import com.github.jasonskd.infrastructure.session.SessionRunningException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mu.KotlinLogging
import util.logger.CustomException
import util.logger.log

/**
 * SitePlanCreator 实现
 * 负责收集单个网站的课程和视频
 *
 * 所有方法都是 fire-and-forget：
 * - 内部状态校验，不符合返回 Result.failure
 * - 实际工作在 sessionHost.dispatcher 上异步执行
 * - 结果通过 state 呈现
 */
class SitePlanCreatorImpl(
    override val siteName: String,
    private val coursePageUrl: String,
    private val sessionHost: SessionHost,
    private val courseFetcher: CourseFetcher,
    private val videoFetcher: VideoFetcher
) : SitePlanCreator {

    private val logger = KotlinLogging.logger {}

    private val _state = MutableStateFlow<SitePlanCreationState>(SitePlanCreationState.Idle)
    override val state: StateFlow<SitePlanCreationState> = _state.asStateFlow()

    private val scope = CoroutineScope(sessionHost.dispatcher + SupervisorJob())
    private val pages = mutableListOf<Page>()

    override fun fetchCourses(): Result<Unit> {
        if (_state.value !is SitePlanCreationState.Idle) {
            return Result.failure(
                SitePlanCreationException.InvalidStateException(
                    expectedState = "Idle",
                    actualState = _state.value::class.simpleName ?: "Unknown"
                )
            )
        }

        scope.launch {
            transitionTo(SitePlanCreationState.FetchingCourses)

            val page = requestPage(coursePageUrl) ?: return@launch

            val courses = courseFetcher.fetch(page, siteName).getOrTransitionFailed {
                SitePlanCreationException.CourseFetchFailedException(siteName, it)
            } ?: return@launch

            transitionTo(SitePlanCreationState.CoursesReady(courses))
        }

        return Result.success(Unit)
    }

    override fun fetchVideos(selectedIndices: List<Int>): Result<Unit> {
        val currentState = _state.value
        if (currentState !is SitePlanCreationState.CoursesReady) {
            return Result.failure(
                SitePlanCreationException.InvalidStateException(
                    expectedState = "CoursesReady",
                    actualState = currentState::class.simpleName ?: "Unknown"
                )
            )
        }

        val cachedCourses = currentState.courses
        for (index in selectedIndices) {
            if (index !in cachedCourses.indices) {
                return Result.failure(
                    SitePlanCreationException.IndexOutOfBoundsException(
                        index = index,
                        size = cachedCourses.size
                    )
                )
            }
        }

        val selectedCourses = selectedIndices.map { cachedCourses[it] }

        scope.launch {
            transitionTo(SitePlanCreationState.FetchingVideos(0, selectedCourses.size))

            val courses = mutableListOf<Course>()

            for ((index, fetchedCourse) in selectedCourses.withIndex()) {
                val page = requestPage(fetchedCourse.url) ?: return@launch

                val videos = videoFetcher.fetch(page, fetchedCourse.name).getOrTransitionFailed {
                    SitePlanCreationException.VideoFetchFailedException(fetchedCourse.name, it)
                } ?: return@launch

                courses.add(
                    Course(
                        name = fetchedCourse.name,
                        url = fetchedCourse.url,
                        videos = videos.associateBy { it.name }
                    )
                )

                transitionTo(SitePlanCreationState.FetchingVideos(index + 1, selectedCourses.size))
            }

            transitionTo(SitePlanCreationState.VideosReady(courses))
        }

        return Result.success(Unit)
    }

    override fun close() {
        scope.cancel()
        runCatching {
            pages.forEach { it.close() }
        }
    }

    private fun transitionTo(newState: SitePlanCreationState) {
        val oldState = _state.value
        _state.value = newState
        logger.debug { "[$siteName] State: ${oldState::class.simpleName} -> ${newState::class.simpleName}" }

        if (newState is SitePlanCreationState.Failed) {
            val exception = newState.exception
            if (exception is CustomException) {
                logger.log(newState.exception)
            } else {
                logger.error { exception }
            }
        }
    }

    /**
     * Result<T>.getOrElse + transitionTo(Failed) + return 的模板代码简化
     * @return T? 成功时返回值，失败时 transition 并返回 null (配合 ?: return 使用)
     */
    private inline fun <T> Result<T>.getOrTransitionFailed(
        exceptionFactory: (Throwable) -> SitePlanCreationException
    ): T? = fold(
        onSuccess = { it },
        onFailure = { error ->
            val exception = exceptionFactory(error)
            transitionTo(SitePlanCreationState.Failed(exception.displayName, exception))
            null
        }
    )

    private fun requestPage(url: String? = null): Page? {
        val page = sessionHost.newPage(url).getOrElse {
            val exception = SessionRunningException.CreatingNewPageException()
            transitionTo(SitePlanCreationState.Failed(exception.displayName, exception))
            return null
        }
        pages.add(page)
        return page
    }
}
