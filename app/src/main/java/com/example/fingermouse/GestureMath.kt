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
