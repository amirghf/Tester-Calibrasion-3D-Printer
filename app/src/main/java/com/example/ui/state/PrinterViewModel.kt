package com.example.ui.state

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MakerTuneApplication
import com.example.core.model.CommandKeys
import com.example.core.model.ConnectionState
import com.example.core.model.EepromDiff
import com.example.core.model.EepromSettings
import com.example.core.model.FirmwareInfo
import com.example.core.model.FirmwareProfile
import com.example.core.model.GcodeLineParser
import com.example.core.model.LogDirection
import com.example.core.model.LogEntry
import com.example.core.model.LogFilter
import com.example.core.model.MachineConfig
import com.example.core.model.PrinterTemperatures
import com.example.core.model.QueueMetrics
import com.example.core.model.TransportKind
import com.example.core.model.UsbDeviceDescriptorInfo
import com.example.core.serial.SerialCommandQueue
import com.example.core.serial.SerialTransport
import com.example.core.serial.TcpSerialTransport
import com.example.core.serial.UsbHostController
import com.example.core.share.FileExporter
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class PrinterUiState(
    val machineConfig: MachineConfig = MachineConfig(),
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val selectedBaudRate: Int = 115200,
    val usbDevices: List<UsbDeviceDescriptorInfo> = emptyList(),
    val selectedUsbDeviceId: Int? = null,
    val firmwareProfiles: List<FirmwareProfile> = emptyList(),
    val firmwareInfo: FirmwareInfo? = null,
    val eepromSettings: EepromSettings? = null,
    val lastEepromDiffs: List<EepromDiff> = emptyList(),
    val eepromVerificationBanner: String? = null,
    val temperatures: PrinterTemperatures = PrinterTemperatures(),
    val queueMetrics: QueueMetrics = QueueMetrics(),
    val logs: List<LogEntry> = emptyList(),
    val logSearchQuery: String = "",
    val logFilter: LogFilter = LogFilter.ALL,
    val logAutoScroll: Boolean = true,
    val isFirmwareCommandRunning: Boolean = false,
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val posZ: Double = 10.0,
    val homedX: Boolean = false,
    val homedY: Boolean = false,
    val homedZ: Boolean = false,
    val selectedJogStepMm: Double = 10.0,
    val pendingZWarningTarget: Double? = null,
    val pendingZWarningStep: Double? = null,
    val hotendCommandedTargetC: Double? = null,
    val bedCommandedTargetC: Double? = null,
    val hotendPresetInputC: Double = 200.0,
    val bedPresetInputC: Double = 60.0,
    val allowColdExtrusion: Boolean = false,
    val extrudeStepMm: Double = 10.0,
    val isThermistorError: Boolean = false
) {
    val activeProfile: FirmwareProfile?
        get() = firmwareProfiles.firstOrNull { it.id == machineConfig.activeFirmwareProfileId }
            ?: firmwareProfiles.firstOrNull()

    val isConnected: Boolean
        get() = connectionState is ConnectionState.Connected

    val isEmergencyStopped: Boolean
        get() = connectionState is ConnectionState.EmergencyStopped
}

class PrinterViewModel(application: Application) : AndroidViewModel(application) {

    private val appContainer = (application as MakerTuneApplication).container
    private val prefsRepo = appContainer.preferencesRepository
    private val profileRepo = appContainer.firmwareProfileRepository

    private val logIdCounter = AtomicLong(1L)
    private val maxLogEntries = 1500

    private val _uiState = MutableStateFlow(
        PrinterUiState(firmwareProfiles = profileRepo.loadBuiltInProfiles())
    )
    val uiState: StateFlow<PrinterUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var activeTransport: SerialTransport? = null
    private var activeUsbDeviceName: String? = null
    private var pendingConnectDeviceId: Int? = null

    private val commandQueue = SerialCommandQueue(
        scope = viewModelScope,
        onLog = { dir, msg, priority -> appendLog(dir, msg, priority) },
        onLineReceived = { line -> processIncomingTelemetry(line) },
        onTransportLost = { reason ->
            viewModelScope.launch {
                closeTransportInternal()
                _uiState.update {
                    it.copy(connectionState = ConnectionState.Error("قطع ناگهانی ارتباط: $reason"))
                }
                emitSnackbar("ارتباط سریال قطع شد")
            }
        }
    )

    private val usbController = UsbHostController(
        context = application,
        onPermissionResult = { info, granted ->
            refreshUsbDevices()
            if (granted) {
                appendLog(LogDirection.SYSTEM, "مجوز USB صادر شد: ${info.productName} (${info.driverType})")
                if (pendingConnectDeviceId == info.deviceId || _uiState.value.machineConfig.autoConnectUsb) {
                    connectToUsbDevice(info.deviceId)
                }
            } else {
                appendLog(LogDirection.WARN, "مجوز دسترسی به USB رد شد: ${info.productName}")
                _uiState.update {
                    it.copy(connectionState = ConnectionState.Error("مجوز دسترسی به USB داده نشد"))
                }
            }
            pendingConnectDeviceId = null
        },
        onDeviceAttached = { info ->
            appendLog(LogDirection.SYSTEM, "کابل USB متصل شد: ${info.productName} (${info.hexIds})")
            refreshUsbDevices()
            _uiState.update { it.copy(selectedUsbDeviceId = info.deviceId) }
            if (_uiState.value.machineConfig.autoConnectUsb && !_uiState.value.isConnected) {
                connectToUsbDevice(info.deviceId)
            }
        },
        onDeviceDetached = { deviceName ->
            appendLog(LogDirection.WARN, "کابل USB جدا شد: $deviceName")
            if (activeUsbDeviceName == deviceName) {
                disconnect("کابل USB جدا شد")
            }
            refreshUsbDevices()
        }
    )

