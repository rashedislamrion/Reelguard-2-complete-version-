package com.example.domain

import com.example.detector.ReelDetectors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MathChallengeGeneratorTest {

    @Test
    fun testBlockChallengeGeneratesQuestionsMatchingExpectedAnswer() {
        val rng = Random(42)
        for (difficulty in ChallengeDifficulty.entries) {
            for (escalation in 0..3) {
                val questions = MathChallengeGenerator.generateBlockChallengeSet(
                    difficulty = difficulty,
                    extensionsUsedToday = escalation,
                    count = 3,
                    random = rng,
                )
                assertEquals(3, questions.size)
                questions.forEach { (prompt, expectedAnswer) ->
                    assertTrue("Expected positive result for $prompt", expectedAnswer > 0)
                    assertEquals(expectedAnswer, evaluatePrompt(prompt))
                }
            }
        }
    }

    @Test
    fun testSettingsLockQuestionEvaluatesAccurately() {
        val rng = Random(7)
        ChallengeDifficulty.entries.forEach { diff ->
            val (prompt, expectedAnswer) = MathChallengeGenerator.generateSettingsLockQuestion(diff, rng)
            assertEquals(expectedAnswer, evaluatePrompt(prompt))
        }
    }

    @Test
    fun testDetectorsCoverMonitoredPackagesAndIgnoreExcludedScreens() {
        AppConfig.allMonitoredPackages.forEach { pkg ->
            assertTrue("Missing detector signature for $pkg", ReelDetectors.signatures.containsKey(pkg))
        }

        val (isReelsScreen1) = ReelDetectors.matchesSignatureFragments(
            packageName = "com.instagram.android",
            viewIds = listOf("com.instagram.android:id/clips_viewer_view_pager"),
            contentDescriptions = emptyList(),
        )
        assertTrue(isReelsScreen1)

        val (isReelsScreen2) = ReelDetectors.matchesSignatureFragments(
            packageName = "com.instagram.android",
            viewIds = listOf("com.instagram.android:id/direct_thread_recycler_view"),
            contentDescriptions = listOf("Reels"),
        )
        assertFalse(isReelsScreen2)

        val (isReelsScreen3) = ReelDetectors.matchesSignatureFragments(
            packageName = "com.facebook.katana",
            viewIds = emptyList(),
            contentDescriptions = listOf("রিলস"),
        )
        assertTrue(isReelsScreen3)
    }

    private fun evaluatePrompt(prompt: String): Int {
        val expr = prompt.removeSuffix("= ?").trim()
        val tokens = expr.split(" ")
        return when (tokens.size) {
            3 -> {
                val a = tokens[0].toInt()
                val b = tokens[2].toInt()
                when (tokens[1]) {
                    "+" -> a + b
                    "−", "-" -> a - b
                    "×" -> a * b
                    else -> error("Unknown operator ${tokens[1]}")
                }
            }
            5 -> {
                // a × b +/- c
                val a = tokens[0].toInt()
                val b = tokens[2].toInt()
                val c = tokens[4].toInt()
                require(tokens[1] == "×")
                val product = a * b
                when (tokens[3]) {
                    "+" -> product + c
                    "−", "-" -> product - c
                    else -> error("Unknown operator ${tokens[3]}")
                }
            }
            else -> error("Unexpected token count in $prompt")
        }
    }
}
