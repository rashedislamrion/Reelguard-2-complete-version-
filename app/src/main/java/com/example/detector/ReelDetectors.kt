package com.example.detector

import com.example.domain.DetectionMode

/**
 * Pure Kotlin NodeSnapshot tree representation for deterministic, unit-testable evaluation
 * with ZERO Android framework dependencies.
 */
data class NodeSnapshot(
    val viewId: String? = null,
    val className: String? = null,
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
    val scrollable: Boolean = false,
    val selected: Boolean = false,
    val descKeyword: String? = null,
    val children: List<NodeSnapshot> = emptyList(),
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val area: Int get() = width * height
}

/**
 * Pure Kotlin multi-signal screen detector for Reels, Shorts, and TikTok.
 *
 * PRIVACY GUARANTEE:
 * 1. Inspects only viewIdResourceName, className, bounds, scrollable, selected flags.
 * 2. Matches contentDescription only against short, non-PII navigation keywords.
 * 3. Never reads node text or message content.
 */
object ReelDetectors {

    const val MAX_TRAVERSAL_DEPTH = 12

    data class AppDetectorSignature(
        val viewIdFragments: List<String>,
        val contentDescKeywords: List<String>,
        val excludedViewIdFragments: List<String> = emptyList(),
        val countEveryMainFeedSwipe: Boolean = false,
        val requiresShortsSpecificId: Boolean = false,
    )

    data class DetectionResult(
        val isReelsScreen: Boolean,
        val score: Int = 0,
        val matchedIds: List<String> = emptyList(),
        val selectedTabMatches: List<String> = emptyList(),
        val excludedMatch: String? = null,
        val matchedRule: String = "idle",
    )

    /**
     * Commented map of package name -> detection signature.
     */
    val signatures: Map<String, AppDetectorSignature> = mapOf(
        // Facebook (Main)
        "com.facebook.katana" to AppDetectorSignature(
            viewIdFragments = listOf(
                "reels_viewer",
                "reel_viewer",
                "fb_shorts",
                "reels_player",
                "reels_video",
                "short_form_video",
                "reels_tab_player",
                "clips_viewer",
                "video_pager",
                "fullscreen_video",
            ),
            contentDescKeywords = listOf("Reels", "Reel", "রিলস", "রিল"),
            excludedViewIdFragments = listOf(
                "messenger_thread_list",
                "facebook_messenger_chat",
                "direct_inbox_container",
            ),
        ),
        // Facebook Lite
        "com.facebook.lite" to AppDetectorSignature(
            viewIdFragments = listOf(
                "reels",
                "reel_player",
                "fb_shorts",
                "short_video",
                "video_pager",
            ),
            contentDescKeywords = listOf("Reels", "Reel", "রিলস", "রিল"),
            excludedViewIdFragments = listOf(
                "messenger_thread_list",
            ),
        ),
        // Instagram
        "com.instagram.android" to AppDetectorSignature(
            viewIdFragments = listOf(
                "clips_viewer_view_pager",
                "clips_viewer_container",
                "clips_tab",
                "clips_swipe_refresh_container",
                "clips_viewer",
                "clips_video",
                "clips_ufi",
                "clips_media",
                "reel_viewer",
                "clips_swipe",
                "reels_viewer",
            ),
            contentDescKeywords = listOf("Reels", "Reel", "রিলস", "রিল"),
            excludedViewIdFragments = listOf(
                "direct_inbox",
                "direct_thread",
                "message_list_container",
            ),
        ),
        // Instagram Lite
        "com.instagram.lite" to AppDetectorSignature(
            viewIdFragments = listOf(
                "clips_viewer",
                "clips",
                "reel_viewer",
                "reels",
                "video_pager",
            ),
            contentDescKeywords = listOf("Reels", "Reel", "রিলস", "রিল"),
            excludedViewIdFragments = listOf(
                "direct_inbox",
                "direct_thread",
            ),
        ),
        // TikTok (Global)
        "com.zhiliaoapp.musically" to AppDetectorSignature(
            viewIdFragments = listOf(
                "main_feed",
                "feed_pager",
                "vertical_view_pager",
                "video_view",
                "player_view",
                "feed_item",
                "aweme",
                "fullscreen_video",
            ),
            contentDescKeywords = listOf("For You", "Following", "Reels", "রিলস"),
            excludedViewIdFragments = listOf(
                "im_chat_list",
                "chat_room",
            ),
            countEveryMainFeedSwipe = true,
        ),
        // TikTok Lite
        "com.zhiliaoapp.musically.go" to AppDetectorSignature(
            viewIdFragments = listOf(
                "main_feed",
                "feed_pager",
                "vertical_view_pager",
                "video_view",
                "player_view",
            ),
            contentDescKeywords = listOf("For You", "Following", "Reels", "রিলস"),
            excludedViewIdFragments = listOf(
                "im_chat_list",
            ),
            countEveryMainFeedSwipe = true,
        ),
        // TikTok (Asia / Trill)
        "com.ss.android.ugc.trill" to AppDetectorSignature(
            viewIdFragments = listOf(
                "main_feed",
                "feed_pager",
                "vertical_view_pager",
                "video_view",
                "player_view",
                "aweme",
            ),
            contentDescKeywords = listOf("For You", "Following", "Reels", "রিলস"),
            excludedViewIdFragments = listOf(
                "im_chat_list",
            ),
            countEveryMainFeedSwipe = true,
        ),
        // YouTube (Shorts only)
        "com.google.android.youtube" to AppDetectorSignature(
            viewIdFragments = listOf(
                "reel_player_page_container",
                "reel_recycler",
                "reel_watch",
                "shorts_pivot",
                "reel_time_bar",
                "reel_player",
                "shorts_player",
                "root_shorts",
                "shorts_pager",
            ),
            contentDescKeywords = listOf("Shorts", "রিলস"),
            excludedViewIdFragments = listOf(
                "watch_while_time_bar_container",
            ),
            requiresShortsSpecificId = true,
        ),
    )