    val calibration = CalibrationEngine(viewModelScope) { command, timeout ->
        engineSend(command, timeout)
    }

    val tools = ToolsEngine(viewModelScope) { command, timeout ->
        engineSend(command, timeout)
    }

    val vibration = VibrationEngine(viewModelScope) { command, timeout ->
        engineSend(command, timeout)
    }

    private suspend fun engineSend(command: String, timeoutMs: Long): com.example.core.serial.CommandExecutionResult {
        val profileId = _uiState.value.machineConfig.activeFirmwareProfileId
        val alwaysAllowed = command == "M105" || command == "M119" || command == "M104 S0"
        if (profileId != "makercore" && !alwaysAllowed) {
            return com.example.core.serial.CommandExecutionResult(
                command, false, emptyList(), "این ابزار فقط با Maker Core firmware کار می‌کند"
            )
        }
        invalidateHomeIfMoving(command)
        val result = commandQueue.enqueue(command, timeoutMs = timeoutMs)
        if (command == "M302 P0" && result.succeeded) {
            _uiState.update { it.copy(allowColdExtrusion = false) }
        }
        return result
    }

    /** After an outside move the app no longer knows the position. */
    private fun invalidateHomeIfMoving(command: String) {
        val text = command.trim().uppercase()
        val moving = listOf("G0", "G1", "G28", "G92", "M18", "M84")
            .any { text == it || text.startsWith("$it ") }
        if (moving) {
            _uiState.update {
                it.copy(homedX = false, homedY = false, homedZ = false,
                    pendingZWarningTarget = null, pendingZWarningStep = null)
            }
        }
    }

    private fun motionBlocked(): Boolean {
        val cal = calibration.state.value
        val blocked = cal.busy || cal.phase == CalPhase.READY || cal.phase == CalPhase.MOVED ||
            tools.state.value.busy || vibration.state.value.phase == VibPhase.RUNNING
        if (blocked) {
            if (com.example.BuildConfig.DEBUG) android.util.Log.d("MT_DBG", "MT_DBG_33 motionBlocked")
            emitSnackbar("یک عملیات دیگر نیمه‌کاره است. اول آن را تمام یا لغو کنید.")
        }
        return blocked
    }

    init {
        usbController.register()
        viewModelScope.launch {
            val saved = prefsRepo.machineConfig.first()
            if (saved.wifiAutoConnect && saved.wifiHost.isNotBlank()) {
                _uiState.update { it.copy(machineConfig = saved) }
                connectWifi()
            }
        }
        calibration.isBlocked = {
            tools.state.value.busy || vibration.state.value.phase == VibPhase.RUNNING
        }
        viewModelScope.launch {
            prefsRepo.machineConfig.collect { saved ->
                _uiState.update { state ->
                    state.copy(
                        machineConfig = saved,
                        selectedBaudRate = if (state.isConnected) state.selectedBaudRate else saved.defaultBaudRate
                    )
                }
            }
        }
        viewModelScope.launch {
            commandQueue.metrics.collect { metrics ->
                _uiState.update { it.copy(queueMetrics = metrics) }
            }
        }
        refreshUsbDevices()
    }

    override fun onCleared() {
        usbController.unregister()
        commandQueue.detach(logMessage = false)
        kotlinx.coroutines.runBlocking { activeTransport?.close() }
        super.onCleared()
    }

    fun onUsbIntentAttached() {
        refreshUsbDevices()
        val first = _uiState.value.usbDevices.firstOrNull() ?: return
        _uiState.update { it.copy(selectedUsbDeviceId = first.deviceId) }
        if (_uiState.value.machineConfig.autoConnectUsb && !_uiState.value.isConnected) {
            connectToUsbDevice(first.deviceId)
        }
    }

    fun refreshUsbDevices() {
        val list = usbController.scanDevices()
        _uiState.update { state ->
            val currentSelection = state.selectedUsbDeviceId?.takeIf { id -> list.any { it.deviceId == id } }
                ?: list.firstOrNull()?.deviceId
            state.copy(usbDevices = list, selectedUsbDeviceId = currentSelection)
        }
    }

    fun selectUsbDevice(deviceId: Int) {
        _uiState.update { it.copy(selectedUsbDeviceId = deviceId) }
    }

    fun setBaudRate(baudRate: Int) {
        _uiState.update { it.copy(selectedBaudRate = baudRate) }
        updateMachineConfig { it.copy(defaultBaudRate = baudRate) }
    }

