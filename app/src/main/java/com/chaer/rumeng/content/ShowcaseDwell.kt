package com.chaer.rumeng.content

internal class ShowcaseDwell(private val dwellMillis: Long) {
    init {
        require(dwellMillis > 0)
    }

    private var candidate: ShowcaseSide? = null
    private var enteredAt = 0L
    private var latestFrame: Long? = null
    private var completed = false

    fun update(side: ShowcaseSide?, atMillis: Long): ShowcaseSide? {
        if (completed) return null
        if (side == null) candidate = null

        // A render tick can reuse a hand sample. Only fresh samples advance dwell.
        if (latestFrame?.let { atMillis <= it } == true) return null
        latestFrame = atMillis
        if (side == null) return null

        if (candidate != side) {
            candidate = side
            enteredAt = atMillis
            return null
        }
        if (atMillis - enteredAt < dwellMillis) return null

        completed = true
        return side
    }
}

internal class ShowcaseHandTravel(minimumMeters: Float) {
    private val thresholdSquared = minimumMeters * minimumMeters
    private var startX = Float.NaN
    private var startZ = 0f
    private var armed = false

    fun update(x: Float, z: Float): Boolean {
        if (startX.isNaN()) {
            startX = x
            startZ = z
        }
        val dx = x - startX
        val dz = z - startZ
        if (dx * dx + dz * dz >= thresholdSquared) armed = true
        return armed
    }

    fun reset() {
        startX = Float.NaN
        armed = false
    }
}
