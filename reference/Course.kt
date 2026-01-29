package com.github.jason_skd.domain

import kotlinx.serialization.Serializable

@Serializable
class Course(
    val name: String,
    val url: String,
    val videos: Map<String, Video>,
) {
    val videoQuantity: Int = videos.size

    companion object {
        fun fromList(
            name: String,
            url: String,
            videoList: List<Video>
        ): Course {
            val videoMap = videoList.associateBy { it.name }
            return Course(
                name = name,
                url = url,
                videos = videoMap,
            )
        }
    }
}