    fun setAutoConnectUsb(enabled: Boolean) {
        updateMachineConfig { it.copy(autoConnectUsb = enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        updateMachineConfig { it.copy(themeModeName = mode.name) }
    }

    fun setFirmwareProfile(profileId: String) {
        updateMachineConfig { it.copy(activeFirmwareProfileId = profileId) }
        val profile = _uiState.value.firmwareProfiles.firstOrNull { it.id == profileId }
        appendLog(LogDirection.SYSTEM, "پروفایل فرمور تغییر کرد: ${profile?.displayName ?: profileId}")
        emitSnackbar("پروفایل فعال: ${profile?.displayName ?: profileId}")
    }

    fun updateMachineConfig(transform: (MachineConfig) -> MachineConfig) {
        val updated = transform(_uiState.value.machineConfig)
        _uiState.update { it.copy(machineConfig = updated) }
        viewModelScope.launch {
            prefsRepo.saveMachineConfig(updated)
        }
    }

    fun saveMachineConfigExplicit(config: MachineConfig) {
        _uiState.update { it.copy(machineConfig = config, selectedBaudRate = config.defaultBaudRate) }
        viewModelScope.launch {
            prefsRepo.saveMachineConfig(config)
            appendLog(LogDirection.SYSTEM, "مشخصات دستگاه در حافظه ذخیره شد (${config.boardName} / ${config.mcuName})")
            emitSnackbar("تنظیمات دستگاه ذخیره شد")
        }
    }

    fun connectToUsbDevice(deviceId: Int? = _uiState.value.selectedUsbDeviceId) {
        if (_uiState.value.connectionState is ConnectionState.Connecting) return
        if (deviceId == null) {
            emitSnackbar("ابتدا یک دستگاه USB سریال انتخاب کنید")
            return
        }
        val info = _uiState.value.usbDevices.firstOrNull { it.deviceId == deviceId }
        if (info == null) {
            refreshUsbDevices()
            emitSnackbar("دستگاه USB یافت نشد")
            return
        }
        if (!usbController.hasPermission(deviceId)) {
            pendingConnectDeviceId = deviceId
            _uiState.update { it.copy(connectionState = ConnectionState.RequestingPermission(info.productName)) }
            appendLog(LogDirection.SYSTEM, "درخواست مجوز USB برای ${info.productName}…")
            usbController.requestPermission(deviceId)
            return
        }

        val baud = _uiState.value.selectedBaudRate
        viewModelScope.launch {
            closeTransportInternal()
            _uiState.update { it.copy(connectionState = ConnectionState.Connecting(info.productName, TransportKind.USB)) }
            val result = usbController.openTransport(deviceId, baud)
            result.onSuccess { transport ->
                activeTransport = transport
                activeUsbDeviceName = info.deviceName
                commandQueue.attach(transport)
                _uiState.update {
                    it.copy(
                        connectionState = ConnectionState.Connected(
                            deviceName = transport.deviceLabel,
                            transport = TransportKind.USB,
                            baudRate = baud,
                            chipDriverName = transport.driverName
                        ),
                        eepromVerificationBanner = null,
                        lastEepromDiffs = emptyList()
                    )
                }
                appendLog(LogDirection.SYSTEM, "اتصال USB برقرار شد: ${transport.deviceLabel} @ $baud (${transport.driverName})")
                emitSnackbar("اتصال به ${transport.deviceLabel} برقرار شد")
            }.onFailure { ex ->
                _uiState.update { it.copy(connectionState = ConnectionState.Error(ex.message ?: "خطا در اتصال USB")) }
                appendLog(LogDirection.ERROR, "خطا در باز کردن USB: ${ex.message}")
            }
        }
    }

    fun saveWifi(host: String, port: String, auto: Boolean) {
        updateMachineConfig {
            it.copy(wifiHost = host.trim(), wifiPort = port.toIntOrNull() ?: 0, wifiAutoConnect = auto)
        }
    }

    fun connectWifi() {
        if (_uiState.value.connectionState is ConnectionState.Connecting) return
        val host = _uiState.value.machineConfig.wifiHost
        val port = _uiState.value.machineConfig.wifiPort
        if (host.isBlank() || port !in 1..65535) {
            emitSnackbar("خطا: آدرس IP و پورت را درست وارد کنید")
            return
        }
        viewModelScope.launch {
            closeTransportInternal()
            _uiState.update { it.copy(connectionState = ConnectionState.Connecting(host, TransportKind.WIFI)) }
            runCatching { TcpSerialTransport.open(host, port) }.onSuccess { transport ->
                activeTransport = transport
                commandQueue.attach(transport)
                _uiState.update {
                    it.copy(connectionState = ConnectionState.Connected(
                        deviceName = transport.deviceLabel, transport = TransportKind.WIFI,
                        baudRate = 0, chipDriverName = "TCP"))
                }
                if (com.example.BuildConfig.DEBUG) android.util.Log.d("MT_DBG", "MT_DBG_36 wifi=connected")
                emitSnackbar("اتصال وای‌فای برقرار شد")
            }.onFailure { ex ->
                _uiState.update { it.copy(connectionState = ConnectionState.Error("خطا در اتصال وای‌فای: ${ex.message}")) }
                if (com.example.BuildConfig.DEBUG) android.util.Log.d("MT_DBG", "MT_DBG_36 wifi=failed")
            }
        }
    }

    fun scanWifi(portText: String) {
        val port = portText.toIntOrNull()
        if (port == null || port !in 1..65535) {
            emitSnackbar("خطا: اول شماره پورت را وارد کنید")
            return
        }
        emitSnackbar("در حال جست‌وجو…")
        viewModelScope.launch {
            val found = runCatching { TcpSerialTransport.scan(port) }.getOrNull()
            if (com.example.BuildConfig.DEBUG) android.util.Log.d("MT_DBG", "MT_DBG_37 found=$found")
            if (found == null) emitSnackbar("دستگاهی یافت نشد")
            else updateMachineConfig { it.copy(wifiHost = found, wifiPort = port) }
        }
    }

    fun disconnect(reason: String = "قطع اتصال توسط کاربر") {
        viewModelScope.launch {
            if (_uiState.value.isConnected) {
                if ((_uiState.value.hotendCommandedTargetC ?: 0.0) > 0.0) {
                    kotlinx.coroutines.withTimeoutOrNull(4000L) { commandQueue.enqueue("M104 S0") }
                }
                if ((_uiState.value.bedCommandedTargetC ?: 0.0) > 0.0) {
                    kotlinx.coroutines.withTimeoutOrNull(4000L) { commandQueue.enqueue("M140 S0") }
                }
            }
            closeTransportInternal()
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.Disconnected,
                    eepromVerificationBanner = null,
                    lastEepromDiffs = emptyList(),
                    homedX = false,
                    homedY = false,
                    homedZ = false,
                    pendingZWarningTarget = null,
                    pendingZWarningStep = null,
                    hotendCommandedTargetC = null,
                    bedCommandedTargetC = null,
                    allowColdExtrusion = false,
                    isThermistorError = false
                )
            }
            appendLog(LogDirection.SYSTEM, reason)
        }
    }

