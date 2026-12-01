package com.example.detector

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Android-dependent builder that traverses AccessibilityNodeInfo in one bounded traversal
 * (maxDepth <= 12, maxNodes <= 400) and produces a pure Kotlin NodeSnapshot.
 *
 * PRIVACY GUARANTEE:
 * 1. Never reads node.text.
 * 2. Matches contentDescription strictly against non-PII navigation keywords ("Reels", "Shorts", "রিলস", etc.).
 * 3. Never stores or logs raw text content.
 */
object NodeSnapshotBuilder {

    private val KNOWN_KEYWORDS = listOf("Reels", "Reel", "Shorts", "রিলস", "For You", "Following")

    fun build(
        root: AccessibilityNodeInfo?,
        maxDepth: Int = 12,
        maxNodes: Int = 400,
    ): NodeSnapshot? {
        if (root == null) return null
        var nodeCount = 0
        val rectBuffer = Rect()

        fun buildRecursive(node: AccessibilityNodeInfo, depth: Int): NodeSnapshot {
            nodeCount++
            val id = node.viewIdResourceName?.lowercase()
            val cls = node.className?.toString()
            val desc = node.contentDescription?.toString()
            val descKeyword = if (!desc.isNullOrBlank() && desc.length <= 48) {
                KNOWN_KEYWORDS.firstOrNull { desc.contains(it, ignoreCase = true) }
            } else null

            node.getBoundsInScreen(rectBuffer)
            val left = rectBuffer.left
            val top = rectBuffer.top
            val right = rectBuffer.right
            val bottom = rectBuffer.bottom
            val isScrollable = node.isScrollable
            val isSelected = node.isSelected || isNodeChecked(node)

            val children = mutableListOf<NodeSnapshot>()
            if (depth < maxDepth && nodeCount < maxNodes) {
                val childCount = node.childCount
                for (i in 0 until childCount) {
                    if (nodeCount >= maxNodes) break
                    val child = node.getChild(i) ?: continue
                    try {
                        children.add(buildRecursive(child, depth + 1))
                    } finally {
                        safeRecycle(child)
                    }
                }
            }

            return NodeSnapshot(
                viewId = id,
                className = cls,
                left = left,
                top = top,
                right = right,
                bottom = bottom,
                scrollable = isScrollable,
                selected = isSelected,
                descKeyword = descKeyword,
                children = children,
            )
        }

        return try {
            buildRecursive(root, 0)
        } catch (e: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun isNodeChecked(node: AccessibilityNodeInfo): Boolean {
        return node.isChecked
    }

    @Suppress("DEPRECATION")
    private fun safeRecycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                node.recycle()
            } catch (_: IllegalStateException) {
                // Ignore if already recycled
            }
        }
    }
}
