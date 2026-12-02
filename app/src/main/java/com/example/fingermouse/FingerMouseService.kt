package com.example.fingermouse

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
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

    private lateinit var windowManager: WindowManager
    private var cursorView: View? = null
    private lateinit var cursorParams: WindowManager.LayoutParams
    private var cameraExecutor: ExecutorService? = null
    private var handLandmarkerHelper: HandLandmarkerHelper? = null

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

    override fun onCreate() {
        super.onCreate()
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        cameraExecutor = Executors.newSingleThreadExecutor()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED

        setupCursorOverlay()
        handLandmarkerHelper = HandLandmarkerHelper(this) { result ->
            processResult(result)
        }
        startCamera()
    }

    private fun setupCursorOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val circle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#5EE1C5"))
            setStroke(4, Color.WHITE)
        }

        cursorView = View(this).apply {
            background = circle
            visibility = if (Prefs.getMode(this@FingerMouseService) == Prefs.MODE_MOUSE) {
                View.VISIBLE
            } else {
                View.GONE
            }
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

    private fun startCamera() {
        val executor = cameraExecutor ?: return
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val imageAnalyzer = ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(executor) { imageProxy ->
                        handLandmarkerHelper?.detectLiveStream(imageProxy)
                    }
                }

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    imageAnalyzer
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun processResult(result: HandLandmarkerResult) {
        val currentMode = Prefs.getMode(this)
        cursorView?.post {
            val desiredVis = if (currentMode == Prefs.MODE_MOUSE) View.VISIBLE else View.GONE
            if (cursorView?.visibility != desiredVis) {
                cursorView?.visibility = desiredVis
            }
        }

        val landmarksList = result.landmarks()
        if (landmarksList.isEmpty()) {
            leftPinch.reset()
            rightPinch.reset()
            leftLatched = false
            rightLatched = false
            prevX = null
            prevY = null
            scrollPrevY = null
            return
        }

        val landmarks = landmarksList[0]
        val gestureMode = GestureMath.motionMode(landmarks)

        // MOD 1: Sabit Miktar Otomatik Kaydirma Modu
        if (currentMode == Prefs.MODE_SCROLL) {
            val nowMs = SystemClock.uptimeMillis()
            val cooldown = Prefs.getCooldownMs(this).toLong()
            if (nowMs - lastScrollTriggerTime < cooldown) return

            val dist = Prefs.getScrollDistance(this).toFloat()
            if (gestureMode == "move") {
                // Tek isaret parmagi -> Ekrani yukari kaydir (sayfada asagi in)
                performFixedScroll(scrollUp = true, distancePx = dist)
                lastScrollTriggerTime = nowMs
            } else if (gestureMode == "scroll") {
                // Isaret + orta parmak -> Ekrani asagi kaydir (sayfada yukari cik)
                performFixedScroll(scrollUp = false, distancePx = dist)
                lastScrollTriggerTime = nowMs
            }
            return
        }

        // MOD 2: Tam FingerMouse Modu
        val metrics = resources.displayMetrics
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels

        val now = System.nanoTime()
        val delta = if (lastUpdateNs == 0L) 1f / 30f else ((now - lastUpdateNs) / 1e9f).coerceIn(0.001f, 0.2f)
        lastUpdateNs = now

        val ratioLeft = GestureMath.normalizedPinch(landmarks, GestureMath.INDEX_TIP)
        val ratioRight = GestureMath.normalizedPinch(landmarks, GestureMath.MIDDLE_TIP)
        val isLeft = leftPinch.update(ratioLeft)
        val isRight = rightPinch.update(ratioRight) && !isLeft

        if (isRight && !rightLatched) {
            if (SystemClock.uptimeMillis() - lastRightTime >= 600L) {
                performGlobalAction(GLOBAL_ACTION_BACK)
                lastRightTime = SystemClock.uptimeMillis()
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
        handLandmarkerHelper?.clear()
        cameraExecutor?.shutdown()
        cursorView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {}
        }
    }
}
