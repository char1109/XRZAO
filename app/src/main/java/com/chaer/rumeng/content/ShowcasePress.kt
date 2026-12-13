package com.chaer.rumeng.content

/** Recognizes one deliberate lift-and-press while a seal stays over the same document. */
internal class ShowcasePress {
    var readySide: ShowcaseSide? = null
        private set

    private var lastSampleMillis: Long? = null
    private var pressedAtMillis: Long? = null
    private var completed = false

    fun update(side: ShowcaseSide?, heightMeters: Float, sampleMillis: Long): ShowcaseSide? {
        if (completed) return null
        if (side == null) clearPress()

        val lastSample = lastSampleMillis
        if (lastSample != null && sampleMillis <= lastSample) return null
        lastSampleMillis = sampleMillis
        if (side == null || !heightMeters.isFinite()) {
            clearPress()
            return null
        }
        if (readySide != side || (lastSample != null && sampleMillis - lastSample > MAX_SAMPLE_GAP_MS)) {
            clearPress()
        }
        if (heightMeters > LIFT_METERS) readySide = side
        if (readySide == null) return null

        if (heightMeters > CONTACT_METERS) {
            pressedAtMillis = null
            return null
        }
        val pressedAt = pressedAtMillis
        if (pressedAt == null) {
            pressedAtMillis = sampleMillis
            return null
        }
        if (sampleMillis - pressedAt < CONTACT_DURATION_MS) return null

        completed = true
        clearPress()
        return side
    }

    private fun clearPress() {
        readySide = null
        pressedAtMillis = null
    }

    private companion object {
        const val LIFT_METERS = .075f
        const val CONTACT_METERS = .028f
        const val CONTACT_DURATION_MS = 90L
        const val MAX_SAMPLE_GAP_MS = 350L
    }
}
