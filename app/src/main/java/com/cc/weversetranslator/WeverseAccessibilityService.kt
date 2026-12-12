package com.cc.weversetranslator

import android.accessibilityservice.AccessibilityService
import android.content.SharedPreferences
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.ArrayDeque
import java.util.LinkedHashMap
import java.util.LinkedHashSet
import java.util.concurrent.Executors
import kotlin.math.abs

class WeverseAccessibilityService : AccessibilityService() {
    companion object {
        private const val WEVERSE_PACKAGE = "co.benx.weverse"
        private val HANGUL = Regex("[\\u1100-\\u11FF\\u3130-\\u318F\\uAC00-\\uD7A3]")
        private val KOREAN_TIME = Regex("^(오전|오후)\\s*\\d{1,2}:\\d{2}$")
        private val KOREAN_DATE = Regex("^\\d{4}년\\s*\\d{1,2}월\\s*\\d{1,2}일(\\s*[월화수목금토일]요일)?$")
        private val HEADER_NOISE = Regex("^(\\d{1,2}:\\d{2}|\\d{1,3}%|\\d+)$")
        private val IGNORED_HEADER_LABELS = setOf(
            "DM", "Weverse", "Back", "Menu", "Search", "Close",
            "뒤로", "메뉴", "검색", "닫기", "알림", "더보기"
        )
    }

    private data class ScreenMessage(
        val text: String,
        val bounds: Rect
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val cacheExecutor = Executors.newSingleThreadExecutor()
    private lateinit var overlay: OverlayController
    private lateinit var persistentCache: TranslationCache

    private val recentContext = ArrayDeque<String>()
    private val translationCache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 300
    }
    private val pendingTexts = LinkedHashSet<String>()
    private var inFlightTexts: List<String> = emptyList()
    private var latestVisible: List<ScreenMessage> = emptyList()
    private var currentArtistName = ""
    private var lastReflowSignature = ""
    private var requestSerial = 0L
    private var requestInFlight = false
    private var consecutiveFailures = 0
    private var retryBlockedUntilMs = 0L
    private var watchdogRunning = false

