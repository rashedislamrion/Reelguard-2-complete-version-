package com.example.detector

import com.example.domain.DetectionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectorTest {

    private val screenW = 1080
    private val screenH = 2400

    @Test
    fun `YouTube Shorts screen with comment button is detected as Reels`() {
        val root = NodeSnapshot(
            className = "android.widget.FrameLayout",
            left = 0, top = 0, right = screenW, bottom = screenH,
            children = listOf(
                NodeSnapshot(
                    viewId = "com.google.android.youtube:id/reel_player_page_container",
                    className = "androidx.viewpager2.widget.ViewPager2",
                    left = 0, top = 0, right = screenW, bottom = screenH,
                    scrollable = true,
                ),
                // Small comment icon button (height = 120px < 50% screen height)
                NodeSnapshot(
                    viewId = "com.google.android.youtube:id/comment_button",
                    className = "android.widget.ImageView",
                    left = 900, top = 1800, right = 1020, bottom = 1920,
                ),
            ),
        )

        val result = ReelDetectors.evaluate(
            packageName = "com.google.android.youtube",
            snapshot = root,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            recentVerticalScroll = true,
        )

        assertTrue(result.isReelsScreen)
        assertTrue(result.score >= 2)
    }

    @Test
    fun `YouTube normal watch page is not detected as Reels`() {
        val root = NodeSnapshot(
            className = "android.widget.FrameLayout",
            left = 0, top = 0, right = screenW, bottom = screenH,
            children = listOf(
                NodeSnapshot(
                    viewId = "com.google.android.youtube:id/watch_while_time_bar_container",
                    className = "android.view.ViewGroup",
                    left = 0, top = 0, right = screenW, bottom = screenH,
                ),
            ),
        )

        val result = ReelDetectors.evaluate(
            packageName = "com.google.android.youtube",
            snapshot = root,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            recentVerticalScroll = false,
        )

        assertFalse(result.isReelsScreen)
        assertEquals(0, result.score)
    }

    @Test
    fun `Instagram feed with unselected Reels tab is not detected as Reels`() {
        val root = NodeSnapshot(
            className = "android.widget.FrameLayout",
            left = 0, top = 0, right = screenW, bottom = screenH,
            children = listOf(
                NodeSnapshot(
                    viewId = "com.instagram.android:id/main_feed_recyclerView",
                    className = "androidx.recyclerview.widget.RecyclerView",
                    left = 0, top = 200, right = screenW, bottom = screenH - 150,
                    scrollable = true,
                ),
                NodeSnapshot(
                    viewId = "com.instagram.android:id/reels_tab",
                    descKeyword = "Reels",
                    selected = false,
                    left = 400, top = screenH - 150, right = 600, bottom = screenH,
                ),
            ),
        )

        val result = ReelDetectors.evaluate(
            packageName = "com.instagram.android",
            snapshot = root,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            recentVerticalScroll = false,
        )

        assertFalse(result.isReelsScreen)
    }

    @Test
    fun `Instagram Reels with selected tab is detected as Reels`() {
        val root = NodeSnapshot(
            className = "android.widget.FrameLayout",
            left = 0, top = 0, right = screenW, bottom = screenH,
            children = listOf(
                NodeSnapshot(
                    viewId = "com.instagram.android:id/clips_viewer_container",
                    className = "androidx.viewpager2.widget.ViewPager2",
                    left = 0, top = 0, right = screenW, bottom = screenH,
                    scrollable = true,
                ),
                NodeSnapshot(
                    viewId = "com.instagram.android:id/reels_tab",
                    descKeyword = "Reels",
                    selected = true,
                    left = 400, top = screenH - 150, right = 600, bottom = screenH,
                ),
            ),
        )

        val result = ReelDetectors.evaluate(
            packageName = "com.instagram.android",
            snapshot = root,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            recentVerticalScroll = true,
        )

        assertTrue(result.isReelsScreen)
        assertTrue(result.score >= 2)
    }

    @Test
    fun `Instagram DM inbox full screen is not detected as Reels`() {
        val root = NodeSnapshot(
            className = "android.widget.FrameLayout",
            left = 0, top = 0, right = screenW, bottom = screenH,
            children = listOf(
                NodeSnapshot(
                    viewId = "com.instagram.android:id/direct_inbox_container",
                    className = "android.widget.FrameLayout",
                    left = 0, top = 0, right = screenW, bottom = screenH,
                ),
            ),
        )

        val result = ReelDetectors.evaluate(
            packageName = "com.instagram.android",
            snapshot = root,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            recentVerticalScroll = false,
        )

        assertFalse(result.isReelsScreen)
    }

    @Test
    fun `TikTok full-screen feed is detected as Reels`() {
        val root = NodeSnapshot(
            className = "android.widget.FrameLayout",
            left = 0, top = 0, right = screenW, bottom = screenH,
            children = listOf(
                NodeSnapshot(
                    viewId = "com.zhiliaoapp.musically:id/main_feed_view_pager",
                    className = "androidx.viewpager2.widget.ViewPager2",
                    left = 0, top = 0, right = screenW, bottom = screenH,
                    scrollable = true,
                ),
            ),
        )

        val result = ReelDetectors.evaluate(
            packageName = "com.zhiliaoapp.musically",
            snapshot = root,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            recentVerticalScroll = true,
        )

        assertTrue(result.isReelsScreen)
    }

    @Test
    fun `AUTO fallback with obfuscated IDs and vertical scrolls detects as Reels`() {
        val root = NodeSnapshot(
            className = "android.widget.FrameLayout",
            left = 0, top = 0, right = screenW, bottom = screenH,
            children = listOf(
                NodeSnapshot(
                    viewId = null, // Obfuscated ID
                    className = "androidx.viewpager2.widget.ViewPager2",
                    left = 0, top = 0, right = screenW, bottom = screenH,
                    scrollable = true,
                ),
            ),
        )

        val result = ReelDetectors.evaluate(
            packageName = "com.instagram.android",
            snapshot = root,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            recentVerticalScroll = true,
            recentScrollCountLast5s = 3,
            detectionMode = DetectionMode.AUTO,
        )

        assertTrue(result.isReelsScreen)
    }
}
