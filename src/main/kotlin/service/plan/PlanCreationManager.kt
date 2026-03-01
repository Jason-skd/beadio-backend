package service.plan

import domain.SupportedSite
import kotlinx.coroutines.flow.StateFlow
import util.state.Closeable

interface PlanCreationManager : Closeable {
    val state: StateFlow<PlanCreationState>
    fun fetchAllCourses(): Result<Unit>
    fun fetchVideos(selection: Map<SupportedSite, List<Int>>): Result<Unit>
    fun savePlan(planName: String): Result<Unit>
}
