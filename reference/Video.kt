package com.github.jason_skd.domain

import kotlinx.serialization.Serializable

@Serializable
class Video(
    val name: String,
    val url: String,
    val finished: Boolean = false,
    val duration: Int? = null,
    val watched: Int? = null
)