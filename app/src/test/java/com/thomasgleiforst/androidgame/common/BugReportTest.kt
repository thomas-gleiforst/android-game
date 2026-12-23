package com.thomasgleiforst.androidgame.common

import com.thomasgleiforst.androidgame.Game
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BugReportTest {
    @Test
    fun issueUrlOpensTheFormWithTheGamePicked() {
        assertEquals(
            "https://github.com/thomas-gleiforst/android-game/issues/new?template=bug_report.yml" +
                "&title=Drop+%26+Merge%3A+&game=Drop+%26+Merge",
            BugReport.issueUrl("Drop & Merge"),
        )
    }

    @Test
    fun issueFormsListEveryGame() {
        for (form in listOf("bug_report.yml", "feature_request.yml")) {
            val lines = File("../.github/ISSUE_TEMPLATE/$form").readLines().map { it.trim() }
            for (where in Game.entries.map { it.title } + "Main menu") {
                assertTrue("$form is missing \"$where\"", "- $where" in lines)
            }
        }
    }
}