    /** Highest priority Emergency Stop (M112) — bypasses command queue completely. */
    fun triggerEmergencyStop() {
        val previousTransport = when (val s = _uiState.value.connectionState) {
            is ConnectionState.Connected -> s.transport
            is ConnectionState.EmergencyStopped -> s.transport
            else -> TransportKind.NONE
        }
        viewModelScope.launch {
            val command = _uiState.value.activeProfile?.commandFor(CommandKeys.EMERGENCY_STOP)?.template ?: "M112"
            commandQueue.sendEmergencyStop(command)
            _uiState.update {
                it.copy(
                    connectionState = ConnectionState.EmergencyStopped(
                        reason = "ارسال فوری $command خارج از صف",
                        transport = previousTransport
                    ),
                    isFirmwareCommandRunning = false,
                    homedX = false,
                    homedY = false,
                    homedZ = false,
                    pendingZWarningTarget = null,
                    pendingZWarningStep = null,
                    hotendCommandedTargetC = 0.0,
                    bedCommandedTargetC = 0.0,
                    allowColdExtrusion = false
                )
            }
            emitSnackbar("توقف اضطراری ($command) فوراً ارسال شد!")
        }
    }

    fun resetAfterEmergencyStop() {
        disconnect("وضعیت توقف اضطراری پاک شد؛ برای ادامه مجدداً متصل شوید.")
    }

    fun readFirmwareInfo() = runProfileCommand(CommandKeys.FIRMWARE_INFO) { cmd ->
        val res = commandQueue.enqueue(cmd)
        if (!res.succeeded) {
            emitSnackbar(res.errorReason ?: "خواندن اطلاعات فرمور ناموفق بود")
        }
    }

    fun readSettingsM503() = runProfileCommand(CommandKeys.REPORT_SETTINGS) { cmd ->
        val res = commandQueue.enqueue(cmd)
        if (res.succeeded) {
            val parsed = GcodeLineParser.parseM503Settings(res.responseLines)
            _uiState.update { it.copy(eepromSettings = parsed) }
            emitSnackbar("تنظیمات پرینتر خوانده شد")
        } else {
            emitSnackbar(res.errorReason ?: "خطا در خواندن تنظیمات")
        }
    }

    /** Saves EEPROM (M500), then immediately re-reads (M503) and compares for mismatches. */
    fun saveEepromAndVerify() = runProfileCommand(CommandKeys.SAVE_EEPROM) { saveCmd ->
        val reportCmd = _uiState.value.activeProfile?.commandFor(CommandKeys.REPORT_SETTINGS)?.template
        val before = _uiState.value.eepromSettings
        val saveRes = commandQueue.enqueue(saveCmd)
        if (!saveRes.succeeded) {
            emitSnackbar(saveRes.errorReason ?: "ذخیره در حافظه ناموفق بود")
            return@runProfileCommand
        }

        if (reportCmd.isNullOrBlank()) {
            emitSnackbar("ذخیره انجام شد، اما دستور بازخوانی در پروفایل فعال تعریف نشده است")
            return@runProfileCommand
        }

        val reread = commandQueue.enqueue(reportCmd)
        if (!reread.succeeded) {
            emitSnackbar("ذخیره انجام شد اما بازخوانی ناموفق بود")
            return@runProfileCommand
        }

        val after = GcodeLineParser.parseM503Settings(reread.responseLines)
        val diffs = if (before != null) GcodeLineParser.compareSettings(before, after) else emptyList()
        _uiState.update {
            it.copy(
                eepromSettings = after,
                lastEepromDiffs = diffs,
                eepromVerificationBanner = if (diffs.isEmpty()) {
                    "ذخیره و بازخوانی با موفقیت انجام شد؛ همه مقادیر منطبق هستند."
                } else {
                    "${diffs.size} مغایرت پس از ذخیره شناسایی شد!"
                }
            )
        }
        if (diffs.isNotEmpty()) {
            appendLog(LogDirection.WARN, "مغایرت EEPROM پس از ذخیره: ${diffs.joinToString { "${it.code} (${it.expected} != ${it.actual})" }}")
        }
        emitSnackbar(if (diffs.isEmpty()) "ذخیره و تأیید EEPROM انجام شد" else "هشدار: ${diffs.size} مغایرت شناسایی شد")
    }

