package service.plan

import com.github.jasonskd.infrastructure.session.SessionRunningException
import com.microsoft.playwright.Page
import domain.Course
import infrastructure.fetcher.CourseFetcher
import infrastructure.fetcher.VideoFetcher
import infrastructure.session.SessionHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import mu.KotlinLogging
import util.logger.CustomException
import util.logger.log

/**
 * SitePlanCreator 实现
 * 负责收集单个网站的课程和视频
 *
 * 所有方法都是 fire-and-forget，结果通过 state 呈现
 */
class SitePlanCreatorImpl(
    private val siteName: String,
    private val sessionHost: SessionHost,
    private val courseFetcher: CourseFetcher,
    private val videoFetcher: VideoFetcher
) : SitePlanCreator {

    private val logger = KotlinLogging.logger {}

    private val _state = MutableStateFlow<SitePlanCreationState>(SitePlanCreationState.Idle)
    override val state: StateFlow<SitePlanCreationState> = _state.asStateFlow()

    private val pages = mutableListOf<Page>()

    override suspend fun fetchCourses(coursePageUrl: String) {
        check(_state.value is SitePlanCreationState.Idle) {
            "fetchCourses requires Idle state, but was ${_state.value::class.simpleName}"
        }

        transitionTo(SitePlanCreationState.FetchingCourses)

        withContext(sessionHost.dispatcher) {
            val page = requestPage(coursePageUrl) ?: return@withContext

            val courses = courseFetcher.fetch(page, siteName).getOrTransitionFailed {
                SitePlanCreationException.CourseFetchFailedException(siteName, it)
            } ?: return@withContext

            transitionTo(SitePlanCreationState.CoursesReady(courses))
        }
    }

    override suspend fun fetchVideos(selectedIndices: List<Int>) {
        val currentState = _state.value
        check(currentState is SitePlanCreationState.CoursesReady) {
            "fetchVideos requires CoursesReady state, but was ${currentState::class.simpleName}"
        }

        val cachedCourses = currentState.courses
        selectedIndices.forEach { index ->
            check(index in cachedCourses.indices) {
                "Index $index out of bounds [0, ${cachedCourses.size})"
            }
        }

        val selectedCourses = selectedIndices.map { cachedCourses[it] }
        transitionTo(SitePlanCreationState.FetchingVideos(0, selectedCourses.size))

        withContext(sessionHost.dispatcher) {
            val courses = mutableListOf<Course>()

            for ((index, fetchedCourse) in selectedCourses.withIndex()) {
                val page = requestPage(fetchedCourse.url) ?: return@withContext

                val videos = videoFetcher.fetch(page, fetchedCourse.name).getOrTransitionFailed {
                    SitePlanCreationException.VideoFetchFailedException(fetchedCourse.name, it)
                } ?: return@withContext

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
    }

    override fun close() {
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

    private fun requestPage(url: String): Page? {
        val page = sessionHost.newPage(url).getOrElse {
            val exception = SessionRunningException.CreatingNewPageException()
            transitionTo(SitePlanCreationState.Failed(exception.displayName, exception))
            return null
        }
        pages.add(page)
        return page
    }
}
