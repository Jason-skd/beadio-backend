package service.plan

import com.microsoft.playwright.Page
import domain.Course
import domain.SupportedSite
import infrastructure.fetcher.CourseFetcher
import infrastructure.fetcher.VideoFetcher
import infrastructure.session.SessionHost
import kotlinx.coroutines.launch
import util.state.AbstractStateMachine

class SitePlanCreatorImpl(
    override val site: SupportedSite,
    private val sessionHost: SessionHost,
    private val courseFetcher: CourseFetcher,
    private val videoFetcher: VideoFetcher
) : SitePlanCreator, AbstractStateMachine<SitePlanCreationState>(
    SitePlanCreationState.Idle,
    dispatcher = sessionHost.dispatcher
) {

    private val pages = mutableListOf<Page>()

    override fun fetchCourses(): Result<Unit> {
        requireState<SitePlanCreationState.Idle>().getOrElse { return Result.failure(it) }

        scope.launch {
            transitionTo(SitePlanCreationState.FetchingCourses)

            val page = requestPage() ?: return@launch

            val courses = getOrTransitionFailed(courseFetcher.fetch(page, site.name)) {
                SitePlanCreationState.Failed(it)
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

                val videos = getOrTransitionFailed(videoFetcher.fetch(page, fetchedCourse.name)) {
                    SitePlanCreationState.Failed(it)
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

    override suspend fun onCleanup() {
        pages.forEach { it.close() }
    }

    private fun requestPage(url: String? = null): Page? {
        val page = getOrTransitionFailed(sessionHost.newPage(url)) {
            SitePlanCreationState.Failed(it)
        } ?: return null
        pages.add(page)
        return page
    }
}
