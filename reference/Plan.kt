package com.github.jason_skd.domain

import kotlinx.serialization.Serializable

@Serializable
data class Plan(
    val courses: Map<String, Course>,
) {
    val courseQuantity: Int = courses.size

    companion object {
        fun fromList(
            courseList: List<Course>
        ): Plan {
            val courseMap = courseList.associateBy { it.name }
            return Plan(
                courses = courseMap,
            )
        }
    }
}