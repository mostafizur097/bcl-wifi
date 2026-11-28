package com.nrsuite.pro.core.model

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.ConsumerIrManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.wifi.WifiManager
import android.os.Build
import com.nrsuite.pro.core.crypto.AndroidKeystoreManager

data class HardwareCapabilities(
    val deviceManufacturer: String,
    val deviceModel: String,
    val androidVersion: String,
    val sdkInt: Int,
    val hasWifi: Boolean,
    val supports5GhzWifi: Boolean,
    val hasBluetoothLe: Boolean,
    val hasUsbHost: Boolean,
    val hasConsumerIr: Boolean,
    val hasAccelerometer: Boolean,
    val hasGyroscope: Boolean,
    val hasMagnetometer: Boolean,
    val totalSensorsCount: Int,
    val hasKeystore: Boolean
) {
    companion object {
        fun detect(context: Context): HardwareCapabilities {
            val pm = context.packageManager
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val irManager = context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

            val allSensors = sensorManager?.getSensorList(Sensor.TYPE_ALL).orEmpty()
            val supports5Ghz = try {
                wifiManager?.is5GHzBandSupported == true
            } catch (_: Exception) {
                false
            }
            val hasIr = try {
                pm.hasSystemFeature(PackageManager.FEATURE_CONSUMER_IR) && irManager?.hasIrEmitter() == true
            } catch (_: Exception) {
                false
            }

            return HardwareCapabilities(
                deviceManufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() },
                deviceModel = Build.MODEL,
                androidVersion = "Android ${Build.VERSION.RELEASE}",
                sdkInt = Build.VERSION.SDK_INT,
                hasWifi = pm.hasSystemFeature(PackageManager.FEATURE_WIFI),
                supports5GhzWifi = supports5Ghz,
                hasBluetoothLe = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE),
                hasUsbHost = pm.hasSystemFeature(PackageManager.FEATURE_USB_HOST),
                hasConsumerIr = hasIr,
                hasAccelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null,
                hasGyroscope = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
                hasMagnetometer = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null,
                totalSensorsCount = allSensors.size,
                hasKeystore = AndroidKeystoreManager.isKeystoreAvailable()
            )
        }
    }
}
