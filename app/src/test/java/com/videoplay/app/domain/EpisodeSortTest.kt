package com.videoplay.app.domain

import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeSortTest {

    @Test
    fun episodeTenAfterTwo_sameSeason() {
        val titles = listOf(
            "Show S01E10.mp4",
            "Show S01E02.mp4",
            "Show S01E01.mp4"
        )
        val sorted = titles.sortedWith { a, b -> EpisodeSort.compare(a, b) }
        assertTrue(sorted == listOf("Show S01E01.mp4", "Show S01E02.mp4", "Show S01E10.mp4"))
    }

    @Test
    fun seasonTwoAfterSeasonOne() {
        val titles = listOf(
            "Show S02E01.mp4",
            "Show S01E10.mp4",
            "Show S02E10.mp4",
            "Show S01E02.mp4"
        )
        val sorted = titles.sortedWith { a, b -> EpisodeSort.compare(a, b) }
        assertTrue(
            sorted == listOf(
                "Show S01E02.mp4",
                "Show S01E10.mp4",
                "Show S02E01.mp4",
                "Show S02E10.mp4"
            )
        )
    }
}