    private val VERTICAL_SCROLLABLE_CLASSES = listOf(
        "androidx.viewpager2.widget.ViewPager2",
        "androidx.viewpager.widget.ViewPager",
        "androidx.recyclerview.widget.RecyclerView",
        "android.widget.ListView",
    )

    /**
     * Pure Kotlin evaluation of a pre-built NodeSnapshot tree against package signatures and detection mode.
     */
    fun evaluate(
        packageName: String,
        snapshot: NodeSnapshot?,
        screenWidthPx: Int,
        screenHeightPx: Int,
        recentVerticalScroll: Boolean,
        recentScrollCountLast5s: Int = 0,
        detectionMode: DetectionMode = DetectionMode.AUTO,
    ): DetectionResult {
        val sig = signatures[packageName]
            ?: return DetectionResult(isReelsScreen = false, matchedRule = "unknown_pkg")

        if (snapshot == null) {
            return DetectionResult(isReelsScreen = false, matchedRule = "no_snapshot")
        }

        val screenArea = (screenWidthPx.coerceAtLeast(1)) * (screenHeightPx.coerceAtLeast(1))
        val minExclusionHeight = (screenHeightPx * 0.5f).toInt()
        val minExclusionArea = (screenArea * 0.5f).toInt()

        val matchedIds = mutableListOf<String>()
        val selectedTabMatches = mutableListOf<String>()
        val largeExcludedMatches = mutableListOf<String>()
        var hasFullScreenScrollable = false

        fun scanRecursive(node: NodeSnapshot, depth: Int) {
            if (depth > MAX_TRAVERSAL_DEPTH) return

            val viewId = node.viewId?.lowercase()
            if (!viewId.isNullOrEmpty()) {
                // High-confidence exclusion check ONLY on large nodes (>= 50% screen height or area)
                val isLargeNode = node.height >= minExclusionHeight || node.area >= minExclusionArea
                if (isLargeNode) {
                    val excluded = sig.excludedViewIdFragments.firstOrNull { viewId.contains(it.lowercase()) }
                    if (excluded != null && excluded !in largeExcludedMatches) {
                        largeExcludedMatches.add(excluded)
                    }
                }

                val matchedId = sig.viewIdFragments.firstOrNull { viewId.contains(it.lowercase()) }
                if (matchedId != null && matchedId !in matchedIds) {
                    matchedIds.add(matchedId)
                }
            }

            if (node.descKeyword != null) {
                if (node.selected && node.descKeyword !in selectedTabMatches) {
                    selectedTabMatches.add(node.descKeyword)
                }
            }

            if (!hasFullScreenScrollable && node.scrollable) {
                val cls = node.className ?: ""
                val isPagerOrList = VERTICAL_SCROLLABLE_CLASSES.any { cls.contains(it) } ||
                    cls.contains("Pager", ignoreCase = true) ||
                    cls.contains("RecyclerView", ignoreCase = true)
                if (isPagerOrList) {
                    val heightRatio = node.height.toFloat() / screenHeightPx.toFloat().coerceAtLeast(1f)
                    val widthRatio = node.width.toFloat() / screenWidthPx.toFloat().coerceAtLeast(1f)
                    if (heightRatio >= 0.85f && widthRatio >= 0.90f) {
                        hasFullScreenScrollable = true
                    }
                }
            }

            for (child in node.children) {
                scanRecursive(child, depth + 1)
            }
        }

        scanRecursive(snapshot, depth = 0)

        var score = 0
        if (matchedIds.isNotEmpty()) score += 2
        if (selectedTabMatches.isNotEmpty()) score += 2
        if (hasFullScreenScrollable) score += 1
        if (recentVerticalScroll && hasFullScreenScrollable) score += 1

        if (largeExcludedMatches.isNotEmpty()) {
            score -= 3
        }

        // YouTube Shorts strict requirement: must have Shorts view ID or active Shorts tab
        if (sig.requiresShortsSpecificId) {
            val hasShortsSignal = matchedIds.isNotEmpty() ||
                selectedTabMatches.any { it.contains("Shorts", ignoreCase = true) }
            if (!hasShortsSignal) {
                score = 0
            }
        }

        val isReelsByScore = score >= 2 && largeExcludedMatches.isEmpty()

        if (detectionMode == DetectionMode.STRICT) {
            return DetectionResult(
                isReelsScreen = isReelsByScore,
                score = score,
                matchedIds = matchedIds,
                selectedTabMatches = selectedTabMatches,
                excludedMatch = largeExcludedMatches.firstOrNull(),
                matchedRule = if (isReelsByScore) "strict_score:$score" else "strict_failed:$score",
            )
        }

        if (detectionMode == DetectionMode.AGGRESSIVE || sig.countEveryMainFeedSwipe) {
            val aggressiveReels = hasFullScreenScrollable && (recentVerticalScroll || sig.countEveryMainFeedSwipe) && largeExcludedMatches.isEmpty()
            return DetectionResult(
                isReelsScreen = isReelsByScore || aggressiveReels,
                score = if (aggressiveReels) maxOf(score, 2) else score,
                matchedIds = matchedIds,
                selectedTabMatches = selectedTabMatches,
                excludedMatch = largeExcludedMatches.firstOrNull(),
                matchedRule = if (isReelsByScore || aggressiveReels) "aggressive_feed" else "aggressive_failed",
            )
        }

        // AUTO mode (Default): score check + scroll fallback for obfuscated view IDs
        if (isReelsByScore) {
            return DetectionResult(
                isReelsScreen = true,
                score = score,
                matchedIds = matchedIds,
                selectedTabMatches = selectedTabMatches,
                excludedMatch = null,
                matchedRule = "auto_score:$score (ids:$matchedIds, tabs:$selectedTabMatches)",
            )
        }

        // AUTO Fallback: if monitored app is in foreground, full-screen vertical scrollable exists,
        // and >= 2 scroll events occurred in last 5s without large exclusion
        val youtubeOk = !sig.requiresShortsSpecificId || matchedIds.isNotEmpty() || selectedTabMatches.any { it.contains("Shorts", ignoreCase = true) }
        val autoFallback = youtubeOk && hasFullScreenScrollable && recentScrollCountLast5s >= 2 && largeExcludedMatches.isEmpty()

        return DetectionResult(
            isReelsScreen = autoFallback,
            score = if (autoFallback) 2 else score,
            matchedIds = matchedIds,
            selectedTabMatches = selectedTabMatches,
            excludedMatch = largeExcludedMatches.firstOrNull(),
            matchedRule = if (autoFallback) "auto_scroll_fallback" else "auto_failed:$score",
        )
    }

    /**
     * Pure Kotlin helper for unit testing view IDs and content descriptions without building full trees.
     */
    fun matchesSignatureFragments(
        packageName: String,
        viewIds: List<String>,
        contentDescriptions: List<String>,
    ): DetectionResult {
        val childrenNodes = viewIds.map { NodeSnapshot(viewId = it, left = 0, top = 0, right = 1080, bottom = 2400) } +
            contentDescriptions.map { NodeSnapshot(descKeyword = it, selected = true, left = 0, top = 2200, right = 1080, bottom = 2400) }
        val snapshot = NodeSnapshot(
            left = 0, top = 0, right = 1080, bottom = 2400,
            children = childrenNodes,
        )
        return evaluate(
            packageName = packageName,
            snapshot = snapshot,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            recentVerticalScroll = true,
        )
    }
}
