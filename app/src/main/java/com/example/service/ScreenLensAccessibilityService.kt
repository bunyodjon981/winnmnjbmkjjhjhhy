package com.example.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import android.util.TypedValue
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.core.widget.TextViewCompat
import com.example.EkranTahlilApp
import com.example.data.RuleActionMode
import com.example.data.RuleElementType
import com.example.data.RuleTargetType
import com.example.data.ScreenRuleEntity
import com.example.data.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs

class ScreenLensAccessibilityService : AccessibilityService() {

    private lateinit var windowManager: WindowManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var patchOverlayView: FrameLayout? = null
    private var captureOverlayView: FrameLayout? = null
    private var editorOverlayView: FrameLayout? = null

    private var allAppRules: List<ScreenRuleEntity> = emptyList()
    private var masterPatchingEnabled: Boolean = true
    private var autoDoubleClickEnabled: Boolean = true
    private var volumeShortcutEnabled: Boolean = true
    private var isInspectModeActive: Boolean = false

    private var lastClickSignature: String = ""
    private var lastClickTimeMs: Long = 0L

    private var volUpPressed = false
    private var volDownPressed = false
    private val volumeHoldRunnable = Runnable {
        if (volUpPressed && volDownPressed && volumeShortcutEnabled) {
            setInspectMode(!isInspectModeActive)
        }
    }

    private val bitmapCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    private val refreshRunnable = Runnable { refreshPatchesOnScreen() }

    private val appInstance: EkranTahlilApp
        get() = application as EkranTahlilApp

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        UserPreferencesRepository.setServiceRunning(true)

        setupPatchOverlay()

        val ruleRepo = appInstance.ruleRepository
        val prefsRepo = appInstance.preferencesRepository

