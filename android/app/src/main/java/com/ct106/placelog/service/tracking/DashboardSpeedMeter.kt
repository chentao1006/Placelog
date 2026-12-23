package com.ct106.placelog.service.tracking

import android.content.Context
import android.hardware.*
import android.os.SystemClock
import com.ct106.placelog.AppConfig
import com.ct106.placelog.service.LocationTrackingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlin.math.*

private sealed interface Input {
    data class Fix(val point: TrackingFix?) : Input
    data class Motion(val type: Int, val values: FloatArray, val nanos: Long) : Input
    object Refresh : Input
}

private fun motion(context: Context) = callbackFlow {
    val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val acceleration = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        ?: run { close(); return@callbackFlow }
    val listener = object : SensorEventListener {
        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        override fun onSensorChanged(event: SensorEvent) {
            trySend(Input.Motion(event.sensor.type, event.values.copyOf(), event.timestamp))
        }
    }
    try {
        for (sensor in listOfNotNull(sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR), acceleration)) {
            sensors.registerListener(listener, sensor, AppConfig.DASHBOARD_MOTION_INTERVAL_US)
        }
        awaitClose()
    } finally {
        sensors.unregisterListener(listener)
    }
}

// One sequential consumer owns the filter for the visible dashboard session.
internal fun dashboardSpeeds(context: Context): Flow<Double> = flow {
    var meter = DashboardSpeedMeter()
    val ticks = flow {
        while (true) {
            emit(Input.Refresh)
            delay(AppConfig.DASHBOARD_SPEED_REFRESH_MS)
        }
    }
    merge<Input>(LocationTrackingService.dashboardFixes.map { Input.Fix(it) }, motion(context), ticks)
        .collect { event ->
            when (event) {
                is Input.Fix -> if (event.point == null) meter = DashboardSpeedMeter() else meter.fix(event.point)
                is Input.Motion -> meter.motion(event)
                Input.Refresh -> emit(meter.refresh())
            }
        }
}.flowOn(Dispatchers.Default).distinctUntilChanged()

private class DashboardSpeedMeter {
    private val limit = AppConfig.DASHBOARD_MAX_MOTION_ACCELERATION_MPS2
    private val ground = GroundSpeedMeter(maximumAcceleration = limit)
    private var previous: TrackingFix? = null
    private var magneticCourse: Double? = null
    private val rotation = FloatArray(9)
    private var aligned = false
    private val velocity = DoubleArray(3)
    private var lastNanos = 0L
    private var suppressUntil = 0L
    private val samples = ArrayDeque<Pair<Long, Double>>()
    private var displayed = 0.0

    fun fix(point: TrackingFix) {
        if (point.timeMs <= (previous?.timeMs ?: Long.MIN_VALUE) ||
            System.currentTimeMillis() - point.timeMs >= TrackingConfig.FRESH_FIX_MAX_AGE * 1000 ||
            point.accuracy > TrackingConfig.MAX_GPS_ACCURACY_FILTER) return
        ground.accept(point, previous)
        previous = point
        if (ground.lastCandidate == 0.0) velocity.fill(0.0)
        magneticCourse = point.courseDegrees?.takeIf { point.speed != 0.0 }?.let {
            val field = GeomagneticField(point.latitude.toFloat(), point.longitude.toFloat(),
                point.altitudeMeters?.toFloat() ?: 0f, point.timeMs)
            Math.toRadians(it - field.declination)
        }
        sample()
    }

    fun motion(event: Input.Motion) {
        if (event.type == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            if (!aligned) velocity.fill(0.0)
            aligned = true
            return
        }
        val a = event.values
        val dt = (event.nanos - lastNanos) / 1e9
        val hasPrevious = lastNanos != 0L
        lastNanos = event.nanos
        val now = SystemClock.elapsedRealtime()
        if (a.sumOf { it.toDouble() * it } > limit * limit) {
            velocity.fill(0.0)
            suppressUntil = now + AppConfig.DASHBOARD_SPEED_FILTER_MS
        } else if (now >= suppressUntil && hasPrevious && dt > 0) {
            val retention = exp(-dt / AppConfig.DASHBOARD_MOTION_DECAY_SECONDS)
            for (i in velocity.indices) {
                // Android rotation rows are magnetic east, north and up.
                val acceleration = if (aligned) (0..2).sumOf { rotation[i * 3 + it].toDouble() * a[it] }
                    else a[i].toDouble()
                velocity[i] = (velocity[i] + acceleration * dt) * retention
            }
        }
        sample()
    }

    private fun sample() {
        val baseline = ground.freshSpeed(System.currentTimeMillis())
        val bearing = magneticCourse
        val speed = when {
            baseline == 0.0 -> sqrt(velocity.sumOf { it * it })
            aligned && bearing != null -> max(0.0, baseline + velocity[0] * sin(bearing) + velocity[1] * cos(bearing))
            else -> baseline
        }
        if (speed.isFinite()) samples.addLast(SystemClock.elapsedRealtime() to speed * 3.6)
    }

    fun refresh(): Double {
        val now = SystemClock.elapsedRealtime()
        while (samples.isNotEmpty() && now - samples.first().first > AppConfig.DASHBOARD_SPEED_FILTER_MS) {
            samples.removeFirst()
        }
        val baseline = ground.freshSpeed(System.currentTimeMillis()) * 3.6
        displayed = when {
            samples.isEmpty() -> min(displayed, baseline)
            now < suppressUntil -> baseline
            else -> {
                val speeds = samples.map { it.second }.sorted()
                (speeds[speeds.size / 2] + speeds[speeds.lastIndex / 2]) / 2
            }
        }
        return displayed
    }
}
