package com.example.domain

import kotlin.random.Random

data class MathQuestion(
    val prompt: String,
    val expectedAnswer: Int,
)

/**
 * Generates arithmetic challenges whose difficulty scales with both user preference
 * and how many extensions have already been used today.
 */
object MathChallengeGenerator {

    fun generateBlockChallengeSet(
        difficulty: ChallengeDifficulty,
        extensionsUsedToday: Int,
        count: Int = 3,
        random: Random = Random.Default,
    ): List<MathQuestion> = List(count) { index ->
        generateSingleQuestion(difficulty, extensionsUsedToday + index / 2, random)
    }

    fun generateSettingsLockQuestion(
        difficulty: ChallengeDifficulty,
        random: Random = Random.Default,
    ): MathQuestion {
        return when (difficulty) {
            ChallengeDifficulty.EASY -> {
                val a = random.nextInt(14, 48)
                val b = random.nextInt(12, 39)
                MathQuestion("$a + $b = ?", a + b)
            }
            ChallengeDifficulty.MEDIUM -> {
                val a = random.nextInt(7, 15)
                val b = random.nextInt(6, 13)
                MathQuestion("$a × $b = ?", a * b)
            }
            ChallengeDifficulty.HARD -> {
                val a = random.nextInt(12, 26)
                val b = random.nextInt(6, 14)
                val c = random.nextInt(11, 35)
                MathQuestion("$a × $b + $c = ?", a * b + c)
            }
        }
    }

    fun generateSingleQuestion(
        difficulty: ChallengeDifficulty,
        escalationLevel: Int,
        random: Random = Random.Default,
    ): MathQuestion {
        val effectiveTier = when (difficulty) {
            ChallengeDifficulty.EASY -> escalationLevel.coerceAtLeast(0)
            ChallengeDifficulty.MEDIUM -> escalationLevel + 1
            ChallengeDifficulty.HARD -> escalationLevel + 2
        }

        return when {
            effectiveTier <= 0 -> {
                // 2-digit addition or subtraction
                if (random.nextBoolean()) {
                    val a = random.nextInt(18, 89)
                    val b = random.nextInt(14, 79)
                    MathQuestion("$a + $b = ?", a + b)
                } else {
                    val a = random.nextInt(45, 99)
                    val b = random.nextInt(12, a - 10)
                    MathQuestion("$a − $b = ?", a - b)
                }
            }
            effectiveTier == 1 -> {
                // 2-3 digit addition/subtraction or basic multiplication
                when (random.nextInt(3)) {
                    0 -> {
                        val a = random.nextInt(110, 399)
                        val b = random.nextInt(25, 99)
                        MathQuestion("$a + $b = ?", a + b)
                    }
                    1 -> {
                        val a = random.nextInt(120, 350)
                        val b = random.nextInt(28, 95)
                        MathQuestion("$a − $b = ?", a - b)
                    }
                    else -> {
                        val a = random.nextInt(11, 24)
                        val b = random.nextInt(4, 9)
                        MathQuestion("$a × $b = ?", a * b)
                    }
                }
            }
            effectiveTier == 2 -> {
                // Higher 2-3 digit arithmetic + 2-digit multiplication
                if (random.nextBoolean()) {
                    val a = random.nextInt(12, 29)
                    val b = random.nextInt(7, 14)
                    MathQuestion("$a × $b = ?", a * b)
                } else {
                    val a = random.nextInt(240, 680)
                    val b = random.nextInt(115, 230)
                    MathQuestion("$a − $b = ?", a - b)
                }
            }
            else -> {
                // Multi-step 2-3 digit arithmetic for repeated unlocks
                val a = random.nextInt(14, 32)
                val b = random.nextInt(8, 17)
                val c = random.nextInt(15, 65)
                if (random.nextBoolean()) {
                    MathQuestion("$a × $b + $c = ?", (a * b) + c)
                } else {
                    MathQuestion("$a × $b − $c = ?", (a * b) - c)
                }
            }
        }
    }
}
