package com.kanhaji.vaani.design

internal class ScrollVisibilityThreshold(private val thresholdPx: Float) {
    private var distancePx = 0f
    var visible = true
        private set

    fun onScroll(deltaY: Float) {
        val distanceTowardToggle = if (visible) -deltaY else deltaY
        distancePx = (distancePx + distanceTowardToggle).coerceAtLeast(0f)
        if (distancePx >= thresholdPx) {
            visible = !visible
            resetDistance()
        }
    }

    fun resetDistance() {
        distancePx = 0f
    }

    fun showAtTop() {
        visible = true
        resetDistance()
    }
}
