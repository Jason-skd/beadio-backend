package service.plan

import com.microsoft.playwright.Page
import domain.Course
import infrastructure.fetcher.CourseFetcher
import infrastructure.fetcher.VideoFetcher
import infrastructure.session.SessionHost
import com.github.jasonskd.infrastructure.session.SessionRunningException
import domain.InvalidStateException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import mu.KLogger
import mu.KotlinLogging
import util.state.AbstractStateMachine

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
    private val sessionHost: SessionHost,
    private val courseFetcher: CourseFetcher,
    private val videoFetcher: VideoFetcher
) : SitePlanCreator, AbstractStateMachine<SitePlanCreationState>(SitePlanCreationState.Idle) {

    override val logger: KLogger = KotlinLogging.logger {}

    private val scope = CoroutineScope(sessionHost.dispatcher + SupervisorJob())
    private val pages = mutableListOf<Page>()

    override fun fetchCourses(): Result<Unit> {
        requireState<SitePlanCreationState.Idle>().onFailure { return Result.failure(it) }

        scope.launch {
            transitionTo(SitePlanCreationState.FetchingCourses)

            val page = requestPage() ?: return@launch

            val courses = getOrTransitionFailed(
                courseFetcher.fetch(page, siteName)
            ) {
                val ex = SitePlanCreationException.CourseFetchFailedException(siteName, it)
                SitePlanCreationState.Failed(ex.displayName, ex)
            } ?: return@launch

            transitionTo(SitePlanCreationState.CoursesReady(courses))
        }

        return Result.success(Unit)
    }

    override fun fetchVideos(selectedIndices: List<Int>): Result<Unit> {
        val currentState = requireState<SitePlanCreationState.CoursesReady>()
            .getOrElse { return Result.failure(it) }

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

                val videos = getOrTransitionFailed(
                    videoFetcher.fetch(page, fetchedCourse.name)
                ) {
                    val ex = SitePlanCreationException.VideoFetchFailedException(fetchedCourse.name, it)
                    SitePlanCreationState.Failed(ex.displayName, ex)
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

    override suspend fun cleanup() {
        scope.cancel()

        scope.coroutineContext[Job]?.join()

        pages.forEach { it.close() }
    }

    private fun requestPage(url: String? = null): Page? {
        val page = getOrTransitionFailed(sessionHost.newPage(url)) {
            val ex = SessionRunningException.CreatingNewPageException()
            SitePlanCreationState.Failed(ex.displayName, ex)
        } ?: return null
        pages.add(page)
        return page
    }
}
