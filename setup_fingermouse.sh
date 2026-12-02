#!/usr/bin/env bash
set -e

echo "=== FingerMouse + S Pen Kontrol Projesi Olusturuluyor ==="

mkdir -p .github/workflows
mkdir -p app/src/main/res/xml
mkdir -p app/src/main/java/com/example/fingermouse

# 1. GitHub Actions Workflow
cat << 'EOF' > .github/workflows/build.yml
name: Build FingerMouse APK

on:
  push:
    branches: [ "main", "master" ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - name: Kodlari Cek
        uses: actions/checkout@v4

      - name: JDK 17 Kur
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'

      - name: Gradle Kur
        uses: gradle/actions/setup-gradle@v3
        with:
          gradle-version: '8.7'

      - name: MediaPipe El Modelini Indir
        run: |
          mkdir -p app/src/main/assets
          curl -fSL "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task" -o app/src/main/assets/hand_landmarker.task

      - name: Debug APK Derle
        run: gradle assembleDebug --no-daemon --stacktrace

      - name: APK Dosyasini Yukle
        uses: actions/upload-artifact@v4
        with:
          name: FingerMouse-Android-APK
          path: app/build/outputs/apk/debug/app-debug.apk
EOF

# 2. settings.gradle.kts
cat << 'EOF' > settings.gradle.kts
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "FingerMouse"
include(":app")
EOF

# 3. build.gradle.kts (Root)
cat << 'EOF' > build.gradle.kts
plugins {
    id("com.android.application") version "8.4.2" apply false
    id("org.jetbrains.kotlin.android") version "1.9.24" apply false
}
EOF

# 4. gradle.properties
cat << 'EOF' > gradle.properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
android.nonTransitiveRClass=true
EOF

# 5. app/build.gradle.kts
cat << 'EOF' > app/build.gradle.kts
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.fingermouse"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.fingermouse"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    androidResources {
        noCompress += "task"
    }
}

dependencies {
    implementation("com.google.mediapipe:tasks-vision:0.10.14")

    val cameraxVersion = "1.3.4"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")

    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
EOF

# 6. AndroidManifest.xml
cat << 'EOF' > app/src/main/AndroidManifest.xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.CAMERA" />
    <uses-feature android:name="android.hardware.camera.any" android:required="false" />

    <application
        android:allowBackup="true"
        android:label="FingerMouse"
        android:supportsRtl="true"
        android:theme="@style/Theme.AppCompat.Light.DarkActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <service
            android:name=".FingerMouseService"
            android:exported="true"
            android:label="FingerMouse El ve Kalem Kontrolu"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service_config" />
        </service>

    </application>
</manifest>
EOF

# 7. accessibility_service_config.xml
cat << 'EOF' > app/src/main/res/xml/accessibility_service_config.xml
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeAllMask"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault"
    android:canPerformGestures="true"
    android:canRetrieveWindowContent="false"
    android:notificationTimeout="100" />
EOF

# 8. Prefs.kt
cat << 'EOF' > app/src/main/java/com/example/fingermouse/Prefs.kt
package com.example.fingermouse

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    const val NAME = "fingermouse_prefs"
    const val KEY_MODE = "mode"
    const val KEY_SCROLL_DISTANCE = "scroll_distance"
    const val KEY_COOLDOWN_MS = "cooldown_ms"
    const val KEY_ENABLED = "enabled"

    const val MODE_PEN_PAD = "pen_pad"
    const val MODE_AIR_SWIPE = "air_swipe"
    const val MODE_SCROLL = "scroll"
    const val MODE_MOUSE = "mouse"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun getMode(context: Context): String =
        prefs(context).getString(KEY_MODE, MODE_PEN_PAD) ?: MODE_PEN_PAD

    fun setMode(context: Context, mode: String) {
        prefs(context).edit().putString(KEY_MODE, mode).apply()
    }

    fun getScrollDistance(context: Context): Int =
        prefs(context).getInt(KEY_SCROLL_DISTANCE, 600)

    fun setScrollDistance(context: Context, px: Int) {
        prefs(context).edit().putInt(KEY_SCROLL_DISTANCE, px).apply()
    }

    fun getCooldownMs(context: Context): Int =
        prefs(context).getInt(KEY_COOLDOWN_MS, 800)

    fun setCooldownMs(context: Context, ms: Int) {
        prefs(context).edit().putInt(KEY_COOLDOWN_MS, ms).apply()
    }

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}
EOF

# 9. GestureMath.kt
cat << 'EOF' > app/src/main/java/com/example/fingermouse/GestureMath.kt
package com.example.fingermouse

import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