    fun loadEeprom() = runProfileCommand(CommandKeys.LOAD_EEPROM) { loadCmd ->
        val res = commandQueue.enqueue(loadCmd)
        if (res.succeeded) {
            val reportCmd = _uiState.value.activeProfile?.commandFor(CommandKeys.REPORT_SETTINGS)?.template
            if (!reportCmd.isNullOrBlank()) {
                val reread = commandQueue.enqueue(reportCmd)
                if (reread.succeeded) {
                    _uiState.update {
                        it.copy(
                            eepromSettings = GcodeLineParser.parseM503Settings(reread.responseLines),
                            lastEepromDiffs = emptyList(),
                            eepromVerificationBanner = "تنظیمات از حافظه بازیابی و بازخوانی شدند."
                        )
                    }
                }
            }
            emitSnackbar("تنظیمات از حافظه بازیابی شد")
        } else {
            emitSnackbar(res.errorReason ?: "بازیابی ناموفق بود")
        }
    }

    fun factoryReset() = runProfileCommand(CommandKeys.FACTORY_RESET) { resetCmd ->
        val res = commandQueue.enqueue(resetCmd)
        if (res.succeeded) {
            val reportCmd = _uiState.value.activeProfile?.commandFor(CommandKeys.REPORT_SETTINGS)?.template
            if (!reportCmd.isNullOrBlank()) {
                val reread = commandQueue.enqueue(reportCmd)
                if (reread.succeeded) {
                    _uiState.update {
                        it.copy(
                            eepromSettings = GcodeLineParser.parseM503Settings(reread.responseLines),
                            lastEepromDiffs = emptyList(),
                            eepromVerificationBanner = "تنظیمات کارخانه در رم بارگذاری شد (برای ثبت دائم M500 بزنید)."
                        )
                    }
                }
            }
            emitSnackbar("تنظیمات کارخانه بارگذاری شد")
        } else {
            emitSnackbar(res.errorReason ?: "بازگردانی تنظیمات کارخانه ناموفق بود")
        }
    }

