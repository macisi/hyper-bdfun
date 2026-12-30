package com.aritxonly.bdfun.core.application

internal class FakePlaybackWindowPort(
    override var isAlive: Boolean = true,
) : PlaybackWindowPort {
    val orientations = mutableListOf<ScreenOrientation>()
    val bars = mutableListOf<SystemBarsSpec>()

    override fun applyOrientation(orientation: ScreenOrientation) {
        orientations += orientation
    }

    override fun applySystemBars(spec: SystemBarsSpec) {
        bars += spec
    }

    fun clearHistory() {
        orientations.clear()
        bars.clear()
    }
}

internal class FakeOrientationSensorPort(
    var systemRotationLocked: Boolean = false,
) : OrientationSensorPort {
    var lockObserverActive: Boolean = false
        private set
    var angleSensorActive: Boolean = false
        private set

    private var onLockChanged: ((Boolean) -> Unit)? = null
    private var onAngle: ((Int) -> Unit)? = null

    override fun readSystemRotationLocked(): Boolean = systemRotationLocked

    override fun startLockObserver(onChanged: (Boolean) -> Unit) {
        lockObserverActive = true
        onLockChanged = onChanged
    }

    override fun stopLockObserver() {
        lockObserverActive = false
        onLockChanged = null
    }

    override fun startAngleSensor(onAngle: (Int) -> Unit) {
        angleSensorActive = true
        this.onAngle = onAngle
    }

    override fun stopAngleSensor() {
        angleSensorActive = false
        onAngle = null
    }

    fun emitLockChanged(locked: Boolean) {
        systemRotationLocked = locked
        onLockChanged?.invoke(locked)
    }

    fun emitAngle(degrees: Int) {
        onAngle?.invoke(degrees)
    }
}
