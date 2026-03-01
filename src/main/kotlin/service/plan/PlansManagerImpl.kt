package service.plan

import domain.Plan
import infrastructure.persistent.PlanFile
import java.nio.file.Path
import kotlin.io.path.Path
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.nameWithoutExtension

class PlansManagerImpl(
    private val planFileFactory: (String) -> PlanFile,
    plansDirectory: Path = Path("data/plans")
) : PlansManager {
    private val plansDirectory: Path = run {
        val baseDir = System.getProperty("beadio.data.dir")?.let { Path(it) }
        baseDir?.resolve(plansDirectory) ?: plansDirectory
    }

    private val planFiles = mutableMapOf<String, PlanFile>()

    override fun getAllPlanNames(): List<String> {
        if (!plansDirectory.exists()) return emptyList()
        return plansDirectory.listDirectoryEntries("*.json")
            .map { it.nameWithoutExtension }
            .sorted()
    }

    override fun getPlan(name: String): Result<Plan> {
        val planFile = planFiles.getOrPut(name) { planFileFactory(name) }
        if (!planFile.hasEntity()) {
            return Result.failure(PlanNotFoundException(name))
        }
        return planFile.read()
    }

    override fun deletePlan(name: String): Result<Unit> {
        val planFile = planFiles.getOrPut(name) { planFileFactory(name) }
        if (!planFile.hasEntity()) {
            return Result.failure(PlanNotFoundException(name))
        }
        val result = planFile.delete()
        if (result.isSuccess) {
            planFiles.remove(name)
        }
        return result
    }
}
