package com.github.jason_skd.infrastructure.courseFetcher

import com.microsoft.playwright.Page

fun interface CourseFetcher {
    fun fetch(page: Page): Result<List<FetchedCourse>>
}