package com.nrsuite.pro.devices

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Pure-Kotlin Android USB Host serial transceiver supporting CDC-ACM (ESP32-S2/S3/C3/C5),
 * Silicon Labs CP210x, WCH CH340/CH9102, and FTDI UART bridges.
 */
class UsbSerialTransceiver(
    private val usbManager: UsbManager,
    private val device: UsbDevice,
    private val baudRate: Int = 115200
) {
    private var connection: UsbDeviceConnection? = null
    private var dataInterface: UsbInterface? = null
    private var epIn: UsbEndpoint? = null
    private var epOut: UsbEndpoint? = null
    private var readJob: Job? = null

    fun open(
        scope: CoroutineScope,
        onBytesReceived: (ByteArray) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        val conn = usbManager.openDevice(device) ?: run {
            onError("Could not open USB device connection (check USB Host permission).")
            return false
        }

        // Find bulk IN and bulk OUT endpoints across interfaces
        var chosenIf: UsbInterface? = null
        var inEp: UsbEndpoint? = null
        var outEp: UsbEndpoint? = null

        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            var tempIn: UsbEndpoint? = null
            var tempOut: UsbEndpoint? = null
            for (e in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(e)
                if (ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.direction == UsbConstants.USB_DIR_IN) tempIn = ep
                    else tempOut = ep
                }
            }
            if (tempIn != null && tempOut != null) {
                chosenIf = iface
                inEp = tempIn
                outEp = tempOut
                break
            }
        }

        if (chosenIf == null || inEp == null || outEp == null) {
            conn.close()
            onError("No bidirectional bulk serial endpoints found on USB interface.")
            return false
        }

        // Claim control interface if CDC (interface 0) and data interface
        for (i in 0 until device.interfaceCount) {
            conn.claimInterface(device.getInterface(i), true)
        }

        connection = conn
        dataInterface = chosenIf
        epIn = inEp
        epOut = outEp

        configureLineCoding(conn, baudRate)

        readJob = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(1024)
            while (isActive) {
                val n = conn.bulkTransfer(inEp, buf, buf.size, 250)
                if (n > 0) {
                    onBytesReceived(buf.copyOfRange(0, n))
                } else if (n < -1) {
                    onError("USB serial read interrupted (code $n).")
                    break
                }
            }
        }
        return true
    }

    fun write(bytes: ByteArray): Int {
        val conn = connection ?: return -1
        val out = epOut ?: return -1
        return conn.bulkTransfer(out, bytes, bytes.size, 500)
    }

    fun close() {
        readJob?.cancel()
        readJob = null
        try {
            dataInterface?.let { connection?.releaseInterface(it) }
            connection?.close()
        } catch (_: Exception) {
        }
        connection = null
        epIn = null
        epOut = null
    }

    private fun configureLineCoding(conn: UsbDeviceConnection, baud: Int) {
        when (device.vendorId) {
            0x10C4 -> { // CP210x: Enable UART + set baud
                conn.controlTransfer(0x41, 0x00, 0x0001, 0, null, 0, 200)
                val baudBytes = byteArrayOf(
                    (baud and 0xFF).toByte(),
                    ((baud shr 8) and 0xFF).toByte(),
                    ((baud shr 16) and 0xFF).toByte(),
                    ((baud shr 24) and 0xFF).toByte()
                )
                conn.controlTransfer(0x41, 0x1E, 0, 0, baudBytes, 4, 200)
            }
            0x0403 -> { // FTDI: Reset + DTR/RTS + basic baud divisor
                conn.controlTransfer(0x40, 0x00, 0x0000, 0, null, 0, 200)
                conn.controlTransfer(0x40, 0x01, 0x0303, 0, null, 0, 200)
                val divisor = (3_000_000 / baud.coerceAtLeast(300)).coerceAtLeast(1)
                conn.controlTransfer(0x40, 0x03, divisor, 0, null, 0, 200)
            }
            0x1A86 -> { // CH340 init
                conn.controlTransfer(0x40, 0xA1, 0, 0, null, 0, 200)
                conn.controlTransfer(0x40, 0x9A, 0x1312, 0xB202, null, 0, 200)
            }
            else -> { // Standard CDC-ACM SET_LINE_CODING (115200 8N1) + DTR/RTS
                val lineCoding = byteArrayOf(
                    (baud and 0xFF).toByte(),
                    ((baud shr 8) and 0xFF).toByte(),
                    ((baud shr 16) and 0xFF).toByte(),
                    ((baud shr 24) and 0xFF).toByte(),
                    0x00, 0x00, 0x08
                )
                conn.controlTransfer(0x21, 0x20, 0, 0, lineCoding, lineCoding.size, 200)
                conn.controlTransfer(0x21, 0x22, 0x03, 0, null, 0, 200)
            }
        }
    }
}