    fun sendManualCommand(rawCommand: String) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return
        if (!_uiState.value.isConnected) {
            emitSnackbar("ابتدا به پرینتر متصل شوید")
            return
        }
        if (trimmed.any { it.code > 127 }) {
            emitSnackbar("خطا: دستور فقط با حروف و عدد انگلیسی نوشته شود")
            return
        }
        val upper = trimmed.uppercase()
        val word = upper.substringBefore(' ')
        val alwaysAllowed = word in listOf("M105", "M112", "M114", "M115", "M119", "M503") ||
            upper == "M104 S0" || upper == "M140 S0"
        if (!alwaysAllowed && motionBlocked()) return
        invalidateHomeIfMoving(trimmed)
        val slow = listOf("G28", "G29", "M109", "M190", "M303", "M400")
        val timeout = if (word in slow) 120_000L else 15_000L
        viewModelScope.launch {
            val result = commandQueue.enqueue(trimmed, timeoutMs = timeout)
            if (!result.succeeded) emitSnackbar("خطا: ${result.errorReason.orEmpty()}")
        }
    }

    fun updateLogSearch(query: String) {
        _uiState.update { it.copy(logSearchQuery = query) }
    }

    fun updateLogFilter(filter: LogFilter) {
        _uiState.update { it.copy(logFilter = filter) }
    }

    fun toggleLogAutoScroll() {
        _uiState.update { it.copy(logAutoScroll = !it.logAutoScroll) }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList()) }
        appendLog(LogDirection.SYSTEM, "تاریخچه لاگ پاک شد")
    }

    fun shareLogs() {
        val formatter = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val content = buildString {
            appendLine("# MakerTune (MW-X1 / STM32F407) Serial Log")
            appendLine("# Exported: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("# Profile: ${_uiState.value.activeProfile?.displayName ?: "-"}")
            appendLine()
            for (entry in _uiState.value.logs) {
                appendLine("${formatter.format(Date(entry.timestampMillis))} [${entry.direction.tag}] ${entry.message}")
            }
        }
        val fileName = "makertune_log_${System.currentTimeMillis()}.txt"
        val res = FileExporter.shareTextFile(
            context = getApplication(),
            fileName = fileName,
            content = content,
            mimeType = "text/plain",
            chooserTitle = "اشتراک‌گذاری فایل لاگ"
        )
        res.onSuccess {
            emitSnackbar("فایل لاگ آماده اشتراک‌گذاری شد")
        }.onFailure { ex ->
            emitSnackbar("خطا در آماده‌سازی فایل: ${ex.message}")
        }
    }

    fun shareConfigBackup() {
        val json = prefsRepo.exportConfigJson(_uiState.value.machineConfig)
        val fileName = "makertune_config_${System.currentTimeMillis()}.json"
        val res = FileExporter.shareTextFile(
            context = getApplication(),
            fileName = fileName,
            content = json,
            mimeType = "application/json",
            chooserTitle = "ذخیره و اشتراک‌گذاری پشتیبان تنظیمات"
        )
        res.onSuccess {
            appendLog(LogDirection.SYSTEM, "نسخه پشتیبان JSON تنظیمات آماده اشتراک‌گذاری شد")
            emitSnackbar("پشتیبان JSON آماده اشتراک‌گذاری شد")
        }.onFailure { ex ->
            emitSnackbar("خطا در ایجاد پشتیبان: ${ex.message}")
        }
    }

    fun restoreConfigFromJson(json: String): Boolean {
        val parsed = prefsRepo.parseConfigJson(json)
        return parsed.fold(
            onSuccess = { restored ->
                saveMachineConfigExplicit(restored)
                appendLog(LogDirection.SYSTEM, "تنظیمات دستگاه از JSON بازگردانی شد")
                emitSnackbar("تنظیمات با موفقیت بازگردانی شد")
                true
            },
            onFailure = { ex ->
                appendLog(LogDirection.ERROR, "خطا در بازگردانی JSON: ${ex.message}")
                emitSnackbar("فایل JSON نامعتبر است")
                false
            }
        )
    }

    private fun runProfileCommand(commandKey: String, block: suspend (String) -> Unit) {
        if (!_uiState.value.isConnected) {
            emitSnackbar("ابتدا به پرینتر متصل شوید")
            return
        }
        val profile = _uiState.value.activeProfile
        val spec = profile?.commandFor(commandKey)
        if (profile == null || spec == null || !spec.verified || spec.template.isNullOrBlank()) {
            appendLog(LogDirection.WARN, "دستور «${spec?.labelFa ?: commandKey}» در پروفایل فعال تأیید نشده و مسدود شد.")
            emitSnackbar("این قابلیت در پروفایل ${profile?.displayName ?: ""} نیازمند تأیید فرمور است")
            return
        }
        if (_uiState.value.isFirmwareCommandRunning) return

        viewModelScope.launch {
            _uiState.update { it.copy(isFirmwareCommandRunning = true) }
            try {
                block(spec.template)
            } finally {
                _uiState.update { it.copy(isFirmwareCommandRunning = false) }
            }
        }
    }

    fun setJogStep(stepMm: Double) {
        _uiState.update { it.copy(selectedJogStepMm = stepMm) }
    }

    fun homeAxis(axis: Char?) = runProfileCommand(CommandKeys.HOME) { homeBase ->
        if (motionBlocked()) return@runProfileCommand
        val ax = axis?.uppercaseChar()
        val cmd = if (ax == null) homeBase else "$homeBase $ax"
        var ok = commandQueue.enqueue(cmd, timeoutMs = 120_000L).succeeded
        if (ok) ok = commandQueue.enqueue("M400", timeoutMs = 120_000L).succeeded
        if (ok) {
            val position = commandQueue.enqueue("M114")
            ok = position.succeeded &&
                position.responseLines.any { GcodeLineParser.parsePosition(it) != null }
        }
        if (ok) {
            _uiState.update {
                it.copy(
                    homedX = if (ax == null || ax == 'X') true else it.homedX,
                    homedY = if (ax == null || ax == 'Y') true else it.homedY,
                    homedZ = if (ax == null || ax == 'Z') true else it.homedZ
                )
            }
            emitSnackbar("هومینگ انجام شد")
        } else {
            emitSnackbar("خطا در هومینگ یا خواندن موقعیت")
        }
    }

    fun jogAxis(axis: Char, sign: Int) {
        if (motionBlocked()) return
        val state = _uiState.value
        if (!state.isConnected) {
            emitSnackbar("ابتدا به پرینتر متصل شوید")
            return
        }
        val profile = state.activeProfile
        if (profile == null || !profile.isSupported(CommandKeys.MOVE_LINEAR)) {
            emitSnackbar("دستور حرکت در پروفایل ${profile?.displayName ?: ""} تأیید نشده است")
            return
        }
        val ax = axis.uppercaseChar()
        val isHomed = when (ax) {
            'X' -> state.homedX
            'Y' -> state.homedY
            'Z' -> state.homedZ
            else -> false
        }
        if (!isHomed) {
            appendLog(LogDirection.WARN, "حرکت محور $ax متوقف شد: محور ابتدا باید هوم شود.")
            emitSnackbar("ایمنی: ابتدا محور $ax را هوم کنید")
            return
        }

        val delta = state.selectedJogStepMm * sign
        val current = when (ax) {
            'X' -> state.posX
            'Y' -> state.posY
            else -> state.posZ
        }
        val target = current + delta

        // Nozzle-to-bed proximity safety confirmation before downward Z moves close to bed or large Z drops
        if (ax == 'Z' && sign < 0 && (target <= 5.0 || state.selectedJogStepMm >= 50.0)) {
            _uiState.update {
                it.copy(
                    pendingZWarningTarget = target,
                    pendingZWarningStep = state.selectedJogStepMm
                )
            }
            return
        }

        executeJogMove(ax, delta, target)
    }

    fun confirmPendingZMove() {
        if (motionBlocked()) return
        val state = _uiState.value
        val target = state.pendingZWarningTarget ?: return
        val step = state.pendingZWarningStep ?: state.selectedJogStepMm
        _uiState.update { it.copy(pendingZWarningTarget = null, pendingZWarningStep = null) }
        executeJogMove('Z', -step, target)
    }

    fun dismissPendingZMove() {
        _uiState.update { it.copy(pendingZWarningTarget = null, pendingZWarningStep = null) }
    }

    private fun executeJogMove(axis: Char, delta: Double, target: Double) = runProfileCommand(CommandKeys.MOVE_LINEAR) { moveBase ->
        val feedrate = if (axis == 'Z') 600 else 3000
        if (_uiState.value.machineConfig.activeFirmwareProfileId == "makercore") {
            if (!commandQueue.enqueue("M211 S1").succeeded) return@runProfileCommand
        }
        val relRes = commandQueue.enqueue("G91")
        if (!relRes.succeeded) {
            emitSnackbar(relRes.errorReason ?: "خطا در تغییر حالت حرکت نسبی")
            return@runProfileCommand
        }
        val moveCmd = "$moveBase $axis${GcodeLineParser.formatNum(delta)} F$feedrate"
        val moveRes = commandQueue.enqueue(moveCmd, timeoutMs = 30_000L)
        commandQueue.enqueue("G90")
        if (moveRes.succeeded) {
            _uiState.update { s ->
                when (axis) {
                    'X' -> s.copy(posX = target)
                    'Y' -> s.copy(posY = target)
                    'Z' -> s.copy(posZ = target)
                    else -> s
                }
            }
        } else {
            if (moveRes.errorReason?.contains("Command failed") != true) {
                _uiState.update { it.copy(homedX = false, homedY = false, homedZ = false) }
            }
            emitSnackbar(moveRes.errorReason ?: "خطا در اجرای حرکت")
        }
    }

    fun disableAllSteppers() = runProfileCommand(CommandKeys.DISABLE_STEPPERS) { cmd ->
        if (motionBlocked()) return@runProfileCommand
        val res = commandQueue.enqueue(cmd)
        if (res.succeeded) {
            _uiState.update { it.copy(homedX = false, homedY = false, homedZ = false) }
            appendLog(LogDirection.SYSTEM, "کلیه درایورهای فعال موتورها خاموش شدند ($cmd)")
            emitSnackbar("کلیه درایورهای موتورها خاموش شدند")
        } else {
            emitSnackbar(res.errorReason ?: "خطا در خاموش کردن موتورها")
        }
    }

    fun refreshPosition() {
        if (!_uiState.value.isConnected) return
        viewModelScope.launch {
            commandQueue.enqueue("M114")
        }
    }

    private var temperaturePollRunning = false

    fun refreshTemperatures() {
        if (!_uiState.value.isConnected || temperaturePollRunning) return
        val profile = _uiState.value.activeProfile ?: return
        if (!profile.isSupported(CommandKeys.REPORT_TEMP)) return
        val command = profile.commandFor(CommandKeys.REPORT_TEMP)?.template ?: return
        temperaturePollRunning = true
        viewModelScope.launch {
            try {
                commandQueue.enqueue(command)
            } finally {
                temperaturePollRunning = false
            }
        }
    }

    /** Heater commands are never dropped because another command is running. */
    private fun runHeaterCommand(commandKey: String, block: suspend (String) -> Unit) {
        if (!_uiState.value.isConnected) {
            emitSnackbar("ابتدا به پرینتر متصل شوید")
            return
        }
        val profile = _uiState.value.activeProfile ?: return
        if (!profile.isSupported(commandKey)) return
        val template = profile.commandFor(commandKey)?.template ?: return
        viewModelScope.launch { block(template) }
    }

    fun setHotendTarget(targetC: Double) = runHeaterCommand(CommandKeys.SET_HOTEND_TEMP) { cmdBase ->
        val safeTarget = targetC.coerceAtLeast(0.0)
        val cmd = "$cmdBase S${GcodeLineParser.formatNum(safeTarget)}"
        val res = commandQueue.enqueue(cmd)
        if (res.succeeded) {
            _uiState.update {
                it.copy(
                    hotendCommandedTargetC = safeTarget,
                    hotendPresetInputC = if (safeTarget > 0) safeTarget else it.hotendPresetInputC
                )
            }
            emitSnackbar(
                if (safeTarget > 0) "گرم کردن اکسترودر روی ${GcodeLineParser.formatNum(safeTarget)}°C فعال شد"
                else "هیتر اکسترودر خاموش شد"
            )
        } else {
            emitSnackbar(res.errorReason ?: "خطا در ارسال دمای اکسترودر")
        }
    }

    fun toggleHotend200() {
        val currentTarget = _uiState.value.hotendCommandedTargetC
            ?: _uiState.value.temperatures.hotendTarget
            ?: 0.0
        if (currentTarget > 0.0) {
            setHotendTarget(0.0)
        } else {
            setHotendTarget(200.0)
        }
    }

    fun setBedTarget(targetC: Double) = runHeaterCommand(CommandKeys.SET_BED_TEMP) { cmdBase ->
        val safeTarget = targetC.coerceAtLeast(0.0)
        val cmd = "$cmdBase S${GcodeLineParser.formatNum(safeTarget)}"
        val res = commandQueue.enqueue(cmd)
        if (res.succeeded) {
            _uiState.update {
                it.copy(
                    bedCommandedTargetC = safeTarget,
                    bedPresetInputC = if (safeTarget > 0) safeTarget else it.bedPresetInputC
                )
            }
            emitSnackbar(
                if (safeTarget > 0) "گرم کردن صفحه داغ روی ${GcodeLineParser.formatNum(safeTarget)}°C فعال شد"
                else "هیتر صفحه داغ خاموش شد"
            )
        } else {
            emitSnackbar(res.errorReason ?: "خطا در ارسال دمای صفحه داغ")
        }
    }

    fun toggleBed60() {
        val currentTarget = _uiState.value.bedCommandedTargetC
            ?: _uiState.value.temperatures.bedTarget
            ?: 0.0
        if (currentTarget > 0.0) {
            setBedTarget(0.0)
        } else {
            setBedTarget(60.0)
        }
    }

    fun setAllowColdExtrusion(enabled: Boolean) = runProfileCommand(CommandKeys.ALLOW_COLD_EXTRUSION) { cmdBase ->
        val cmd = if (enabled) "$cmdBase P1" else "$cmdBase P0"
        val res = commandQueue.enqueue(cmd)
        if (res.succeeded) {
            _uiState.update { it.copy(allowColdExtrusion = enabled) }
            appendLog(
                if (enabled) LogDirection.WARN else LogDirection.SYSTEM,
                if (enabled) "هشدار: قانون سرد نبودن اکسترودر غیرفعال شد ($cmd)"
                else "قانون ایمنی حداقل دمای اکسترودر مجدداً فعال شد ($cmd)"
            )
            emitSnackbar(if (enabled) "قانون سرد نبودن اکسترودر خاموش شد (M302 P1)" else "قانون محافظت اکسترود سرد فعال شد (M302 P0)")
        } else {
            emitSnackbar(res.errorReason ?: "خطا در تغییر وضعیت قفل اکسترود سرد")
        }
    }

    fun setExtrudeStep(stepMm: Double) {
        _uiState.update { it.copy(extrudeStepMm = stepMm) }
    }

    /** direction: +1 = اکسترود (پایین دادن فیلامنت), -1 = رترکت (بالا کشیدن فیلامنت) */
    fun moveFilament(direction: Int) {
        if (motionBlocked()) return
        val state = _uiState.value
        if (!state.isConnected) {
            emitSnackbar("ابتدا به پرینتر متصل شوید")
            return
        }
        val amount = state.extrudeStepMm * direction
        runProfileCommand(CommandKeys.MOVE_LINEAR) { moveBase ->
            val relRes = commandQueue.enqueue("G91")
            if (!relRes.succeeded) {
                emitSnackbar(relRes.errorReason ?: "خطا در تغییر حالت نسبی")
                return@runProfileCommand
            }
            val cmd = "$moveBase E${GcodeLineParser.formatNum(amount)} F180"
            val moveRes = commandQueue.enqueue(cmd, timeoutMs = 25_000L)
            commandQueue.enqueue("G90")
            if (moveRes.succeeded) {
                emitSnackbar(if (direction > 0) "فیلامنت ${GcodeLineParser.formatNum(state.extrudeStepMm)}mm پایین داده شد" else "فیلامنت ${GcodeLineParser.formatNum(state.extrudeStepMm)}mm بالا کشیده شد")
            } else {
                emitSnackbar(moveRes.errorReason ?: "خطا در حرکت فیلامنت")
            }
        }
    }

    private fun processIncomingTelemetry(line: String) {
        val lower = line.lowercase()
        if (lower.contains("mintemp") || lower.contains("maxtemp") || lower.contains("thermal runaway") || lower.contains("heating failed")) {
            _uiState.update {
                it.copy(
                    isThermistorError = true,
                    hotendCommandedTargetC = 0.0,
                    bedCommandedTargetC = 0.0
                )
            }
            emitSnackbar("خطای ترمیستور شناسایی شد! گرمایش متوقف گردید.")
        }
        GcodeLineParser.parseFirmwareInfo(line)?.let { info ->
            _uiState.update { it.copy(firmwareInfo = info) }
        }
        GcodeLineParser.parseTemperatures(line)?.let { temps ->
            _uiState.update { state ->
                state.copy(
                    temperatures = temps,
                    hotendCommandedTargetC = temps.hotendTarget ?: state.hotendCommandedTargetC,
                    bedCommandedTargetC = temps.bedTarget ?: state.bedCommandedTargetC
                )
            }
        }
        GcodeLineParser.parsePosition(line)?.let { (x, y, z) ->
            _uiState.update { state ->
                state.copy(
                    posX = x ?: state.posX,
                    posY = y ?: state.posY,
                    posZ = z ?: state.posZ
                )
            }
        }
    }

    private suspend fun closeTransportInternal() {
        commandQueue.detach(logMessage = false)
        activeTransport?.close()
        activeTransport = null
        activeUsbDeviceName = null
        calibration.reset()
        tools.reset()
        vibration.stop()
        _uiState.update { it.copy(isThermistorError = false) }
        _uiState.update {
            it.copy(
                homedX = false, homedY = false, homedZ = false,
                pendingZWarningTarget = null, pendingZWarningStep = null,
                hotendCommandedTargetC = null, bedCommandedTargetC = null,
                allowColdExtrusion = false
            )
        }
        if (com.example.BuildConfig.DEBUG) android.util.Log.d("MT_DBG", "MT_DBG_34 linkStateReset")
    }

    private fun appendLog(direction: LogDirection, message: String, isPriority: Boolean = false) {
        val entry = LogEntry(
            id = logIdCounter.getAndIncrement(),
            timestampMillis = System.currentTimeMillis(),
            direction = direction,
            message = message,
            isPriority = isPriority
        )
        _uiState.update { state ->
            val updated = if (state.logs.size >= maxLogEntries) {
                state.logs.drop(state.logs.size - maxLogEntries + 1) + entry
            } else {
                state.logs + entry
            }
            state.copy(logs = updated)
        }
    }

    private fun emitSnackbar(message: String) {
        _snackbarEvents.tryEmit(message)
    }
}
