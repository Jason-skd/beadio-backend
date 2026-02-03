package infrastructure.persistent

import domain.Plan
import kotlin.io.path.Path

class JsonPlanFile(
    val planName: String
) : PlanFile, JsonPersistent<Plan>(
    serializer = Plan.serializer(),
    path = Path("data/plans/$planName.json")
) {
}