    private val scanRunnable = Runnable { scanAndTranslate() }
    private val retryRunnable = Runnable {
        if (!AppPrefs.translationEnabled(this)) return@Runnable
        val root = rootInActiveWindow
        val inWeverse = try {
            root?.packageName?.toString() == WEVERSE_PACKAGE
        } finally {
            root?.recycle()
        }
        if (inWeverse) startNextBatchIfIdle()
    }
    private val visibilityWatchdog = object : Runnable {
        override fun run() {
            val root = rootInActiveWindow
            val inWeverse = try {
                root?.packageName?.toString() == WEVERSE_PACKAGE
            } finally {
                root?.recycle()
            }
            if (!inWeverse) {
                mainHandler.removeCallbacks(retryRunnable)
                overlay.hideAll()
                watchdogRunning = false
                return
            }
            if (overlay.isShowing || requestInFlight) {
                mainHandler.postDelayed(this, 700)
            } else {
                watchdogRunning = false
            }
        }
    }

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            AppPrefs.KEY_TRANSLATION_ENABLED -> mainHandler.post {
                if (!AppPrefs.translationEnabled(this)) {
                    latestVisible = emptyList()
                    pendingTexts.clear()
                    resetBackoff()
                    if (::overlay.isInitialized) overlay.hideAll()
                    stopWatchdog()
                } else {
                    resetBackoff()
                    mainHandler.removeCallbacks(scanRunnable)
                    mainHandler.post(scanRunnable)
                }
            }
            AppPrefs.KEY_PROVIDER, AppPrefs.KEY_GEMINI_API_KEY -> mainHandler.post {
                resetBackoff()
                if (AppPrefs.translationEnabled(this)) {
                    mainHandler.removeCallbacks(scanRunnable)
                    mainHandler.post(scanRunnable)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        persistentCache = TranslationCache(this)
        translationCache.putAll(persistentCache.load())
        overlay = OverlayController(this)
        AppPrefs.registerListener(this, prefsListener)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.packageName?.toString() != WEVERSE_PACKAGE) return
        ensureWatchdogRunning()
        mainHandler.removeCallbacks(scanRunnable)
        // Give consecutive short DM bubbles a small settling window so they can be translated
        // together instead of forcing each bubble to become an independent sentence.
        val delay = if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) 70L else 420L
        mainHandler.postDelayed(scanRunnable, delay)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        AppPrefs.unregisterListener(this, prefsListener)
        mainHandler.removeCallbacksAndMessages(null)
        watchdogRunning = false
        executor.shutdownNow()
        cacheExecutor.shutdownNow()
        if (::overlay.isInitialized) overlay.destroy()
        super.onDestroy()
    }

    private fun ensureWatchdogRunning() {
        if (watchdogRunning) return
        watchdogRunning = true
        mainHandler.postDelayed(visibilityWatchdog, 700)
    }

    private fun stopWatchdog() {
        watchdogRunning = false
        mainHandler.removeCallbacks(visibilityWatchdog)
    }

    private fun resetBackoff() {
        consecutiveFailures = 0
        retryBlockedUntilMs = 0L
        mainHandler.removeCallbacks(retryRunnable)
    }

    private fun scanAndTranslate() {
        val root = rootInActiveWindow ?: return
        val collectedHangul = mutableListOf<ScreenMessage>()
        val headerCandidates = mutableListOf<ScreenMessage>()
        val isWeverse = try {
            if (root.packageName?.toString() != WEVERSE_PACKAGE) {
                false
            } else if (!AppPrefs.translationEnabled(this)) {
                latestVisible = emptyList()
                pendingTexts.clear()
                overlay.hideAll()
                stopWatchdog()
                return
            } else {
                collectNodes(root, headerCandidates, collectedHangul)
                true
            }
        } finally {
            root.recycle()
        }

        if (!isWeverse) {
            overlay.hideAll()
            stopWatchdog()
            return
        }

        ensureWatchdogRunning()

        val detectedArtist = extractArtistName(headerCandidates)
        if (detectedArtist.isNotBlank() && detectedArtist != currentArtistName) {
            currentArtistName = detectedArtist
            recentContext.clear()
            pendingTexts.clear()
            inFlightTexts = emptyList()
            latestVisible = emptyList()
            lastReflowSignature = ""
            requestSerial++
            requestInFlight = false
            resetBackoff()
        }

        val visible = filterMessages(collectedHangul, headerCandidates)
        if (visible.isNotEmpty()) {
            handleVisible(visible)
        } else {
            latestVisible = emptyList()
            overlay.renderTranslations(emptyList())
            if (!requestInFlight) overlay.hideStatus()
        }
    }

    private fun handleVisible(visible: List<ScreenMessage>) {
        latestVisible = visible
        renderCached(visible)

        visible.forEach { message ->
            if (cachedTranslation(message.text) == null && message.text !in inFlightTexts) {
                pendingTexts.add(message.text)
            }
        }

        // If a new untranslated message appears at the bottom, retranslate the trailing window
        // once. This lets a previous bubble be revised when the next bubble completes its sentence.
        val hasNewTailMessage = visible.takeLast(2).any { message ->
            cachedTranslation(message.text) == null && message.text !in inFlightTexts
        }
        if (hasNewTailMessage) {
            val tail = visible.takeLast(3)
            val signature = tail.joinToString("\u241F") { it.text }
            if (tail.size >= 2 && signature != lastReflowSignature) {
                tail.forEach { pendingTexts.add(it.text) }
                lastReflowSignature = signature
            }
        }

        if (pendingTexts.isEmpty()) {
            if (!requestInFlight) overlay.hideStatus()
            return
        }

        if (!AppPrefs.isProviderReady(this)) {
            val prompt = if (AppPrefs.isGeminiSelected(this)) {
                "请先回翻译器粘贴 Gemini API Key"
            } else {
                "请先回翻译器使用 ChatGPT 登录"
            }
            overlay.showStatus(prompt)
            return
        }

        startNextBatchIfIdle()
    }

    private fun startNextBatchIfIdle() {
        if (requestInFlight || pendingTexts.isEmpty()) return
        val now = System.currentTimeMillis()
        if (now < retryBlockedUntilMs) {
            mainHandler.removeCallbacks(retryRunnable)
            mainHandler.postDelayed(retryRunnable, retryBlockedUntilMs - now)
            return
        }

        val visiblePending = latestVisible
            .map { it.text }
            .distinct()
            .filter { it in pendingTexts }
        val queuedElsewhere = pendingTexts.filter { it !in visiblePending }
        val batchTexts = (visiblePending + queuedElsewhere).take(8)
        batchTexts.forEach { pendingTexts.remove(it) }
        inFlightTexts = batchTexts

        val batchSet = batchTexts.toSet()
        val firstNewIndex = latestVisible.indexOfFirst { it.text in batchSet }
        val beforeNew = if (firstNewIndex > 0) {
            latestVisible.take(firstNewIndex).map { it.text }
        } else {
            emptyList()
        }
        val contextForRequest = (recentContext.toList() + beforeNew)
            .filter { it !in batchSet }
            .takeLast(12)

        val artistForRequest = currentArtistName
        val serial = ++requestSerial
        requestInFlight = true
        overlay.showStatus("翻译中…")
        ensureWatchdogRunning()

        executor.execute {
            val result = runCatching {
                TranslationClient(this).translateLines(
                    recentContext = contextForRequest,
                    newMessages = batchTexts,
                    artistName = artistForRequest
                )
            }

            mainHandler.post {
                if (serial != requestSerial || artistForRequest != currentArtistName) return@post
                requestInFlight = false
                inFlightTexts = emptyList()

                result.onSuccess { translations ->
                    resetBackoff()
                    val toPersist = LinkedHashMap<String, String>()
                    batchTexts.zip(translations).forEach { (source, translated) ->
                        val key = cacheKey(source, artistForRequest)
                        translationCache[key] = translated
                        toPersist[key] = translated
                        rememberContext(source)
                    }
                    if (toPersist.isNotEmpty()) {
                        cacheExecutor.execute { persistentCache.putAll(toPersist) }
                    }
                    renderCached(latestVisible)

                    if (pendingTexts.isEmpty()) {
                        overlay.hideStatus()
                    } else {
                        startNextBatchIfIdle()
                    }

                    mainHandler.removeCallbacks(scanRunnable)
                    mainHandler.postDelayed(scanRunnable, 100)
                }.onFailure { error ->
                    batchTexts.forEach { pendingTexts.add(it) }
                    val backoffMs = if (error is TranslationClient.TranslationException && error.retryAfterMs > 0L) {
                        error.retryAfterMs
                    } else {
                        (5_000L * (1L shl consecutiveFailures.coerceAtMost(3))).coerceAtMost(30_000L)
                    }
                    consecutiveFailures++
                    retryBlockedUntilMs = System.currentTimeMillis() + backoffMs
                    overlay.showStatus("翻译失败：${error.message ?: error.javaClass.simpleName}")
                    mainHandler.removeCallbacks(retryRunnable)
                    mainHandler.postDelayed(retryRunnable, backoffMs)
                }
            }
        }
    }

    private fun renderCached(visible: List<ScreenMessage>) {
        val occurrences = mutableMapOf<String, Int>()
        val items = visible.mapNotNull { message ->
            val translated = cachedTranslation(message.text) ?: return@mapNotNull null
            val occurrence = (occurrences[message.text] ?: 0) + 1
            occurrences[message.text] = occurrence
            OverlayController.BubbleTranslation(
                key = "${message.text}#$occurrence",
                sourceBounds = Rect(message.bounds),
                translatedText = translated
            )
        }
        overlay.renderTranslations(items)
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo,
        headerOut: MutableList<ScreenMessage>,
        hangulOut: MutableList<ScreenMessage>
    ) {
        if (!node.isEditable) {
            val text = node.text?.toString()?.let(::normalize).orEmpty()
            if (text.isNotBlank()) {
                val textRect = Rect()
                node.getBoundsInScreen(textRect)
                if (!textRect.isEmpty) {
                    val screenHeight = resources.displayMetrics.heightPixels
                    val screenWidth = resources.displayMetrics.widthPixels
                    val headerCutoff = (screenHeight * 0.13f).toInt()
                    val statusBarCutoff = (20 * resources.displayMetrics.density).toInt()
                    if (
                        textRect.top in statusBarCutoff until headerCutoff &&
                        textRect.left < (screenWidth * 0.72f).toInt() &&
                        text.length in 1..28
                    ) {
                        headerOut += ScreenMessage(text, Rect(textRect))
                    }
                    if (HANGUL.containsMatchIn(text)) {
                        hangulOut += ScreenMessage(text, resolveBubbleBounds(node, textRect))
                    }
                }
            }
        }

        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { child ->
                try {
                    collectNodes(child, headerOut, hangulOut)
                } finally {
                    child.recycle()
                }
            }
        }
    }

    private fun resolveBubbleBounds(node: AccessibilityNodeInfo, textRect: Rect): Rect {
        val density = resources.displayMetrics.density
        val screenWidth = resources.displayMetrics.widthPixels
        val screenHeight = resources.displayMetrics.heightPixels
        val maxLeftDelta = (28 * density).toInt()
        val maxRightDelta = (48 * density).toInt()
        var best = Rect(textRect)
        var parent: AccessibilityNodeInfo? = node.parent

        repeat(3) {
            val current = parent ?: return@repeat
            val rect = Rect()
            current.getBoundsInScreen(rect)
            val next = current.parent

            val looksLikeBubble = !rect.isEmpty &&
                rect.contains(textRect) &&
                rect.width() <= (screenWidth * 0.76f).toInt() &&
                rect.height() <= (screenHeight * 0.30f).toInt() &&
                abs(rect.left - textRect.left) <= maxLeftDelta &&
                rect.right - textRect.right <= maxRightDelta

            if (looksLikeBubble && rect.width() >= best.width() && rect.height() >= best.height()) {
                best = Rect(rect)
            }
            current.recycle()
            parent = next
        }
        parent?.recycle()
        return best
    }

    private fun extractArtistName(headerCandidates: List<ScreenMessage>): String {
        if (headerCandidates.isEmpty()) return ""
        return headerCandidates
            .asSequence()
            .filter { candidate ->
                val text = candidate.text
                !HEADER_NOISE.matches(text) && text !in IGNORED_HEADER_LABELS
            }
            .sortedWith(compareBy<ScreenMessage> { it.bounds.top }.thenBy { it.bounds.left })
            .map { it.text }
            .firstOrNull()
            .orEmpty()
    }

    private fun filterMessages(
        raw: List<ScreenMessage>,
        headerCandidates: List<ScreenMessage>
    ): List<ScreenMessage> {
        if (raw.isEmpty()) return emptyList()

        val density = resources.displayMetrics.density
        val screenHeight = resources.displayMetrics.heightPixels
        val screenWidth = resources.displayMetrics.widthPixels
        val headerCutoff = (screenHeight * 0.13f).toInt()
        val rightEdgeThreshold = (screenWidth * 0.86f).toInt()
        val alignmentBias = (24 * density).toInt()

        val deduped = raw
            .filter {
                it.text.isNotBlank() &&
                    HANGUL.containsMatchIn(it.text) &&
                    it.bounds.left < (screenWidth * 0.82f).toInt()
            }
            .distinctBy {
                val r = it.bounds
                "${it.text}|${r.left / 6}|${r.top / 6}|${r.right / 6}|${r.bottom / 6}"
            }
            .sortedWith(compareBy<ScreenMessage> { it.bounds.top }.thenBy { it.bounds.left })

        val headerNames = buildSet {
            headerCandidates.forEach { if (it.text.length <= 28) add(it.text) }
            deduped.forEach {
                if (it.bounds.top < headerCutoff && it.text.length <= 28) add(it.text)
            }
            if (currentArtistName.isNotBlank()) add(currentArtistName)
        }

        return deduped.filter { item ->
            val isHeader = item.bounds.top < headerCutoff
            val isSenderName = !isHeader && item.text in headerNames
            val isTimestampOrDate = KOREAN_TIME.matches(item.text) || KOREAN_DATE.matches(item.text)
            val distRight = (screenWidth - item.bounds.right).coerceAtLeast(0)
            val isRightAlignedUserBubble = item.bounds.right > rightEdgeThreshold &&
                distRight + alignmentBias < item.bounds.left
            !isHeader && !isSenderName && !isTimestampOrDate && !isRightAlignedUserBubble
        }
    }

    private fun normalize(value: String): String =
        value.replace(Regex("\\s+"), " ").trim()

    private fun cacheKey(text: String, artistName: String = currentArtistName): String =
        "${artistName.trim()}\u241F${text.trim()}"

    private fun cachedTranslation(text: String): String? = translationCache[cacheKey(text)]

    private fun rememberContext(text: String) {
        recentContext.addLast(text)
        while (recentContext.size > 20) recentContext.removeFirst()
    }
}
