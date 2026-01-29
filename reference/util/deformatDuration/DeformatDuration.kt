package com.github.jason_skd.util.deformatDuration

fun deformatDuration(formattedDuration: String): Int {
    val parts = formattedDuration.split(":").map { it.toIntOrNull() ?: 0 }
    return when (parts.size) {
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2] // HH:MM:SS
        2 -> parts[0] * 60 + parts[1]                 // MM:SS
        1 -> parts[0]                                 // SS
        else -> 0
    }
}