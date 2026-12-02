package com.example.fingermouse

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.exp

class FingerMouseService : AccessibilityService(), LifecycleOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var windowManager: WindowManager

    private var cursorView: View? = null
    private lateinit var cursorParams: WindowManager.LayoutParams

    private var toggleButton: TextView? = null
    private lateinit var toggleParams: WindowManager.LayoutParams

    private var penPadView: TextView? = null
    private lateinit var penPadParams: WindowManager.LayoutParams

    private var cameraExecutor: ExecutorService? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var handLandmarkerHelper: HandLandmarkerHelper? = null
    private var cameraRunning = false
    private var screenOff = false

    private val leftPinch = Hysteresis(0.30f, 0.45f)
    private val rightPinch = Hysteresis(0.31f, 0.46f)
    private var leftLatched = false
    private var rightLatched = false
    private var lastRightTime = 0L
    private var lastScrollTriggerTime = 0L

    private var prevX: Float? = null
    private var prevY: Float? = null
    private var scrollPrevY: Float? = null
    private var lastUpdateNs = 0L

    // Havada el/kalem sallama gecmisi (timestampMs, y)
    private val airHistory = ArrayDeque<Pair<Long, Float>>()

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        mainHandler.post { syncState() }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenOff = true
                    stopCamera()
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOff = false
                    syncState()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        cameraExecutor = Executors.newSingleThreadExecutor()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        setupCursorOverlay()
        setupToggleButton()
        setupPenPadOverlay()

        Prefs.prefs(this).registerOnSharedPreferenceChangeListener(prefListener)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenReceiver, filter)

        syncState()
    }

    private fun setupCursorOverlay() {
        val circle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#5EE1C5"))
            setStroke(4, Color.WHITE)
        }

        cursorView = View(this).apply {
            background = circle
            visibility = View.GONE
        }
        cursorParams = WindowManager.LayoutParams(
            44, 44,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 400
            y = 400
        }
        windowManager.addView(cursorView, cursorParams)
    }

    private fun setupToggleButton() {
        val btn = TextView(this).apply {
            text = "ACIK"
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(24, 14, 24, 14)
        }

        toggleParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 24
            y = 140
        }

        var downRawX = 0f
        var downRawY = 0f
        var initX = 0
        var initY = 0
        var dragged = false

        btn.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    initX = toggleParams.x
                    initY = toggleParams.y
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (downRawX - event.rawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > 12 || abs(dy) > 12) dragged = true
                    if (dragged) {
                        toggleParams.x = (initX + dx).coerceAtLeast(0)
                        toggleParams.y = (initY + dy).coerceAtLeast(0)
                        try {
                            windowManager.updateViewLayout(btn, toggleParams)
                        } catch (_: Exception) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        val next = !Prefs.isEnabled(this@FingerMouseService)
                        Prefs.setEnabled(this@FingerMouseService, next)
                    }
                    true
                }
                else -> false
            }
        }

        toggleButton = btn
        windowManager.addView(btn, toggleParams)
    }

    private fun setupPenPadOverlay() {
        val padBg = GradientDrawable().apply {
            cornerRadius = 28f
            setColor(Color.argb(95, 30, 41, 59))
            setStroke(3, Color.argb(180, 94, 225, 197))
        }

        val pad = TextView(this).apply {
            text = "↑\nKALEM\n↓"
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = padBg
            visibility = View.GONE
        }

        penPadParams = WindowManager.LayoutParams(
            135, 280,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            x = 18
            y = 0
        }

        var startY = 0f
        var startX = 0f

        pad.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.x
                    startY = event.y
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val dy = event.y - startY
                    val dx = event.x - startX
                    // Kalemle (veya parmakla) yukari/asagi cizim algila
                    if (abs(dy) >= 45f && abs(dy) > abs(dx) * 0.7f) {
                        val dist = Prefs.getScrollDistance(this@FingerMouseService).toFloat()
                        if (dy < 0) {
                            // Yukari ok / yukari cizgi -> ekrani yukari kaydir
                            pad.text = "↑\nKAYDI\n"
                            performFixedScroll(scrollUp = true, distancePx = dist)
                        } else {
                            // Asagi ok / asagi cizgi -> ekrani asagi kaydir
                            pad.text = "\nKAYDI\n↓"
                            performFixedScroll(scrollUp = false, distancePx = dist)
                        }
                        mainHandler.postDelayed({ pad.text = "↑\nKALEM\n↓" }, 450)
                    }
                    true
                }
                else -> true
            }
        }

        penPadView = pad
        windowManager.addView(pad, penPadParams)
    }

    private fun updateToggleAppearance(enabled: Boolean) {
        val bg = GradientDrawable().apply {
            cornerRadius = 40f
            setColor(if (enabled) Color.parseColor("#16A34A") else Color.parseColor("#64748B"))
            setStroke(3, Color.WHITE)
        }
        toggleButton?.apply {
            text = if (enabled) "● ACIK" else "○ KAPALI"
            background = bg
        }
    }

    private fun syncState() {
        val enabled = Prefs.isEnabled(this)
        val mode = Prefs.getMode(this)
        updateToggleAppearance(enabled)

        if (!enabled || screenOff) {
            cursorView?.visibility = View.GONE
            penPadView?.visibility = View.GONE
            stopCamera()
            return
        }

        if (mode == Prefs.MODE_PEN_PAD) {
            cursorView?.visibility = View.GONE
            penPadView?.visibility = View.VISIBLE
            stopCamera()
        } else {
            penPadView?.visibility = View.GONE
            cursorView?.visibility = if (mode == Prefs.MODE_MOUSE) View.VISIBLE else View.GONE
            startCamera()
        }
    }

    private fun startCamera() {
        if (cameraRunning) return
        val executor = cameraExecutor ?: return

        if (handLandmarkerHelper == null) {
            handLandmarkerHelper = HandLandmarkerHelper(this) { result ->
                processResult(result)
            }
        }

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                cameraProvider = provider
                val analyzer = ImageAnalysis.Builder()
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also {
                        it.setAnalyzer(executor) { imageProxy ->
                            handLandmarkerHelper?.detectLiveStream(imageProxy)
                        }
                    }

                provider.unbindAll()
                provider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    analyzer
                )
                cameraRunning = true
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun stopCamera() {
        if (!cameraRunning && cameraProvider == null) return
        mainHandler.post {
            try {
                cameraProvider?.unbindAll()
            } catch (_: Exception) {}
            cameraRunning = false
            airHistory.clear()
        }
    }

    private fun processResult(result: HandLandmarkerResult) {
        if (!Prefs.isEnabled(this)) return
        val currentMode = Prefs.getMode(this)
        if (currentMode == Prefs.MODE_PEN_PAD) return

        val landmarksList = result.landmarks()
        if (landmarksList.isEmpty()) {
            leftPinch.reset()
            rightPinch.reset()
            leftLatched = false
            rightLatched = false
            prevX = null
            prevY = null
            scrollPrevY = null
            airHistory.clear()
            return
        }

        val landmarks = landmarksList[0]
        val nowMs = SystemClock.uptimeMillis()

        // MOD A: Havada El / Kalem Sallama (Air Swipe)
        if (currentMode == Prefs.MODE_AIR_SWIPE) {
            val yPos = landmarks[GestureMath.MIDDLE_MCP].y()
            airHistory.addLast(Pair(nowMs, yPos))
            while (airHistory.isNotEmpty() && nowMs - airHistory.first().first > 350L) {
                airHistory.removeFirst()
            }

            val cooldown = Prefs.getCooldownMs(this).toLong()
            if (nowMs - lastScrollTriggerTime >= cooldown && airHistory.size >= 3) {
                val oldestY = airHistory.first().second
                val deltaY = yPos - oldestY
                val dist = Prefs.getScrollDistance(this).toFloat()
                if (deltaY < -0.14f) {
                    // Havada yukari sallama -> Ekrani yukari kaydir
                    performFixedScroll(scrollUp = true, distancePx = dist)
                    lastScrollTriggerTime = nowMs
                    airHistory.clear()
                } else if (deltaY > 0.14f) {
                    // Havada asagi sallama -> Ekrani asagi kaydir
                    performFixedScroll(scrollUp = false, distancePx = dist)
                    lastScrollTriggerTime = nowMs
                    airHistory.clear()
                }
            }
            return
        }

        val gestureMode = GestureMath.motionMode(landmarks)

        // MOD B: 1/2 Parmak Sabit Kaydirma
        if (currentMode == Prefs.MODE_SCROLL) {
            val cooldown = Prefs.getCooldownMs(this).toLong()
            if (nowMs - lastScrollTriggerTime < cooldown) return

            val dist = Prefs.getScrollDistance(this).toFloat()
            if (gestureMode == "move") {
                performFixedScroll(scrollUp = true, distancePx = dist)
                lastScrollTriggerTime = nowMs
            } else if (gestureMode == "scroll") {
                performFixedScroll(scrollUp = false, distancePx = dist)
                lastScrollTriggerTime = nowMs
            }
            return
        }

        // MOD C: Tam FingerMouse Modu
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels

        val nowNs = System.nanoTime()
        val delta = if (lastUpdateNs == 0L) 1f / 30f else ((nowNs - lastUpdateNs) / 1e9f).coerceIn(0.001f, 0.2f)
        lastUpdateNs = nowNs

        val ratioLeft = GestureMath.normalizedPinch(landmarks, GestureMath.INDEX_TIP)
        val ratioRight = GestureMath.normalizedPinch(landmarks, GestureMath.MIDDLE_TIP)
        val isLeft = leftPinch.update(ratioLeft)
        val isRight = rightPinch.update(ratioRight) && !isLeft

        if (isRight && !rightLatched) {
            if (nowMs - lastRightTime >= 600L) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                lastRightTime = nowMs
            }
            rightLatched = true
        } else if (!isRight) {
            rightLatched = false
        }

        if (gestureMode == "move" || isLeft) {
            scrollPrevY = null
            val (px, py) = GestureMath.mapToScreen(
                landmarks[GestureMath.INDEX_TIP].x(),
                landmarks[GestureMath.INDEX_TIP].y(),
                screenW,
                screenH
            )

            val (sx, sy) = if (prevX == null || prevY == null) {
                Pair(px, py)
            } else {
                val alpha = (1.0f - exp(-delta / 0.045f)).coerceIn(0.20f, 0.85f)
                Pair(prevX!! + alpha * (px - prevX!!), prevY!! + alpha * (py - prevY!!))
            }
            prevX = sx
            prevY = sy

            cursorView?.post {
                cursorParams.x = sx.toInt()
                cursorParams.y = sy.toInt()
                try {
                    windowManager.updateViewLayout(cursorView, cursorParams)
                } catch (_: Exception) {}
            }

            if (isLeft && !leftLatched) {
                performClick(sx, sy)
                leftLatched = true
            } else if (!isLeft) {
                leftLatched = false
            }
            return
        }

        if (gestureMode == "scroll" && !isLeft && !isRight) {
            val currentY = (landmarks[GestureMath.INDEX_TIP].y() + landmarks[GestureMath.MIDDLE_TIP].y()) / 2f
            scrollPrevY?.let { prev ->
                val deltaY = prev - currentY
                if (abs(deltaY) in 0.03f..0.35f) {
                    val cx = prevX ?: (screenW / 2f)
                    val cy = prevY ?: (screenH / 2f)
                    performDynamicScroll(cx, cy, deltaY * screenH * 1.2f)
                    scrollPrevY = currentY
                }
            } ?: run { scrollPrevY = currentY }
        } else {
            scrollPrevY = null
        }
    }

    private fun performFixedScroll(scrollUp: Boolean, distancePx: Float) {
        val metrics = resources.displayMetrics
        val centerX = metrics.widthPixels / 2f
        val centerY = metrics.heightPixels / 2f

        val startY = if (scrollUp) centerY + (distancePx / 2f) else centerY - (distancePx / 2f)
        val endY = if (scrollUp) centerY - (distancePx / 2f) else centerY + (distancePx / 2f)

        val path = Path().apply {
            moveTo(centerX, startY.coerceIn(100f, metrics.heightPixels - 100f))
            lineTo(centerX, endY.coerceIn(100f, metrics.heightPixels - 100f))
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 220)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun performClick(x: Float, y: Float) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 50)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    private fun performDynamicScroll(x: Float, y: Float, dy: Float) {
        val targetY = (y - dy).coerceIn(100f, resources.displayMetrics.heightPixels - 100f)
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x, targetY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 180)
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        Prefs.prefs(this).unregisterOnSharedPreferenceChangeListener(prefListener)
        try { unregisterReceiver(screenReceiver) } catch (_: Exception) {}
        stopCamera()
        handLandmarkerHelper?.clear()
        cameraExecutor?.shutdown()
        listOf(cursorView, toggleButton, penPadView).forEach { v ->
            v?.let {
                try { windowManager.removeView(it) } catch (_: Exception) {}
            }
        }
    }
}
