package service.plan

import domain.Plan

interface PlansManager {
    fun getAllPlanNames(): List<String>
    fun getPlan(name: String): Result<Plan>
    fun deletePlan(name: String): Result<Unit>
}