object GestureMath {
    const val WRIST = 0
    const val THUMB_TIP = 4
    const val INDEX_MCP = 5
    const val INDEX_PIP = 6
    const val INDEX_TIP = 8
    const val MIDDLE_MCP = 9
    const val MIDDLE_PIP = 10
    const val MIDDLE_TIP = 12
    const val RING_PIP = 14
    const val RING_TIP = 16
    const val PINKY_MCP = 17
    const val PINKY_PIP = 18
    const val PINKY_TIP = 20

    fun distance(a: NormalizedLandmark, b: NormalizedLandmark): Float {
        return hypot(a.x() - b.x(), a.y() - b.y())
    }

    fun palmWidth(landmarks: List<NormalizedLandmark>): Float {
        return max(0.04f, distance(landmarks[INDEX_MCP], landmarks[PINKY_MCP]))
    }

    fun normalizedPinch(landmarks: List<NormalizedLandmark>, fingerTip: Int): Float {
        return distance(landmarks[THUMB_TIP], landmarks[fingerTip]) / palmWidth(landmarks)
    }

    fun extended(landmarks: List<NormalizedLandmark>, tip: Int, pip: Int): Boolean {
        return distance(landmarks[WRIST], landmarks[tip]) >
            distance(landmarks[WRIST], landmarks[pip]) * 1.10f
    }

    fun motionMode(landmarks: List<NormalizedLandmark>): String {
        val indexUp = extended(landmarks, INDEX_TIP, INDEX_PIP)
        val middleUp = extended(landmarks, MIDDLE_TIP, MIDDLE_PIP)
        val ringUp = extended(landmarks, RING_TIP, RING_PIP)
        val pinkyUp = extended(landmarks, PINKY_TIP, PINKY_PIP)

        if (indexUp && middleUp && !ringUp && !pinkyUp) return "scroll"
        if (indexUp && !middleUp && !ringUp && !pinkyUp) return "move"
        return "idle"
    }

    fun mapToScreen(
        x: Float,
        y: Float,
        width: Int,
        height: Int,
        margin: Float = 0.12f
    ): Pair<Float, Float> {
        val usable = 1.0f - 2.0f * margin
        val fx = max(0.0f, min(1.0f, (x - margin) / usable))
        val fy = max(0.0f, min(1.0f, (y - margin) / usable))
        return Pair(8f + fx * (width - 16), 8f + fy * (height - 16))
    }
}

class Hysteresis(private val enter: Float = 0.30f, private val exit: Float = 0.45f) {
    var active: Boolean = false
        private set

    init {
        require(enter < exit) { "Enter esigi exit esiginden kucuk olmali" }
    }

    fun update(value: Float): Boolean {
        if (active && value > exit) {
            active = false
        } else if (!active && value < enter) {
            active = true
        }
        return active
    }

    fun reset() {
        active = false
    }
}
EOF

# 10. HandLandmarkerHelper.kt
cat << 'EOF' > app/src/main/java/com/example/fingermouse/HandLandmarkerHelper.kt
package com.example.fingermouse

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

class HandLandmarkerHelper(
    private val context: Context,
    private val onResults: (HandLandmarkerResult) -> Unit
) {
    private var handLandmarker: HandLandmarker? = null

    init {
        setupHandLandmarker()
    }

    private fun setupHandLandmarker() {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath("hand_landmarker.task")
            .build()

        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setNumHands(1)
            .setMinHandDetectionConfidence(0.55f)
            .setMinHandPresenceConfidence(0.50f)
            .setMinTrackingConfidence(0.50f)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setResultListener { result, _ -> onResults(result) }
            .build()

        handLandmarker = HandLandmarker.createFromOptions(context, options)
    }

    fun detectLiveStream(imageProxy: ImageProxy) {
        val frameTime = SystemClock.uptimeMillis()
        val bitmapBuffer = imageProxy.toBitmap()
        val rotationDegrees = imageProxy.imageInfo.rotationDegrees
        imageProxy.close()

        val matrix = Matrix().apply {
            postRotate(rotationDegrees.toFloat())
            postScale(-1f, 1f, bitmapBuffer.width / 2f, bitmapBuffer.height / 2f)
        }

        val rotatedBitmap = Bitmap.createBitmap(
            bitmapBuffer, 0, 0, bitmapBuffer.width, bitmapBuffer.height, matrix, true
        )

        val mpImage = BitmapImageBuilder(rotatedBitmap).build()
        handLandmarker?.detectAsync(mpImage, frameTime)
    }

    fun clear() {
        handLandmarker?.close()
        handLandmarker = null
    }
}
EOF

# 11. FingerMouseService.kt
cat << 'EOF' > app/src/main/java/com/example/fingermouse/FingerMouseService.kt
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
EOF

