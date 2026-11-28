package com.nrsuite.pro.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.lifecycle.ViewModel
import com.nrsuite.pro.core.di.AppContainer
import com.nrsuite.pro.domain.sensors.Ld2450Target
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

data class SensorInventoryItem(
    val name: String,
    val typeName: String,
    val vendor: String,
    val powerMa: Float,
    val maxRange: Float,
    val resolution: Float
)

data class Vector3Telemetry(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    val magnitude: Float get() = sqrt(x * x + y * y + z * z)
}

data class SensorsUiState(
    val isLiveStreaming: Boolean = false,
    val hasAccel: Boolean = false,
    val hasGyro: Boolean = false,
    val hasMag: Boolean = false,
    val accel: Vector3Telemetry = Vector3Telemetry(),
    val gyro: Vector3Telemetry = Vector3Telemetry(),
    val mag: Vector3Telemetry = Vector3Telemetry(),
    val inventory: List<SensorInventoryItem> = emptyList(),
    val ld2450Targets: List<Ld2450Target> = emptyList()
)

class SensorsViewModel(container: AppContainer) : ViewModel(), SensorEventListener {
    private val sensorManager = container.appContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<SensorsUiState> = _uiState.asStateFlow()

    private fun buildInitialState(): SensorsUiState {
        val all = sensorManager?.getSensorList(Sensor.TYPE_ALL).orEmpty()
        val items = all.map { s ->
            SensorInventoryItem(
                name = s.name,
                typeName = s.stringType.substringAfterLast('.'),
                vendor = s.vendor,
                powerMa = s.power,
                maxRange = s.maximumRange,
                resolution = s.resolution
            )
        }
        return SensorsUiState(
            hasAccel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
            hasGyro = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
            hasMag = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null,
            inventory = items
        )
    }

    fun toggleStreaming() {
        if (_uiState.value.isLiveStreaming) {
            stopStreaming()
        } else {
            startStreaming()
        }
    }

    private fun startStreaming() {
        val sm = sensorManager ?: return
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        _uiState.value = _uiState.value.copy(isLiveStreaming = true)
    }

    fun stopStreaming() {
        sensorManager?.unregisterListener(this)
        _uiState.value = _uiState.value.copy(isLiveStreaming = false)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = Vector3Telemetry(
            x = event.values.getOrElse(0) { 0f },
            y = event.values.getOrElse(1) { 0f },
            z = event.values.getOrElse(2) { 0f }
        )
        _uiState.value = when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> _uiState.value.copy(accel = v)
            Sensor.TYPE_GYROSCOPE -> _uiState.value.copy(gyro = v)
            Sensor.TYPE_MAGNETIC_FIELD -> _uiState.value.copy(mag = v)
            else -> _uiState.value
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    override fun onCleared() {
        super.onCleared()
        stopStreaming()
    }
}
