package com.example.core.serial

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.core.model.TransportKind
import com.example.core.model.UsbDeviceDescriptorInfo
import com.hoho.android.usbserial.driver.CdcAcmSerialDriver
import com.hoho.android.usbserial.driver.Ch34xSerialDriver
import com.hoho.android.usbserial.driver.Cp21xxSerialDriver
import com.hoho.android.usbserial.driver.FtdiSerialDriver
import com.hoho.android.usbserial.driver.ProlificSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import java.io.IOException

class UsbSerialTransport(
    private val port: UsbSerialPort,
    override val deviceLabel: String,
    override val driverName: String,
    override val baudRate: Int
) : SerialTransport, SerialInputOutputManager.Listener {

    override val kind: TransportKind = TransportKind.USB

    private val _incomingLines = MutableSharedFlow<String>(extraBufferCapacity = 4096)
    override val incomingLines: Flow<String> = _incomingLines.asSharedFlow()

    private val _disconnectEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    override val disconnectEvents: Flow<String> = _disconnectEvents.asSharedFlow()

    private val lineBuffer = StringBuilder()
    private val ioManager = SerialInputOutputManager(port, this)

    init {
        ioManager.start()
    }

    override suspend fun writeLine(line: String) = withContext(Dispatchers.IO) {
        val bytes = (line.trim() + "\n").toByteArray(Charsets.US_ASCII)
        port.write(bytes, 2000)
    }

    override suspend fun close() = withContext(Dispatchers.IO) {
        runCatching { ioManager.stop() }
        runCatching { port.close() }
        Unit
    }

    override fun onNewData(data: ByteArray) {
        val text = String(data, Charsets.UTF_8)
        synchronized(lineBuffer) {
            lineBuffer.append(text)
            while (true) {
                val nlIndex = lineBuffer.indexOf('\n')
                if (nlIndex < 0) break
                val line = lineBuffer.substring(0, nlIndex).trimEnd('\r').trim()
                lineBuffer.delete(0, nlIndex + 1)
                if (line.isNotEmpty()) {
                    _incomingLines.tryEmit(line)
                }
            }
        }
    }

    override fun onRunError(e: Exception) {
        _disconnectEvents.tryEmit(e.message ?: "خطای ارتباط USB")
    }
}

class UsbHostController(
    private val context: Context,
    private val onPermissionResult: (UsbDeviceDescriptorInfo, Boolean) -> Unit,
    private val onDeviceAttached: (UsbDeviceDescriptorInfo) -> Unit,
    private val onDeviceDetached: (String) -> Unit
) {
    companion object {
        private const val ACTION_USB_PERMISSION = "com.aistudio.makertune.mwkxpr.USB_PERMISSION"
    }

    private val usbManager: UsbManager? = context.getSystemService(Context.USB_SERVICE) as? UsbManager
    private var receiverRegistered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                ACTION_USB_PERMISSION -> {
                    val device = extractUsbDevice(intent) ?: return
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val info = describeDevice(device) ?: return
                    onPermissionResult(info, granted)
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device = extractUsbDevice(intent) ?: return
                    describeDevice(device)?.let(onDeviceAttached)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val device = extractUsbDevice(intent) ?: return
                    onDeviceDetached(device.deviceName)
                }
            }
        }
    }

    fun register() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true
    }

    fun unregister() {
        if (!receiverRegistered) return
        runCatching { context.unregisterReceiver(receiver) }
        receiverRegistered = false
    }

    fun scanDevices(): List<UsbDeviceDescriptorInfo> {
        val manager = usbManager ?: return emptyList()
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(manager)
        return drivers.mapNotNull { driver -> describeDriver(driver) }
    }

    fun hasPermission(deviceId: Int): Boolean {
        val manager = usbManager ?: return false
        val device = manager.deviceList.values.firstOrNull { it.deviceId == deviceId } ?: return false
        return manager.hasPermission(device)
    }

    fun requestPermission(deviceId: Int): Boolean {
        val manager = usbManager ?: return false
        val device = manager.deviceList.values.firstOrNull { it.deviceId == deviceId } ?: return false
        if (manager.hasPermission(device)) {
            describeDevice(device)?.let { onPermissionResult(it, true) }
            return true
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(context, deviceId, intent, flags)
        manager.requestPermission(device, pendingIntent)
        return true
    }

    fun openTransport(deviceId: Int, baudRate: Int): Result<UsbSerialTransport> = runCatching {
        val manager = usbManager ?: throw IOException("سرویس USB در این دستگاه در دسترس نیست")
        val driver = UsbSerialProber.getDefaultProber()
            .findAllDrivers(manager)
            .firstOrNull { it.device.deviceId == deviceId }
            ?: throw IOException("درایور سریال USB برای این دستگاه یافت نشد")

        val device = driver.device
        if (!manager.hasPermission(device)) {
            throw SecurityException("مجوز دسترسی به USB صادر نشده است")
        }

        val connection = manager.openDevice(device)
            ?: throw IOException("امکان باز کردن ارتباط USB وجود ندارد")

        val port = driver.ports.firstOrNull()
            ?: throw IOException("پورت سریال روی این دستگاه یافت نشد")

        try {
            port.open(connection)
            port.setParameters(baudRate, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            port.dtr = true
            port.rts = true
        } catch (ex: Exception) {
            runCatching { port.close() }
            throw ex
        }

        val label = device.productName?.takeIf { it.isNotBlank() } ?: device.deviceName
        UsbSerialTransport(
            port = port,
            deviceLabel = label,
            driverName = driverLabel(driver),
            baudRate = baudRate
        )
    }

    private fun describeDevice(device: UsbDevice): UsbDeviceDescriptorInfo? {
        val manager = usbManager ?: return null
        val driver = UsbSerialProber.getDefaultProber().probeDevice(device) ?: return null
        return UsbDeviceDescriptorInfo(
            deviceId = device.deviceId,
            deviceName = device.deviceName,
            productName = device.productName?.takeIf { it.isNotBlank() } ?: "دستگاه سریال USB",
            manufacturerName = device.manufacturerName?.takeIf { it.isNotBlank() } ?: "نامشخص",
            vendorId = device.vendorId,
            productId = device.productId,
            driverType = driverLabel(driver),
            hasPermission = manager.hasPermission(device)
        )
    }

    private fun describeDriver(driver: UsbSerialDriver): UsbDeviceDescriptorInfo? {
        val manager = usbManager ?: return null
        val device = driver.device
        return UsbDeviceDescriptorInfo(
            deviceId = device.deviceId,
            deviceName = device.deviceName,
            productName = device.productName?.takeIf { it.isNotBlank() } ?: driverLabel(driver),
            manufacturerName = device.manufacturerName?.takeIf { it.isNotBlank() } ?: "نامشخص",
            vendorId = device.vendorId,
            productId = device.productId,
            driverType = driverLabel(driver),
            hasPermission = manager.hasPermission(device)
        )
    }

    private fun driverLabel(driver: UsbSerialDriver): String = when (driver) {
        is CdcAcmSerialDriver -> "CDC/ACM (STM32)"
        is Ch34xSerialDriver -> "CH340/CH341"
        is Cp21xxSerialDriver -> "CP210x"
        is FtdiSerialDriver -> "FTDI"
        is ProlificSerialDriver -> "PL2303"
        else -> driver.javaClass.simpleName
    }

    private fun extractUsbDevice(intent: Intent): UsbDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        }
    }
}