# 12. MainActivity.kt
cat << 'EOF' > app/src/main/java/com/example/fingermouse/MainActivity.kt
package com.example.fingermouse

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(56, 48, 56, 48)
        }
        scrollView.addView(layout)

        val title = TextView(this).apply {
            text = "FingerMouse & S Pen Kontrolu"
            textSize = 22f
            setPadding(0, 0, 0, 16)
        }

        val toggleSwitch = Switch(this).apply {
            text = "Kontrol Sistemi Aktif (Ac / Kapa)"
            textSize = 16f
            isChecked = Prefs.isEnabled(this@MainActivity)
            setPadding(0, 12, 0, 24)
            setOnCheckedChangeListener { _, isChecked ->
                Prefs.setEnabled(this@MainActivity, isChecked)
            }
        }

        val infoText = TextView(this).apply {
            text = "• Ekranda Kalem Alani (0 Pil): Sag kenardaki kutuya kalemle yukari/asagi cizgi ciz -> sabit kaydirir.\n" +
                "• Havada Kalem/El Sallama: Elinde kalem varken elini havada yukari/asagi salla -> sabit kaydirir.\n" +
                "• 1/2 Parmak Kaydirma: 1 parmak yukari, 2 parmak asagi kaydirir.\n" +
                "• Ekrandaki 'ACIK/KAPALI' butonuna basarak istedigin an durdurabilirsin."
            textSize = 13.5f
            setPadding(0, 0, 0, 24)
        }

        val modeGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            setPadding(0, 0, 0, 20)
        }
        val rbPenPad = RadioButton(this).apply {
            id = 1000
            text = "Ekranda Kalem Cizim Alani (Kamerasiz, 0 Pil)"
            textSize = 15.5f
        }
        val rbAirSwipe = RadioButton(this).apply {
            id = 1003
            text = "Havada Kalem/El Sallama (Kamera ile Yukari/Asagi)"
            textSize = 15.5f
        }
        val rbScroll = RadioButton(this).apply {
            id = 1001
            text = "1/2 Parmak Sabit Kaydirma Modu (Kamera)"
            textSize = 15.5f
        }
        val rbMouse = RadioButton(this).apply {
            id = 1002
            text = "Tam FingerMouse Modu (Imlec + Tiklama)"
            textSize = 15.5f
        }
        modeGroup.addView(rbPenPad)
        modeGroup.addView(rbAirSwipe)
        modeGroup.addView(rbScroll)
        modeGroup.addView(rbMouse)

        when (Prefs.getMode(this)) {
            Prefs.MODE_AIR_SWIPE -> modeGroup.check(rbAirSwipe.id)
            Prefs.MODE_SCROLL -> modeGroup.check(rbScroll.id)
            Prefs.MODE_MOUSE -> modeGroup.check(rbMouse.id)
            else -> modeGroup.check(rbPenPad.id)
        }

        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            val selected = when (checkedId) {
                rbAirSwipe.id -> Prefs.MODE_AIR_SWIPE
                rbScroll.id -> Prefs.MODE_SCROLL
                rbMouse.id -> Prefs.MODE_MOUSE
                else -> Prefs.MODE_PEN_PAD
            }
            Prefs.setMode(this, selected)
        }

        val currentDist = Prefs.getScrollDistance(this)
        val distLabel = TextView(this).apply {
            text = "Kaydirma Miktari: $currentDist px"
            textSize = 15f
            setPadding(0, 12, 0, 8)
        }
        val distSeek = SeekBar(this).apply {
            max = 1200
            progress = (currentDist - 200).coerceIn(0, 1200)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val value = p + 200
                    distLabel.text = "Kaydirma Miktari: $value px"
                    Prefs.setScrollDistance(this@MainActivity, value)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val currentCd = Prefs.getCooldownMs(this)
        val cdLabel = TextView(this).apply {
            text = "Tetikleme Bekleme Suresi: $currentCd ms"
            textSize = 15f
            setPadding(0, 20, 0, 8)
        }
        val cdSeek = SeekBar(this).apply {
            max = 2200
            progress = (currentCd - 300).coerceIn(0, 2200)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val value = p + 300
                    cdLabel.text = "Tetikleme Bekleme Suresi: $value ms"
                    Prefs.setCooldownMs(this@MainActivity, value)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val btnCamera = Button(this).apply {
            text = "1. Kamera Izni Ver"
            setOnClickListener {
                ActivityCompat.requestPermissions(
                    this@MainActivity,
                    arrayOf(Manifest.permission.CAMERA),
                    100
                )
            }
        }

        val btnAccessibility = Button(this).apply {
            text = "2. Erisilebilirlik Ayarlarini Ac"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        layout.addView(title)
        layout.addView(toggleSwitch)
        layout.addView(infoText)
        layout.addView(modeGroup)
        layout.addView(distLabel)
        layout.addView(distSeek)
        layout.addView(cdLabel)
        layout.addView(cdSeek)
        layout.addView(btnCamera)
        layout.addView(btnAccessibility)
        setContentView(scrollView)

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 100)
        }
    }
}
EOF

echo "=== Tum dosyalar guncellendi! ==="