        serviceScope.launch {
            ruleRepo.enabledRules.collectLatest { rules ->
                allAppRules = rules.filter { it.targetType == RuleTargetType.APP }
                scheduleRefresh(immediate = true)
            }
        }
        serviceScope.launch {
            prefsRepo.isMasterPatchingEnabled.collectLatest { enabled ->
                masterPatchingEnabled = enabled
                scheduleRefresh(immediate = true)
            }
        }
        serviceScope.launch {
            prefsRepo.isAutoDoubleClickEnabled.collectLatest { enabled ->
                autoDoubleClickEnabled = enabled
            }
        }
        serviceScope.launch {
            prefsRepo.isVolumeShortcutEnabled.collectLatest { enabled ->
                volumeShortcutEnabled = enabled
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()

        if (pkg == packageName) {
            if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                clearPatchViews()
            }
            return
        }

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                if (autoDoubleClickEnabled && !isInspectModeActive && editorOverlayView == null) {
                    handlePotentialAutoDoubleClick(event, pkg)
                }
                scheduleRefresh(immediate = false)
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                scheduleRefresh(immediate = true)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                scheduleRefresh(immediate = false)
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!volumeShortcutEnabled) return false
        when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    volUpPressed = true
                    if (volDownPressed) {
                        mainHandler.removeCallbacks(volumeHoldRunnable)
                        mainHandler.postDelayed(volumeHoldRunnable, 1500L)
                    }
                } else if (event.action == KeyEvent.ACTION_UP) {
                    volUpPressed = false
                    mainHandler.removeCallbacks(volumeHoldRunnable)
                }
            }
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    volDownPressed = true
                    if (volUpPressed) {
                        mainHandler.removeCallbacks(volumeHoldRunnable)
                        mainHandler.postDelayed(volumeHoldRunnable, 1500L)
                    }
                } else if (event.action == KeyEvent.ACTION_UP) {
                    volDownPressed = false
                    mainHandler.removeCallbacks(volumeHoldRunnable)
                }
            }
        }
        return false
    }

    override fun onInterrupt() {
        clearPatchViews()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        UserPreferencesRepository.setServiceRunning(false)
        mainHandler.removeCallbacks(refreshRunnable)
        mainHandler.removeCallbacks(volumeHoldRunnable)
        serviceScope.cancel()
        removeOverlaySafe(patchOverlayView)
        removeOverlaySafe(captureOverlayView)
        removeOverlaySafe(editorOverlayView)
        patchOverlayView = null
        captureOverlayView = null
        editorOverlayView = null
        bitmapCache.evictAll()
    }

    private fun handlePotentialAutoDoubleClick(event: AccessibilityEvent, pkg: String) {
        if (pkg.isBlank() || pkg.startsWith("com.android.systemui")) return
        val source = event.source ?: return
        try {
            val bounds = Rect()
            source.getBoundsInScreen(bounds)
            val sig = "$pkg|${source.viewIdResourceName}|${source.text}|${bounds.left},${bounds.top}"
            val now = SystemClock.uptimeMillis()
            if (sig == lastClickSignature && (now - lastClickTimeMs) in 40L..480L) {
                lastClickSignature = ""
                lastClickTimeMs = 0L
                val root = rootInActiveWindow
                try {
                    val metrics = resources.displayMetrics
                    val appName = AccessibilityStatusHelper.resolveAppDisplayName(this, pkg)
                    val target = AccessibilityNodeInspector.buildTargetFromClickedNode(
                        root = root,
                        source = source,
                        screenWidth = metrics.widthPixels,
                        screenHeight = metrics.heightPixels,
                        packageName = pkg,
                        appDisplayName = appName
                    )
                    if (target != null) {
                        sampleColorsAndOpenEditor(target)
                    }
                } finally {
                    @Suppress("DEPRECATION")
                    root?.recycle()
                }
            } else {
                lastClickSignature = sig
                lastClickTimeMs = now
            }
        } finally {
            @Suppress("DEPRECATION")
            source.recycle()
        }
    }

    private fun setupPatchOverlay() {
        val container = FrameLayout(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        runCatching {
            windowManager.addView(container, params)
            patchOverlayView = container
        }
    }

    fun toggleInspectModeFromOutside() {
        setInspectMode(!isInspectModeActive)
    }

    private fun setInspectMode(active: Boolean, showFeedbackToast: Boolean = true) {
        isInspectModeActive = active
        if (active) {
            showCaptureOverlay()
            if (showFeedbackToast) {
                Toast.makeText(
                    this,
                    "Tahlil rejimi yoqildi: matn/rasmga 2× bosing (3 barmoq 2s — yopish)",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            removeOverlaySafe(captureOverlayView)
            captureOverlayView = null
            if (showFeedbackToast) {
                Toast.makeText(this, "Tahlil rejimi yopildi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showCaptureOverlay() {
        if (captureOverlayView != null) return
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
        }

        val gestureDetector = GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onDoubleTap(e: MotionEvent): Boolean {
                    handleInspectDoubleTap(e.rawX.toInt(), e.rawY.toInt())
                    return true
                }
            }
        )

        var threeFingerTimerActive = false
        val threeFingerCloseRunnable = Runnable {
            if (threeFingerTimerActive) {
                threeFingerTimerActive = false
                overlay.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                setInspectMode(false, showFeedbackToast = true)
            }
        }

        overlay.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (event.pointerCount >= 3 && !threeFingerTimerActive) {
                        threeFingerTimerActive = true
                        mainHandler.postDelayed(threeFingerCloseRunnable, 2000L)
                    }
                }
                MotionEvent.ACTION_POINTER_UP,
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL -> {
                    val remaining = if (event.actionMasked == MotionEvent.ACTION_POINTER_UP) {
                        event.pointerCount - 1
                    } else 0
                    if (remaining < 3 && threeFingerTimerActive) {
                        threeFingerTimerActive = false
                        mainHandler.removeCallbacks(threeFingerCloseRunnable)
                    }
                }
            }
            if (event.pointerCount == 1) {
                gestureDetector.onTouchEvent(event)
            }
            true
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )

        runCatching {
            windowManager.addView(overlay, params)
            captureOverlayView = overlay
        }
    }

    private fun handleInspectDoubleTap(rawX: Int, rawY: Int) {
        val root = rootInActiveWindow
        try {
            val pkg = root?.packageName?.toString().orEmpty()
            if (pkg.isBlank() || pkg == packageName) return
            val metrics = resources.displayMetrics
            val appName = AccessibilityStatusHelper.resolveAppDisplayName(this, pkg)
            val target = AccessibilityNodeInspector.findTargetAt(
                root = root,
                x = rawX,
                y = rawY,
                screenWidth = metrics.widthPixels,
                screenHeight = metrics.heightPixels,
                packageName = pkg,
                appDisplayName = appName
            )
            // Empty space -> null -> do nothing!
            if (target != null) {
                setInspectMode(false, showFeedbackToast = false)
                mainHandler.postDelayed({
                    sampleColorsAndOpenEditor(target, retriesLeft = 1)
                }, 75L)
            }
        } finally {
            @Suppress("DEPRECATION")
            root?.recycle()
        }
    }

    private fun sampleColorsAndOpenEditor(target: DetectedNodeTarget, retriesLeft: Int = 1) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val prevVisibility = patchOverlayView?.visibility ?: View.VISIBLE
            patchOverlayView?.visibility = View.INVISIBLE
            runCatching {
                takeScreenshot(
                    Display.DEFAULT_DISPLAY,
                    mainExecutor,
                    object : TakeScreenshotCallback {
                        override fun onSuccess(screenshot: ScreenshotResult) {
                            patchOverlayView?.visibility = prevVisibility
                            val enriched = try {
                                val buffer = screenshot.hardwareBuffer
                                val wrapped = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                val bmp = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                                wrapped?.recycle()
                                buffer.close()
                                if (bmp != null) {
                                    val (bg, fg) = extractExactColors(bmp, target.bounds)
                                    val patchPath = appInstance.imageHelper
                                        .createEdgeInpaintedPatch(bmp, target.bounds)
                                        .orEmpty()
                                    bmp.recycle()
                                    target.copy(
                                        bgColorArgb = bg,
                                        textColorArgb = fg,
                                        bgPatchPath = patchPath
                                    )
                                } else target
                            } catch (_: Throwable) {
                                target
                            }
                            openEditorForTarget(enriched)
                        }

                        override fun onFailure(errorCode: Int) {
                            patchOverlayView?.visibility = prevVisibility
                            if (errorCode == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retriesLeft > 0) {
                                mainHandler.postDelayed({
                                    sampleColorsAndOpenEditor(target, retriesLeft - 1)
                                }, 450L)
                            } else {
                                openEditorForTarget(target)
                            }
                        }
                    }
                )
            }.onFailure {
                patchOverlayView?.visibility = prevVisibility
                openEditorForTarget(target)
            }
        } else {
            openEditorForTarget(target)
        }
    }

    private fun extractExactColors(bitmap: Bitmap, rect: Rect): Pair<Long, Long> {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 4 || h <= 4) return 0L to 0L

        val pad = 4
        val sampleCoords = listOf(
            (rect.left - pad) to rect.centerY(),
            (rect.right + pad) to rect.centerY(),
            rect.centerX() to (rect.top - pad),
            rect.centerX() to (rect.bottom + pad),
            (rect.left - pad) to (rect.top - pad),
            (rect.right + pad) to (rect.top - pad),
            (rect.left - pad) to (rect.bottom + pad),
            (rect.right + pad) to (rect.bottom + pad)
        )

        val bgPixels = sampleCoords.mapNotNull { (sx, sy) ->
            val cx = sx.coerceIn(0, w - 1)
            val cy = sy.coerceIn(0, h - 1)
            bitmap.getPixel(cx, cy)
        }

        if (bgPixels.isEmpty()) return 0L to 0L

        val sortedR = bgPixels.map { Color.red(it) }.sorted()
        val sortedG = bgPixels.map { Color.green(it) }.sorted()
        val sortedB = bgPixels.map { Color.blue(it) }.sorted()
        val mid = bgPixels.size / 2
        val bgColor = Color.argb(255, sortedR[mid], sortedG[mid], sortedB[mid])

        // Find highest contrast foreground pixel inside rect
        var bestFg = if (ColorUtils.calculateLuminance(bgColor) < 0.5) Color.WHITE else 0xFF0F172A.toInt()
        var bestDist = -1
        val stepX = (rect.width() / 10).coerceAtLeast(1)
        val stepY = (rect.height() / 6).coerceAtLeast(1)
        val bgR = Color.red(bgColor)
        val bgG = Color.green(bgColor)
        val bgB = Color.blue(bgColor)

        var y = rect.top.coerceIn(0, h - 1)
        val maxY = rect.bottom.coerceIn(0, h - 1)
        while (y <= maxY) {
            var x = rect.left.coerceIn(0, w - 1)
            val maxX = rect.right.coerceIn(0, w - 1)
            while (x <= maxX) {
                val p = bitmap.getPixel(x, y)
                val dist = abs(Color.red(p) - bgR) + abs(Color.green(p) - bgG) + abs(Color.blue(p) - bgB)
                if (dist > bestDist && dist > 75) {
                    bestDist = dist
                    bestFg = Color.argb(255, Color.red(p), Color.green(p), Color.blue(p))
                }
                x += stepX
            }
            y += stepY
        }

        return (bgColor.toLong() and 0xFFFFFFFFL) to (bestFg.toLong() and 0xFFFFFFFFL)
    }

    private fun openEditorForTarget(target: DetectedNodeTarget) {
        serviceScope.launch {
            val existing = appInstance.ruleRepository.findMatchingRule(
                targetType = RuleTargetType.APP,
                scopeKey = target.packageName,
                elementType = target.elementType,
                selectorOrId = target.selectorOrId,
                originalText = target.originalText
            )
            showOverlayEditorDialog(target, existing)
        }
    }

    private fun showOverlayEditorDialog(target: DetectedNodeTarget, existingRule: ScreenRuleEntity?) {
        removeOverlaySafe(editorOverlayView)

        val backdrop = FrameLayout(this).apply {
            setBackgroundColor(0x88000000.toInt())
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dpToPx(20)
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(22).toFloat()
                setColor(0xFF151B28.toInt())
                setStroke(dpToPx(1), 0xFF2E3A52.toInt())
            }
            elevation = dpToPx(12).toFloat()
        }

        val titleView = TextView(this).apply {
            text = "Tahlil qilish"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
        }
        card.addView(titleView)

        val subtitleView = TextView(this).apply {
            val typeLabel = if (target.elementType == RuleElementType.IMAGE) "Rasm" else "Matn"
            text = "${target.appDisplayName} • $typeLabel (${target.bounds.width()}×${target.bounds.height()})"
            setTextColor(0xFF00D2B8.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dpToPx(4), 0, dpToPx(12))
        }
        card.addView(subtitleView)

        val originalPreview = TextView(this).apply {
            text = "Asl holati: ${target.originalText.take(140)}"
            setTextColor(0xFF94A3B8.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10))
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(12).toFloat()
                setColor(0xFF0E131D.toInt())
            }
        }
        card.addView(originalPreview)

        val inputField = EditText(this).apply {
            hint = "Yangi matn kiriting..."
            setText(
                when {
                    existingRule != null && existingRule.actionMode == RuleActionMode.REPLACE_TEXT -> existingRule.newText
                    target.elementType == RuleElementType.TEXT -> target.originalText
                    else -> ""
                }
            )
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF64748B.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dpToPx(14), dpToPx(12), dpToPx(14), dpToPx(12))
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(12).toFloat()
                setColor(0xFF1E2636.toInt())
                setStroke(dpToPx(1), 0xFF334155.toInt())
            }
        }
        card.addView(
            inputField,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(12) }
        )

        val secondaryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }

        val hideBtn = Button(this).apply {
            text = "Oʻchirish"
            isAllCaps = false
            setTextColor(0xFFEF4444.toInt())
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(12).toFloat()
                setColor(0x22EF4444)
                setStroke(dpToPx(1), 0x66EF4444)
            }
            setOnClickListener {
                serviceScope.launch {
                    appInstance.ruleRepository.saveRule(
                        existingId = existingRule?.id,
                        targetType = RuleTargetType.APP,
                        scopeKey = target.packageName,
                        scopeDisplayName = target.appDisplayName,
                        elementType = target.elementType,
                        originalText = target.originalText,
                        selectorOrId = target.selectorOrId,
                        occurrenceIndex = target.occurrenceIndex,
                        actionMode = RuleActionMode.HIDE,
                        bgPatchPath = target.bgPatchPath,
                        refWidth = target.bounds.width(),
                        refHeight = target.bounds.height(),
                        refCenterX = target.refCenterX,
                        refCenterY = target.refCenterY,
                        fontSizePx = target.fontSizePx,
                        textAlign = target.textAlign,
                        bgColorArgb = target.bgColorArgb,
                        textColorArgb = target.textColorArgb
                    )
                    dismissEditor()
                    scheduleRefresh(immediate = true)
                }
            }
        }

        val pickPhotoBtn = Button(this).apply {
            text = "Rasm tanlash"
            isAllCaps = false
            setTextColor(0xFF8196FF.toInt())
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(12).toFloat()
                setColor(0x224F6AF5)
                setStroke(dpToPx(1), 0x664F6AF5)
            }
            setOnClickListener {
                dismissEditor()
                ImagePickerBridgeActivity.launch(
                    context = this@ScreenLensAccessibilityService,
                    existingRuleId = existingRule?.id,
                    targetType = RuleTargetType.APP,
                    scopeKey = target.packageName,
                    scopeDisplayName = target.appDisplayName,
                    elementType = target.elementType,
                    originalText = target.originalText,
                    selectorOrId = target.selectorOrId,
                    occurrenceIndex = target.occurrenceIndex,
                    refWidth = target.bounds.width(),
                    refHeight = target.bounds.height(),
                    refCenterX = target.refCenterX,
                    refCenterY = target.refCenterY
                )
            }
        }

        secondaryRow.addView(
            hideBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dpToPx(6) }
        )
        secondaryRow.addView(
            pickPhotoBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dpToPx(6) }
        )
        card.addView(
            secondaryRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(12) }
        )

        if (existingRule != null) {
            val restoreBtn = Button(this).apply {
                text = "Asl holatiga qaytarish"
                isAllCaps = false
                setTextColor(0xFFF59E0B.toInt())
                background = GradientDrawable().apply {
                    cornerRadius = dpToPx(12).toFloat()
                    setColor(0x1FF59E0B)
                }
                setOnClickListener {
                    serviceScope.launch {
                        appInstance.ruleRepository.deleteRule(existingRule)
                        dismissEditor()
                        scheduleRefresh(immediate = true)
                    }
                }
            }
            card.addView(
                restoreBtn,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dpToPx(10) }
            )
        }

        val primaryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val cancelBtn = Button(this).apply {
            text = "Bekor qilish"
            isAllCaps = false
            setTextColor(0xFFCBD5E1.toInt())
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(12).toFloat()
                setColor(0xFF222C3F.toInt())
            }
            setOnClickListener { dismissEditor() }
        }
        val okBtn = Button(this).apply {
            text = "OK"
            isAllCaps = false
            setTextColor(0xFF0B0F17.toInt())
            typeface = Typeface.DEFAULT_BOLD
            background = GradientDrawable().apply {
                cornerRadius = dpToPx(12).toFloat()
                setColor(0xFF00D2B8.toInt())
            }
            setOnClickListener {
                val updatedText = inputField.text?.toString()?.trim().orEmpty()
                val mode = if (updatedText.isEmpty()) RuleActionMode.HIDE else RuleActionMode.REPLACE_TEXT
                serviceScope.launch {
                    appInstance.ruleRepository.saveRule(
                        existingId = existingRule?.id,
                        targetType = RuleTargetType.APP,
                        scopeKey = target.packageName,
                        scopeDisplayName = target.appDisplayName,
                        elementType = target.elementType,
                        originalText = target.originalText,
                        selectorOrId = target.selectorOrId,
                        occurrenceIndex = target.occurrenceIndex,
                        actionMode = mode,
                        newText = updatedText,
                        bgPatchPath = target.bgPatchPath,
                        refWidth = target.bounds.width(),
                        refHeight = target.bounds.height(),
                        refCenterX = target.refCenterX,
                        refCenterY = target.refCenterY,
                        fontSizePx = target.fontSizePx,
                        textAlign = target.textAlign,
                        bgColorArgb = target.bgColorArgb,
                        textColorArgb = target.textColorArgb
                    )
                    dismissEditor()
                    scheduleRefresh(immediate = true)
                }
            }
        }
        primaryRow.addView(
            cancelBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dpToPx(6) }
        )
        primaryRow.addView(
            okBtn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dpToPx(6) }
        )
        card.addView(
            primaryRow,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dpToPx(14) }
        )

        val cardLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            gravity = Gravity.CENTER
            marginStart = dpToPx(20)
            marginEnd = dpToPx(20)
        }
        backdrop.addView(card, cardLp)

        backdrop.setOnClickListener { dismissEditor() }
        card.setOnClickListener { /* consume */ }

        @Suppress("DEPRECATION")
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        runCatching {
            windowManager.addView(backdrop, params)
            editorOverlayView = backdrop
        }
    }

    private fun dismissEditor() {
        removeOverlaySafe(editorOverlayView)
        editorOverlayView = null
    }

    private fun scheduleRefresh(immediate: Boolean) {
        mainHandler.removeCallbacks(refreshRunnable)
        if (immediate) {
            mainHandler.post(refreshRunnable)
        } else {
            mainHandler.postDelayed(refreshRunnable, 40L)
        }
    }

    private fun refreshPatchesOnScreen() {
        val overlay = patchOverlayView ?: return
        if (!masterPatchingEnabled || allAppRules.isEmpty()) {
            clearPatchViews()
            return
        }

        val root = rootInActiveWindow
        if (root == null) {
            clearPatchViews()
            return
        }

        try {
            val pkg = root.packageName?.toString().orEmpty()
            if (pkg.isBlank() || pkg == packageName) {
                clearPatchViews()
                return
            }

            val scopedRules = allAppRules.filter { it.scopeKey == pkg }
            if (scopedRules.isEmpty()) {
                clearPatchViews()
                return
            }

            val metrics = resources.displayMetrics
            val matches = AccessibilityNodeInspector.matchRulesToScreen(
                root = root,
                rules = scopedRules,
                screenWidth = metrics.widthPixels,
                screenHeight = metrics.heightPixels
            )
            renderPatches(overlay, matches)
        } finally {
            @Suppress("DEPRECATION")
            root.recycle()
        }
    }

    private fun clearPatchViews() {
        patchOverlayView?.let { container ->
            if (container.childCount > 0) {
                container.removeAllViews()
            }
        }
    }

    private fun renderPatches(container: FrameLayout, matches: List<MatchedPatch>) {
        container.removeAllViews()
        if (matches.isEmpty()) return

        val loc = IntArray(2)
        container.getLocationOnScreen(loc)
        val offsetX = loc[0]
        val offsetY = loc[1]

        val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val defaultBg = if (isNight) Color.BLACK else Color.WHITE
        val defaultFg = if (isNight) Color.WHITE else 0xFF0F172A.toInt()

        for (match in matches) {
            val rect = match.bounds
            val width = rect.width().coerceAtLeast(10)
            val height = rect.height().coerceAtLeast(10)
            val left = rect.left - offsetX
            val top = rect.top - offsetY

            val lp = FrameLayout.LayoutParams(width, height).apply {
                leftMargin = left
                topMargin = top
            }

            val bgColor = if (match.rule.bgColorArgb != 0L) match.rule.bgColorArgb.toInt() else defaultBg
            val bgPatchBmp = loadCachedBitmap(match.rule.bgPatchPath)
            val fgColor = if (match.rule.textColorArgb != 0L) {
                match.rule.textColorArgb.toInt()
            } else {
                if (ColorUtils.calculateLuminance(bgColor) < 0.5) Color.WHITE else 0xFF0F172A.toInt()
            }

            val patchView: View = when (match.rule.actionMode) {
                RuleActionMode.HIDE -> {
                    if (bgPatchBmp != null) {
                        ImageView(this).apply {
                            scaleType = ImageView.ScaleType.FIT_XY
                            setImageBitmap(bgPatchBmp)
                        }
                    } else {
                        View(this).apply {
                            setBackgroundColor(bgColor)
                        }
                    }
                }
                RuleActionMode.REPLACE_IMAGE -> {
                    val bmp = loadCachedBitmap(match.rule.customImagePath)
                    if (bmp != null) {
                        ImageView(this).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            setImageBitmap(bmp)
                        }
                    } else if (bgPatchBmp != null) {
                        ImageView(this).apply {
                            scaleType = ImageView.ScaleType.FIT_XY
                            setImageBitmap(bgPatchBmp)
                        }
                    } else {
                        View(this).apply { setBackgroundColor(bgColor) }
                    }
                }
                else -> {
                    TextView(this).apply {
                        if (bgPatchBmp != null) {
                            background = BitmapDrawable(resources, bgPatchBmp)
                        } else {
                            setBackgroundColor(bgColor)
                        }
                        setTextColor(fgColor)
                        text = match.rule.newText
                        includeFontPadding = false
                        gravity = when (match.textAlign) {
                            1 -> Gravity.CENTER
                            2 -> Gravity.CENTER_VERTICAL or Gravity.END
                            else -> Gravity.CENTER_VERTICAL or Gravity.START
                        }
                        val targetPx = match.fontSizePx
                        if (targetPx > 8f) {
                            val clampedPx = targetPx.coerceAtMost(height * 0.9f)
                            setTextSize(TypedValue.COMPLEX_UNIT_PX, clampedPx)
                            val minAuto = (clampedPx * 0.55f).toInt().coerceAtLeast(14)
                            val maxAuto = clampedPx.toInt().coerceAtLeast(minAuto + 1)
                            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                                this,
                                minAuto,
                                maxAuto,
                                1,
                                TypedValue.COMPLEX_UNIT_PX
                            )
                        } else {
                            TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                                this,
                                10,
                                20,
                                1,
                                TypedValue.COMPLEX_UNIT_SP
                            )
                        }
                    }
                }
            }
            container.addView(patchView, lp)
        }
    }

    private fun loadCachedBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        bitmapCache.get(path)?.let { return it }
        val bmp = runCatching { BitmapFactory.decodeFile(path) }.getOrNull() ?: return null
        bitmapCache.put(path, bmp)
        return bmp
    }

    private fun removeOverlaySafe(view: View?) {
        if (view != null && view.parent != null) {
            runCatching { windowManager.removeViewImmediate(view) }
        }
    }

    private fun dpToPx(dp: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp.toFloat(), resources.displayMetrics).toInt()

    private fun dpToPx(dp: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).toInt()

    companion object {
        @Volatile
        private var instance: ScreenLensAccessibilityService? = null

        fun toggleInspectModeIfRunning(): Boolean {
            val svc = instance ?: return false
            svc.mainHandler.post { svc.toggleInspectModeFromOutside() }
            return true
        }
    }
}
