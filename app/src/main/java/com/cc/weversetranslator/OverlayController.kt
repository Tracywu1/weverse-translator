package com.cc.weversetranslator

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

class OverlayController(private val service: AccessibilityService) {
    data class BubbleTranslation(
        val key: String,
        val sourceBounds: Rect,
        val translatedText: String
    )

    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val bubbleViews = linkedMapOf<String, TextView>()
    private var bubbleContainer: FrameLayout? = null
    private var statusView: TextView? = null
    private var lastNightMode: Boolean? = null

    val isShowing: Boolean
        get() = (bubbleContainer?.visibility == View.VISIBLE && bubbleViews.isNotEmpty()) ||
            statusView?.visibility == View.VISIBLE

    fun renderTranslations(items: List<BubbleTranslation>) {
        val visibleItems = items.takeLast(12)
        if (visibleItems.isEmpty()) {
            clearBubbleViews()
            bubbleContainer?.visibility = View.GONE
            return
        }

        val container = ensureBubbleContainer()
        container.visibility = View.VISIBLE

        val darkMode = isNightMode()
        if (lastNightMode != null && lastNightMode != darkMode) {
            bubbleViews.values.forEach { applyBubbleTheme(it, darkMode) }
        }
        lastNightMode = darkMode

        val desiredKeys = visibleItems.map { it.key }.toSet()
        bubbleViews.keys.filter { it !in desiredKeys }.toList().forEach { key ->
            bubbleViews.remove(key)?.let { view -> container.removeView(view) }
        }

        val origin = IntArray(2)
        container.getLocationOnScreen(origin)

        visibleItems.forEach { item ->
            val view = bubbleViews[item.key] ?: createBubbleView(darkMode).also {
                bubbleViews[item.key] = it
                container.addView(it, bubbleLayoutParamsFor(item, origin[0], origin[1]))
            }
            if (view.text.toString() != item.translatedText) {
                view.text = item.translatedText
            }
            view.layoutParams = bubbleLayoutParamsFor(item, origin[0], origin[1])
        }
    }

    fun showStatus(text: String) {
        val view = statusView ?: createStatusView().also { statusView = it }
        view.text = text
        view.visibility = View.VISIBLE
    }

    fun hideStatus() {
        statusView?.visibility = View.GONE
    }

    fun hideAll() {
        clearBubbleViews()
        bubbleContainer?.visibility = View.GONE
        hideStatus()
    }

    fun destroy() {
        clearBubbleViews()
        bubbleContainer?.let { runCatching { windowManager.removeView(it) } }
        bubbleContainer = null
        statusView?.let { runCatching { windowManager.removeView(it) } }
        statusView = null
    }

    private fun ensureBubbleContainer(): FrameLayout {
        bubbleContainer?.let { return it }
        val container = FrameLayout(service).apply {
            isClickable = false
            isFocusable = false
            clipChildren = false
            clipToPadding = false
        }
        val params = WindowManager.LayoutParams().apply {
            width = WindowManager.LayoutParams.MATCH_PARENT
            height = WindowManager.LayoutParams.MATCH_PARENT
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        runCatching { windowManager.addView(container, params) }
        bubbleContainer = container
        return container
    }

    private fun isNightMode(): Boolean =
        (service.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun createBubbleView(darkMode: Boolean): TextView {
        val density = service.resources.displayMetrics.density
        val horizontalPad = (9 * density).toInt()
        val verticalPad = (5 * density).toInt()

        return TextView(service).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            includeFontPadding = false
            setLineSpacing(0f, 1.02f)
            setPadding(horizontalPad, verticalPad, horizontalPad, verticalPad)
            elevation = 1.2f * density
            isSingleLine = false
            maxLines = Int.MAX_VALUE
            ellipsize = null
            setHorizontallyScrolling(false)
            setAutoSizeTextTypeUniformWithConfiguration(9, 16, 1, TypedValue.COMPLEX_UNIT_SP)
            applyBubbleTheme(this, darkMode)
        }
    }

    private fun applyBubbleTheme(view: TextView, darkMode: Boolean) {
        val density = service.resources.displayMetrics.density
        val background = GradientDrawable().apply {
            if (darkMode) {
                setColor(Color.argb(248, 36, 62, 68))
            } else {
                setColor(Color.argb(252, 188, 239, 243))
            }
            cornerRadius = 15 * density
        }
        view.background = background
        view.setTextColor(if (darkMode) Color.rgb(236, 244, 246) else Color.rgb(28, 30, 32))
    }

    private fun bubbleLayoutParamsFor(
        item: BubbleTranslation,
        originX: Int,
        originY: Int
    ): FrameLayout.LayoutParams {
        val density = service.resources.displayMetrics.density
        val screenWidth = service.resources.displayMetrics.widthPixels
        val screenHeight = service.resources.displayMetrics.heightPixels
        val margin = (4 * density).toInt()
        val horizontalPad = (9 * density).toInt()
        val verticalPad = (5 * density).toInt()
        val minWidth = (72 * density).toInt()
        val maxWidth = (screenWidth * 0.74f).toInt()
        val minHeight = (34 * density).toInt()
        val maxHeight = (screenHeight * 0.32f).toInt()

        val width = (item.sourceBounds.width() + horizontalPad * 2)
            .coerceIn(minWidth, maxWidth)
        val height = (item.sourceBounds.height() + verticalPad * 2)
            .coerceIn(minHeight, maxHeight)

        val preferredX = item.sourceBounds.left - horizontalPad
        val preferredY = item.sourceBounds.top - verticalPad
        val x = preferredX.coerceIn(margin, (screenWidth - width - margin).coerceAtLeast(margin))
        val y = preferredY.coerceIn(margin, (screenHeight - height - margin).coerceAtLeast(margin))

        return FrameLayout.LayoutParams(width, height).apply {
            gravity = Gravity.TOP or Gravity.START
            leftMargin = x - originX
            topMargin = y - originY
        }
    }

    private fun createStatusView(): TextView {
        val density = service.resources.displayMetrics.density
        val background = GradientDrawable().apply {
            setColor(Color.argb(215, 32, 32, 36))
            cornerRadius = 14 * density
        }
        val view = TextView(service).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(
                (10 * density).toInt(),
                (6 * density).toInt(),
                (10 * density).toInt(),
                (6 * density).toInt()
            )
            this.background = background
        }
        val params = WindowManager.LayoutParams().apply {
            width = WindowManager.LayoutParams.WRAP_CONTENT
            height = WindowManager.LayoutParams.WRAP_CONTENT
            type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
            format = PixelFormat.TRANSLUCENT
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (26 * density).toInt()
        }
        runCatching { windowManager.addView(view, params) }
        return view
    }

    private fun clearBubbleViews() {
        val container = bubbleContainer
        bubbleViews.values.forEach { view -> container?.removeView(view) }
        bubbleViews.clear()
    }
}
