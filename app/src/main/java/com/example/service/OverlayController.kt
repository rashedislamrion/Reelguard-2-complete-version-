package com.example.service

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.domain.LimitEngine
import com.example.domain.RuntimeProtectionState
import kotlinx.coroutines.flow.StateFlow

/**
 * Owns WindowManager overlay windows (Dynamic-Island Pill + Full-Screen Block Shield)
 * using TYPE_ACCESSIBILITY_OVERLAY primarily so zero special permissions are required.
 */
class OverlayController(
    private val context: Context,
    private val stateFlow: StateFlow<RuntimeProtectionState>,
    private val onStatusReport: ((mode: String, lastError: String?) -> Unit)? = null,
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var pillView: DynamicIslandPillView? = null
    private var pillLayoutParams: WindowManager.LayoutParams? = null

    private var blockContainer: FrameLayout? = null
    private var blockComposeView: ComposeView? = null
    private var blockLifecycleOwner: OverlayLifecycleOwner? = null
    private var blockShownAtMillis: Long = 0L

    var activeOverlayMode: String = "none"
        private set
    var lastOverlayError: String? = null
        private set

    val isBlockVisible: Boolean
        get() = blockContainer != null

    val blockDisplayAgeMillis: Long
        get() = if (blockContainer == null) 0L else (System.currentTimeMillis() - blockShownAtMillis)

    fun showOrUpdatePill(
        model: DynamicIslandPillView.PillDisplayModel,
        verticalOffsetDp: Int,
        triggerSpring: Boolean,
    ) {
        val topMarginPx = computeSafeTopOffsetPx(verticalOffsetDp)
        val existing = pillView
        if (existing == null) {
            val view = DynamicIslandPillView(context)
            view.update(model, triggerSpring = false)

            val pillFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS

            // Primary: TYPE_ACCESSIBILITY_OVERLAY (works directly from AccessibilityService)
            val primaryParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                pillFlags,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = topMarginPx
            }

            var attachedMode = "accessibility"
            var chosenParams = primaryParams
            var err: String? = null
            var added = runCatching { windowManager.addView(view, primaryParams) }.isSuccess

            if (!added) {
                err = "TYPE_ACCESSIBILITY_OVERLAY failed for pill"
                Log.w(TAG, err)
                if (Settings.canDrawOverlays(context)) {
                    val fallbackParams = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        pillFlags,
                        PixelFormat.TRANSLUCENT,
                    ).apply {
                        gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                        y = topMarginPx
                    }
                    added = runCatching { windowManager.addView(view, fallbackParams) }.isSuccess
                    if (added) {
                        attachedMode = "application"
                        chosenParams = fallbackParams
                        err = null
                    }
                }
            }

            if (added) {
                pillView = view
                pillLayoutParams = chosenParams
                activeOverlayMode = attachedMode
                lastOverlayError = err
                onStatusReport?.invoke(attachedMode, err)
            } else {
                activeOverlayMode = "failed"
                lastOverlayError = "Pill addView failed"
                Log.w(TAG, "showOrUpdatePill failed: addView returned false")
                onStatusReport?.invoke("failed", lastOverlayError)
            }
        } else {
            existing.update(model, triggerSpring)
            pillLayoutParams?.let { params ->
                if (params.y != topMarginPx) {
                    params.y = topMarginPx
                    runCatching { windowManager.updateViewLayout(existing, params) }
                }
            }
        }
    }

    fun hidePill() {
        try {
            val view = pillView ?: return
            pillView = null
            pillLayoutParams = null
            runCatching { windowManager.removeViewImmediate(view) }
        } catch (t: Throwable) {
            Log.w(TAG, "Error in hidePill", t)
        }
    }

    fun showBlockOverlay(
        onMathSolvedUnlock: () -> Unit,
        onUsePointsUnlock: () -> Unit,
        onStartChatPass: () -> Unit,
        onGoHome: () -> Unit,
    ) {
        if (blockContainer != null) return

        val owner = OverlayLifecycleOwner()
        owner.performRestore()
        owner.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        owner.handleLifecycleEvent(Lifecycle.Event.ON_START)
        owner.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val container = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    onGoHome()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }
        container.isFocusableInTouchMode = true
        container.setViewTreeLifecycleOwner(owner)
        container.setViewTreeSavedStateRegistryOwner(owner)
        container.setViewTreeViewModelStoreOwner(owner)

        val composeView = ComposeView(context).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                val runtime by stateFlow.collectAsState()
                val progress = LimitEngine.computeProgress(
                    state = runtime.budget,
                    settings = runtime.settings,
                    packageName = runtime.currentForegroundPackage,
                )
                BlockOverlayContent(
                    runtime = runtime,
                    progress = progress,
                    onMathSolvedUnlock = onMathSolvedUnlock,
                    onUsePointsUnlock = onUsePointsUnlock,
                    onStartChatPass = onStartChatPass,
                    onGoHome = onGoHome,
                )
            }
        }
        container.addView(composeView)

        val blockFlags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL

        val runtime = stateFlow.value
        val isLowRam = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            am?.isLowRamDevice ?: false
        }.getOrDefault(false)

        val isBlurAllowed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { windowManager.isCrossWindowBlurEnabled }.getOrDefault(false) &&
            !isLowRam && !runtime.settings.reduceEffects

        val finalFlags = if (isBlurAllowed) blockFlags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND else blockFlags

        val primaryParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            finalFlags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
            if (isBlurAllowed) {
                blurBehindRadius = 40
            }
        }

        var attachedMode = "accessibility"
        var err: String? = null
        var added = runCatching { windowManager.addView(container, primaryParams) }.isSuccess

        if (!added) {
            err = "TYPE_ACCESSIBILITY_OVERLAY failed for block"
            Log.w(TAG, err)
            if (Settings.canDrawOverlays(context)) {
                val fallbackParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    blockFlags,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.CENTER
                }
                added = runCatching { windowManager.addView(container, fallbackParams) }.isSuccess
                if (added) {
                    attachedMode = "application"
                    err = null
                }
            }
        }

        if (added) {
            blockLifecycleOwner = owner
            blockComposeView = composeView
            blockContainer = container
            blockShownAtMillis = System.currentTimeMillis()
            activeOverlayMode = attachedMode
            lastOverlayError = err
            container.requestFocus()
            onStatusReport?.invoke(attachedMode, err)
        } else {
            owner.destroy()
            activeOverlayMode = "failed"
            lastOverlayError = "Block overlay failed to attach; triggering Go Home fallback"
            Log.e(TAG, lastOverlayError.orEmpty())
            onStatusReport?.invoke("failed", lastOverlayError)
            onGoHome()
        }
    }

    fun hideBlockOverlay() {
        try {
            val container = blockContainer ?: return
            blockContainer = null
            val compose = blockComposeView
            blockComposeView = null
            val owner = blockLifecycleOwner
            blockLifecycleOwner = null

            runCatching { compose?.disposeComposition() }
            runCatching { windowManager.removeViewImmediate(container) }
            owner?.destroy()
        } catch (t: Throwable) {
            Log.w(TAG, "Error in hideBlockOverlay", t)
        }
    }

    fun removeAllOverlays() {
        hidePill()
        hideBlockOverlay()
    }

    private fun computeSafeTopOffsetPx(userOffsetDp: Int): Int {
        val density = context.resources.displayMetrics.density
        val userPx = (userOffsetDp.coerceIn(0, 80) * density).toInt()
        val statusBarPx = getStatusBarHeightPx()
        val cutoutPx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val cutout = metrics.windowInsets.displayCutout
            cutout?.safeInsetTop ?: 0
        } else {
            0
        }
        return maxOf(statusBarPx, cutoutPx) + userPx
    }

    private fun getStatusBarHeightPx(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = windowManager.currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())
            if (insets.top > 0) return insets.top
        }
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else (24 * context.resources.displayMetrics.density).toInt()
    }

    private class OverlayLifecycleOwner :
        SavedStateRegistryOwner,
        ViewModelStoreOwner {

        private val lifecycleRegistry = LifecycleRegistry(this)
        private val savedStateController = SavedStateRegistryController.create(this)
        override val viewModelStore: ViewModelStore = ViewModelStore()

        override val lifecycle: Lifecycle
            get() = lifecycleRegistry

        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry

        fun performRestore() {
            savedStateController.performRestore(null)
        }

        fun handleLifecycleEvent(event: Lifecycle.Event) {
            lifecycleRegistry.handleLifecycleEvent(event)
        }

        fun destroy() {
            if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
            viewModelStore.clear()
        }
    }

    companion object {
        private const val TAG = "ReelGuard"
    }
}
