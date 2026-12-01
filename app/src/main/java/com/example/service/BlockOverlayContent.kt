package com.example.service

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.LimitEngine
import com.example.domain.LimitMode
import com.example.domain.MathChallengeGenerator
import com.example.domain.MathQuestion
import com.example.domain.ProgressSnapshot
import com.example.domain.RuntimeProtectionState
import com.example.ui.LocaleHelper
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalReelGuardColors
import com.example.ui.theme.MintSuccess
import com.example.ui.theme.ReelGuardTheme
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.delay

/**
 * Full-screen intervention overlay rendered when the user reaches their daily limit.
 * Features a 15-second anti-impulse cooling timer before unlocking the 3-question
 * custom-keypad math challenge, points redemption, Message Mode pass, and Go Home.
 */
@Composable
fun BlockOverlayContent(
    runtime: RuntimeProtectionState,
    progress: ProgressSnapshot,
    onMathSolvedUnlock: () -> Unit,
    onUsePointsUnlock: () -> Unit,
    onStartChatPass: () -> Unit,
    onGoHome: () -> Unit,
) {
    val settings = runtime.settings
    val budget = runtime.budget
    val baseContext = LocalContext.current
    val localizedContext = remember(settings.language) {
        LocaleHelper.localizedContext(baseContext, settings.language)
    }

    ReelGuardTheme(
        themeMode = settings.themeMode,
        accentPalette = settings.accentPalette,
        language = settings.language,
    ) {
        val extColors = LocalReelGuardColors.current
        var showingMathScreen by remember { mutableStateOf(false) }
        var coolingSecondsLeft by remember { mutableIntStateOf(15) }

        LaunchedEffect(Unit) {
            while (coolingSecondsLeft > 0) {
                delay(1_000L)
                coolingSecondsLeft -= 1
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .systemBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                if (!showingMathScreen) {
                    BlockMainView(
                        localizedContext = localizedContext,
                        runtime = runtime,
                        progress = progress,
                        coolingSecondsLeft = coolingSecondsLeft,
                        dangerColor = extColors.danger,
                        warningColor = extColors.warning,
                        skyColor = extColors.sky,
                        onOpenMath = { showingMathScreen = true },
                        onUsePointsUnlock = onUsePointsUnlock,
                        onStartChatPass = onStartChatPass,
                        onGoHome = onGoHome,
                    )
                } else {
                    MathChallengeView(
                        localizedContext = localizedContext,
                        runtime = runtime,
                        onBack = { showingMathScreen = false },
                        onAllSolved = onMathSolvedUnlock,
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockMainView(
    localizedContext: android.content.Context,
    runtime: RuntimeProtectionState,
    progress: ProgressSnapshot,
    coolingSecondsLeft: Int,
    dangerColor: Color,
    warningColor: Color,
    skyColor: Color,
    onOpenMath: () -> Unit,
    onUsePointsUnlock: () -> Unit,
    onStartChatPass: () -> Unit,
    onGoHome: () -> Unit,
) {
    val settings = runtime.settings
    val budget = runtime.budget
    val haptics = LocalHapticFeedback.current

    val canUseMath = LimitEngine.canUseMathExtension(budget, settings)
    val mathUnlockedAfterCooldown = coolingSecondsLeft <= 0 && canUseMath
    val canUsePoints = LimitEngine.canUsePointsExtension(budget)
    val canStartChat = LimitEngine.canStartChatPass(budget, settings, System.currentTimeMillis())

    val rewardUnit = if (settings.limitMode == LimitMode.TIME_ONLY) {
        localizedContext.getString(R.string.mins_unit)
    } else {
        localizedContext.getString(R.string.reels_unit)
    }
    val rewardCount = if (settings.limitMode == LimitMode.TIME_ONLY) {
        settings.mathRewardMinutes
    } else {
        settings.mathRewardReels
    }
    val extensionsRemaining = (settings.maxExtensionsPerDay - budget.extensionsUsedToday).coerceAtLeast(0)
    val chatRemaining = (settings.maxChatPassesPerDay - budget.chatPassesUsedToday).coerceAtLeast(0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 460.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top Capsule Badge
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dangerColor),
                )
                Icon(
                    painter = painterResource(R.drawable.ic_shield),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "ReelGuard",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = SpaceGroteskFontFamily),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 16.dp),
        ) {
            // Clean Shield Lock Emblem
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_shield_lock),
                    contentDescription = localizedContext.getString(R.string.block_title),
                    tint = dangerColor,
                    modifier = Modifier.size(40.dp),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = localizedContext.getString(R.string.block_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = localizedContext.getString(R.string.block_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Today's Stats Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${progress.reelsUsed} / ${progress.reelLimit}",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = dangerColor,
                        )
                        Text(
                            text = localizedContext.getString(R.string.reels_watched_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(MaterialTheme.colorScheme.outline),
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${LimitEngine.formatDurationMmSs(progress.secondsUsed)} / ${progress.timeLimitSeconds / 60}m",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = skyColor,
                        )
                        Text(
                            text = localizedContext.getString(R.string.time_spent_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Cooling Countdown Banner
            val coolingBorderColor = if (coolingSecondsLeft > 0) dangerColor.copy(alpha = 0.45f) else MintSuccess.copy(alpha = 0.45f)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, coolingBorderColor),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_air),
                        contentDescription = null,
                        tint = if (coolingSecondsLeft > 0) dangerColor else MintSuccess,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (coolingSecondsLeft > 0) {
                            localizedContext.getString(R.string.cooling_wait, coolingSecondsLeft)
                        } else {
                            localizedContext.getString(R.string.cooling_ready)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = if (coolingSecondsLeft > 0) dangerColor else MintSuccess,
                    )
                }
            }
        }

        // Action Stack
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // a) Solve Math
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOpenMath()
                },
                enabled = mathUnlockedAfterCooldown,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("block_solve_math_btn"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_calculate),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (canUseMath) {
                        localizedContext.getString(
                            R.string.solve_math_btn,
                            rewardCount,
                            rewardUnit,
                            extensionsRemaining,
                            settings.maxExtensionsPerDay,
                        )
                    } else {
                        localizedContext.getString(
                            R.string.max_extensions_used,
                            budget.extensionsUsedToday,
                            settings.maxExtensionsPerDay,
                        )
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }

            // b) Use Points
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onUsePointsUnlock()
                },
                enabled = canUsePoints,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("block_use_points_btn"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_stars),
                    contentDescription = null,
                    tint = if (canUsePoints) warningColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (canUsePoints) {
                        localizedContext.getString(R.string.use_points_btn, rewardCount, rewardUnit, budget.pointsBalance)
                    } else {
                        localizedContext.getString(R.string.not_enough_points, budget.pointsBalance)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }

            // c) Message Mode (Chat Pass)
            OutlinedButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onStartChatPass()
                },
                enabled = canStartChat,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("block_message_mode_btn"),
                shape = CircleShape,
                border = BorderStroke(
                    1.dp,
                    if (canStartChat) skyColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline,
                ),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chat),
                    contentDescription = null,
                    tint = if (canStartChat) skyColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (canStartChat) {
                        localizedContext.getString(
                            R.string.message_mode_btn,
                            settings.chatPassDurationMinutes,
                            chatRemaining,
                            settings.maxChatPassesPerDay,
                        )
                    } else {
                        localizedContext.getString(
                            R.string.message_mode_exhausted,
                            budget.chatPassesUsedToday,
                            settings.maxChatPassesPerDay,
                        )
                    },
                    color = if (canStartChat) skyColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }

            // d) Go Home
            TextButton(
                onClick = onGoHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("block_go_home_btn"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Home,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = localizedContext.getString(R.string.go_home_btn),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun MathChallengeView(
    localizedContext: android.content.Context,
    runtime: RuntimeProtectionState,
    onBack: () -> Unit,
    onAllSolved: () -> Unit,
) {
    val settings = runtime.settings
    val budget = runtime.budget
    val haptics = LocalHapticFeedback.current
    val extColors = LocalReelGuardColors.current

    var questions by remember {
        mutableStateOf(
            MathChallengeGenerator.generateBlockChallengeSet(
                difficulty = settings.challengeDifficulty,
                extensionsUsedToday = budget.extensionsUsedToday,
                count = 3,
            ),
        )
    }
    var currentIndex by remember { mutableIntStateOf(0) }
    var typedAnswer by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    val currentQuestion: MathQuestion = questions[currentIndex]

    fun submitAnswer() {
        val parsed = typedAnswer.toIntOrNull()
        if (parsed == currentQuestion.expectedAnswer) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            showError = false
            if (currentIndex >= questions.lastIndex) {
                onAllSolved()
            } else {
                currentIndex += 1
                typedAnswer = ""
            }
        } else {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            showError = true
            // Any wrong answer resets and generates 3 fresh questions
            questions = MathChallengeGenerator.generateBlockChallengeSet(
                difficulty = settings.challengeDifficulty,
                extensionsUsedToday = budget.extensionsUsedToday,
                count = 3,
            )
            currentIndex = 0
            typedAnswer = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 460.dp)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = localizedContext.getString(R.string.cancel),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = localizedContext.getString(R.string.math_challenge_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = localizedContext.getString(R.string.question_progress, currentIndex + 1),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // Progress Segments
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(3) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(
                            if (idx <= currentIndex) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        ),
                )
            }
        }

        // Equation Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                1.5.dp,
                if (showError) extColors.danger else MaterialTheme.colorScheme.outline,
            ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = currentQuestion.prompt,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = SpaceGroteskFontFamily,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .width(156.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(
                            width = 2.dp,
                            color = if (showError) extColors.danger else MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(14.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (typedAnswer.isEmpty()) "—" else typedAnswer,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (typedAnswer.isEmpty()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }

                AnimatedVisibility(visible = showError) {
                    Text(
                        text = localizedContext.getString(R.string.wrong_answer_reset),
                        style = MaterialTheme.typography.labelMedium,
                        color = extColors.danger,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        }

        // Custom Numeric Keypad (no system keyboard!)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
            )
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { digit ->
                        KeypadButton(
                            modifier = Modifier.weight(1f),
                            onClick = {
                                showError = false
                                if (typedAnswer.length < 5) {
                                    typedAnswer += digit
                                }
                            },
                        ) {
                            Text(
                                text = digit,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                KeypadButton(
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    onClick = {
                        showError = false
                        if (typedAnswer.isNotEmpty()) {
                            typedAnswer = typedAnswer.dropLast(1)
                        }
                    },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_backspace),
                        contentDescription = "Backspace",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
                    )
                }
                KeypadButton(
                    modifier = Modifier.weight(1f),
                    onClick = {
                        showError = false
                        if (typedAnswer.length < 5) {
                            typedAnswer += "0"
                        }
                    },
                ) {
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                KeypadButton(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("math_submit_btn"),
                    containerColor = MaterialTheme.colorScheme.primary,
                    onClick = {
                        if (typedAnswer.isNotEmpty()) {
                            submitAnswer()
                        }
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Submit",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun KeypadButton(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
