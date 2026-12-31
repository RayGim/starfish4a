package mobi.pocketcad.starfish4a.repository

import android.content.Context
import android.os.Build
import android.os.Environment
import mobi.pocketcad.starfish4a.serial.VSPPty
import mobi.pocketcad.starfish4a.utils.*
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.Yaml
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.lang.reflect.Field
import java.util.concurrent.atomic.AtomicBoolean
import java.util.regex.Matcher
import java.util.regex.Pattern
import kotlin.math.max
import kotlin.math.roundToInt

enum class ServerStatus(val value: Int, val progress: Boolean = false) {
    DownloadingBootstrap(1),
    ExtractingBootstrap(2),
    BootingUp(3, true),
    Running(4),
    ShuttingDown(3, true),
    Stopped(5),
    Corrupted(6),
    InstallationError(7),
}

enum class ExtrasStatus {
    NotInstalled,
    Installing,
    Installed
}

data class UsbDeviceStatus(val isAttached: Boolean, val port: String = "")

fun ServerStatus.getInstallationProgress(): Int {
    return max(((value.toDouble() / 4) * 100).roundToInt(), 0)
}

fun ServerStatus.isInstallationFinished(): Boolean {
    return value == ServerStatus.Running.value
}

interface OctoPrintHandlerRepository {
    val serverState: StateFlow<ServerStatus>
    val installErrorDescription: StateFlow<String>
    val octoPrintVersion: StateFlow<String>
    val usbDeviceStatus: StateFlow<UsbDeviceStatus>
    val registeredExtensions: StateFlow<List<RegisteredExtension>>
    val cameraServerStatus: StateFlow<Boolean>
    val extrasStatus: StateFlow<ExtrasStatus>
    val printerAlertEvent: StateFlow<PrinterAlertEvent?>
    val serverAlias: StateFlow<String>

    suspend fun beginInstallation()
    fun startOctoPrint()
    fun stopOctoPrint()
    suspend fun restartOctoPrint()
    fun refreshOctoPrintVersion()
    fun startSSH()
    fun stopSSH()
    fun installExtras()
    fun usbAttached(port: String)
    fun getExtrasStatus()
    fun getInstalledExtraBinaries(): Map<String, Boolean>
    fun usbDetached()
    fun consumePrinterAlertEvent(eventId: Long)
    fun resetSSHPassword(password: String)
    fun getConfigValue(value: String): String
    fun updateServerAlias(rawAlias: String?)
    fun getDefaultDeviceAlias(): String
    fun hasCustomServerAlias(): Boolean
    var isCameraServerRunning: Boolean
    val isSSHConfigured: Boolean
}

class OctoPrintHandlerRepositoryImpl(
    val context: Context,
    private val preferences: MainPreferences,
    private val logger: LoggerRepository,
    private val bootstrapRepository: BootstrapRepository,
    private val githubRepository: GithubRepository,
    private val extensionsRepository: ExtensionsRepository,
    private val fifoEventRepository: FIFOEventRepository,
    private val mdnsAdvertiser: OctoPrintMdnsAdvertiser
) : OctoPrintHandlerRepository {
    companion object {
        const val SERVER_RESTART_COMMAND = "echo '{\"eventType\": \"restartServer\"}' > /eventPipe"
        const val SYSTEM_SHUTDOWN_COMMAND = "echo '{\"eventType\": \"stopServer\"}' > /eventPipe"
        const val DEFAULT_PIP_UPDATE_TARGET = "OctoPrint=={target_version}"
        val PLUGIN_EXTRA_BINARIES = listOf("ffmpeg", "g++", "make", "cmake")

        private val OCTOPRINT_VERSION_REGEX = Regex("""(?i)octoprint,\s*version\s+([^\s]+)""")
        private val GENERIC_VERSION_REGEX = Regex("""(?i)version\s+([0-9]+\.[0-9]+[^\s]*)""")

        fun checkPluginExtraBinaries(usrBinDir: File): Map<String, Boolean> {
            val entries = usrBinDir.list()?.toSet().orEmpty()
            return PLUGIN_EXTRA_BINARIES.associateWith { binary ->
                binary in entries || File(usrBinDir, binary).exists()
            }
        }

        fun hasHostOctoPrintInstallation(bootstrapPrefixDir: File): Boolean {
            val entrypoint = File(bootstrapPrefixDir, "entrypoint.sh")
            val octoPrintBin = File(
                bootstrapPrefixDir,
                "bootstrap/home/octoprint/octoprint-venv/bin/octoprint"
            )
            return entrypoint.isFile && octoPrintBin.isFile
        }

        fun parseOctoPrintVersion(rawOutput: String): String? {
            if (rawOutput.isBlank()) return null
            OCTOPRINT_VERSION_REGEX.find(rawOutput)?.groupValues?.getOrNull(1)?.let {
                return it.trim()
            }
            GENERIC_VERSION_REGEX.find(rawOutput)?.groupValues?.getOrNull(1)?.let {
                return it.trim()
            }
            return null
        }

        @Suppress("UNCHECKED_CAST")
        fun applyDiscoveryAndAliasConfig(
            map: MutableMap<String, Any>,
            effectiveAlias: String
        ): Boolean {
            var modified = false

            val pluginsMap = (map["plugins"] as? Map<String, Any>)?.toMutableMap() ?: mutableMapOf()
            val disabledList = (pluginsMap["_disabled"] as? Collection<*>)
                ?.mapNotNull { it?.toString() }
                ?.toMutableList()
                ?: mutableListOf()
            if ("discovery" !in disabledList) {
                disabledList.add("discovery")
                pluginsMap["_disabled"] = disabledList
                map["plugins"] = pluginsMap
                modified = true
            }

            val sanitizedAlias = PrinterAliasHelper.resolveEffectiveAlias(
                customAlias = effectiveAlias,
                defaultName = PrinterAliasHelper.FALLBACK_NAME
            )
            val appearanceMap = (map["appearance"] as? Map<String, Any>)?.toMutableMap() ?: mutableMapOf()
            if (appearanceMap["name"] != sanitizedAlias) {
                appearanceMap["name"] = sanitizedAlias
                map["appearance"] = appearanceMap
                modified = true
            }

            return modified
        }
    }

    private val externalStorageSymlinkPath =
        Environment.getExternalStorageDirectory().path + "/OctoPrint"
    private val bootstrapPrefixDir by lazy {
        val base = try {
            context.filesDir.canonicalFile
        } catch (_: Exception) {
            context.filesDir
        }
        File(base, "bootstrap")
    }
    private val octoPrintStoragePath by lazy {
        "${(context.getExternalFilesDir(null) ?: context.filesDir).absolutePath}/.octoprint"
    }
    private val configFile by lazy {
        File("$octoPrintStoragePath/config.yaml")
    }
    private val octoprintPath = "/home/octoprint/octoprint-venv/bin/octoprint"
    private val octoprintVenvScript = "/home/octoprint/octoprint-venv/bin/activate"

    private val vspPty by lazy { VSPPty() }
    private val yaml by lazy {
        val options = DumperOptions().apply {
            defaultFlowStyle = DumperOptions.FlowStyle.BLOCK
            isPrettyFlow = true
        }
        Yaml(options)
    }

    private var _serverState = MutableStateFlow(ServerStatus.DownloadingBootstrap)
    private var _installErrorDescription = MutableStateFlow("")
    private var _extensionsState = MutableStateFlow(listOf<RegisteredExtension>())
    private var _octoPrintVersion = MutableStateFlow("")
    private var _usbDeviceStatus = MutableStateFlow(UsbDeviceStatus(false))
    private var _cameraServerStatus = MutableStateFlow(false)
    private var _extrasStatus = MutableStateFlow(ExtrasStatus.NotInstalled)
    private val _printerAlertEvent = MutableStateFlow<PrinterAlertEvent?>(null)
    private val _serverAlias = MutableStateFlow(computeEffectiveServerAlias())
    private val printerAlertTracker = PrinterAlertTracker()
    private var wakeLock = Octo4aWakeLock(context, logger)
    private val configLock = Any()

    private var octoPrintProcess: Process? = null
    private var fifoThread: Thread? = null
    private val isRestarting = AtomicBoolean(false)
    private val isStopping = AtomicBoolean(false)

    override val serverState: StateFlow<ServerStatus> = _serverState
    override val installErrorDescription: StateFlow<String> = _installErrorDescription
    override val registeredExtensions: StateFlow<List<RegisteredExtension>> = _extensionsState
    override val octoPrintVersion: StateFlow<String> = _octoPrintVersion
    override val usbDeviceStatus: StateFlow<UsbDeviceStatus> = _usbDeviceStatus
    override val cameraServerStatus: StateFlow<Boolean> = _cameraServerStatus
    override val extrasStatus: StateFlow<ExtrasStatus> = _extrasStatus
    override val printerAlertEvent: StateFlow<PrinterAlertEvent?> = _printerAlertEvent
    override val serverAlias: StateFlow<String> = _serverAlias

    override var isCameraServerRunning: Boolean
        get() = _cameraServerStatus.value
        set(value) {
            _cameraServerStatus.value = value
        }

    override suspend fun beginInstallation() {
        try {
            withContext(Dispatchers.IO) {
                if (!bootstrapRepository.isBootstrapInstalled) {
                    val octoPrintTag = try {
                        githubRepository.getNewestRelease("OctoPrint/OctoPrint").tagName
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        ""
                    }
                    if (octoPrintTag.isNotBlank()) {
                        _octoPrintVersion.emit(octoPrintTag)
                    }

                    logger.log { "No bootstrap detected, proceeding with installation" }
                    _serverState.emit(ServerStatus.DownloadingBootstrap)
                    bootstrapRepository.downloadBootstrap()
                    _serverState.emit(ServerStatus.ExtractingBootstrap)
                    bootstrapRepository.extractBootstrap()
                    logger.log { "Bootstrap installed" }
                    _serverState.emit(ServerStatus.BootingUp)
                    insertInitialConfig()
                    preferences.installedOctoPrintKoPackVersion = 0
                    ensureBundledLanguagePack()
                    refreshOctoPrintVersion()
                    startOctoPrint()
                    logger.log { "Dependencies installed" }
                } else {
                    getExtrasStatus()
                    ensureSoftwareUpdateConfig()
                    ensureBundledLanguagePack()
                    refreshOctoPrintVersion()
                    startOctoPrint()
                    if (preferences.enableSSH) {
                        logger.log { "Enabling ssh" }
                        startSSH()
                    }
                    extensionsRepository.startUpNecessaryExtensions()
                }
            }
        } catch (e: java.lang.Exception) {
            _serverState.emit(ServerStatus.InstallationError)
            _installErrorDescription.emit(e.toString())
            val sw = StringWriter()
            val pw = PrintWriter(sw)
            e.printStackTrace(pw)

            logger.log { "An exception has occurred at:\n$sw\nException:\n${e.toString()}" }
        }
    }

    override fun refreshOctoPrintVersion() {
        try {
            val output = bootstrapRepository
                .runCommand("$octoprintPath --version")
                .getOutputAsString()
            val parsed = parseOctoPrintVersion(output)
            if (!parsed.isNullOrBlank()) {
                _octoPrintVersion.value = parsed
                logger.log(this) { "Installed OctoPrint version: $parsed" }
            }
        } catch (e: Exception) {
            logger.log(this) { "Failed to read installed OctoPrint version: $e" }
        }
    }

    override fun getInstalledExtraBinaries(): Map<String, Boolean> {
        val usrBinDir = File(bootstrapPrefixDir, "bootstrap/usr/bin")
        return checkPluginExtraBinaries(usrBinDir)
    }

    override fun getExtrasStatus() {
        val allInstalled = getInstalledExtraBinaries().values.all { it }

        if (allInstalled) {
            _extrasStatus.value = ExtrasStatus.Installed
        } else if (_extrasStatus.value != ExtrasStatus.Installing) {
            _extrasStatus.value = ExtrasStatus.NotInstalled
        }
    }

    override fun installExtras() {
        if (_extrasStatus.value == ExtrasStatus.NotInstalled) {
            Thread {
                _extrasStatus.value = ExtrasStatus.Installing
                try {
                    retryOperation(logger, maxRetries = 2) {
                        bootstrapRepository.runCommand("apk update && apk add --no-cache build-base g++ make cmake ffmpeg")
                            .waitAndPrintOutput(logger)
                    }
                } catch (e: java.lang.Exception) {
                    logger.log { "Failed to install plugin extras: $e" }
                }

                val allInstalled = getInstalledExtraBinaries().values.all { it }
                _extrasStatus.value = if (allInstalled) {
                    ExtrasStatus.Installed
                } else {
                    ExtrasStatus.NotInstalled
                }
            }.start()
        }
    }

    fun getPid(p: Process): Int {
        var pid = -1
        try {
            val f: Field = p.javaClass.getDeclaredField("pid")
            f.isAccessible = true
            pid = f.getInt(p)
            f.isAccessible = false
        } catch (ignored: Throwable) {
            pid = try {
                val m: Matcher = Pattern.compile("pid=(\\d+)").matcher(p.toString())
                if (m.find()) m.group(1)!!.toInt() else -1
            } catch (ignored2: Throwable) {
                -1
            }
        }
        return pid
    }

    override fun startOctoPrint() {
        if (!isInstalledProperly) {
            _serverState.value = ServerStatus.Corrupted
            return
        }

        wakeLock.acquire()

        if (octoPrintProcess != null && octoPrintProcess!!.isRunning()) {
            logger.log { "Failed to start. OctoPrint already running." }
            return
        }
        bootstrapRepository.run {
            vspPty.createEventPipe(File(bootstrapPrefixDir, "bootstrap/eventPipe").absolutePath)
        }
        isStopping.set(false)
        printerAlertTracker.reset()
        _serverState.value = ServerStatus.BootingUp
        val process = bootstrapRepository.runCommand(
            "LD_PRELOAD=/home/octoprint/ioctl-hook.so ${octoprintPath} serve -b /mnt/external/.octoprint --iknowwhatimdoing"
        )
        octoPrintProcess = process
        Thread {
            try {
                process.inputStream.reader().forEachLine {
                    logger.log(this, LogType.OCTOPRINT) { it }

                    if (it.contains("Listening on")) {
                        _serverState.value = ServerStatus.Running
                        mdnsAdvertiser.start(_serverAlias.value)
                        Thread { refreshOctoPrintVersion() }.start()
                    }

                    val alert = printerAlertTracker.onOctoPrintLogLine(
                        logLine = it,
                        suppressDisconnect = isStopping.get() || isRestarting.get()
                    )
                    if (alert != null) {
                        _printerAlertEvent.value = alert
                    }
                }
            } catch (e: Throwable) {
                if (octoPrintProcess === process && !isRestarting.get()) {
                    stopOctoPrint()
                }
            }
        }.start()
        if (fifoThread?.isAlive != true) {
            fifoThread = Thread {
                fifoEventRepository.handleFifoEvents()
            }
            fifoThread?.start()
        }
    }

    override fun getConfigValue(value: String): String {
        return bootstrapRepository.runCommand("$octoprintPath config get $value")
            .getOutputAsString()
            .replace("\n", "")
            .removeSurrounding("'")
    }

    override fun stopOctoPrint() {
        isStopping.set(true)
        mdnsAdvertiser.stop()
        wakeLock.remove()
        val processToStop = octoPrintProcess
        bootstrapRepository.runCommand("pkill -f \"[o]ctoprint serve\" || true")
        processToStop?.destroy()
        _serverState.value = ServerStatus.ShuttingDown
        Thread {
            var waitedMs = 0
            while (!Thread.interrupted()) {
                Thread.sleep(500)
                waitedMs += 500

                if (processToStop == null || !processToStop.isRunning()) {
                    if (octoPrintProcess === processToStop) {
                        octoPrintProcess = null
                        _serverState.value = ServerStatus.Stopped
                    }
                    break
                }
                if (waitedMs >= 10000) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        processToStop.destroyForcibly()
                    } else {
                        processToStop.destroy()
                    }
                    if (octoPrintProcess === processToStop) {
                        octoPrintProcess = null
                        _serverState.value = ServerStatus.Stopped
                    }
                    break
                }
            }
        }.start()
    }

    override suspend fun restartOctoPrint() {
        if (!isRestarting.compareAndSet(false, true)) {
            logger.log(this) { "OctoPrint restart already in progress, ignoring duplicate request." }
            return
        }
        try {
            withContext(Dispatchers.IO) {
                logger.log(this@OctoPrintHandlerRepositoryImpl) { "Restarting OctoPrint server..." }
                mdnsAdvertiser.stop()
                wakeLock.remove()
                val oldProcess = octoPrintProcess
                _serverState.value = ServerStatus.ShuttingDown
                bootstrapRepository.runCommand("pkill -f \"[o]ctoprint serve\" || true")
                oldProcess?.destroy()

                var waitedMs = 0
                while (oldProcess != null && oldProcess.isRunning() && waitedMs < 10000) {
                    delay(500)
                    waitedMs += 500
                }
                if (oldProcess != null && oldProcess.isRunning()) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        oldProcess.destroyForcibly()
                    } else {
                        oldProcess.destroy()
                    }
                    delay(500)
                }
                octoPrintProcess = null
                delay(1000)
                ensureSoftwareUpdateConfig()
                ensureBundledLanguagePack()
                refreshOctoPrintVersion()
                startOctoPrint()
            }
        } finally {
            isRestarting.set(false)
        }
    }

    override fun resetSSHPassword(password: String) {
        bootstrapRepository.runCommand("echo \"$password\" > /root/.octoCredentials")
        bootstrapRepository.resetSSHPassword(password)
    }

    override fun startSSH() {
        stopSSH()
        bootstrapRepository.runCommand("dropbear -F -R -p ${preferences.sshPort}")
    }

    override fun stopSSH() {
        try {
            bootstrapRepository.runCommand("pkill dropbear").waitAndPrintOutput(logger)
            logger.log(this) { "killed dropbear" }
        } catch (e: java.lang.Exception) {
            logger.log(this) { "Killing dropbear failed: $e" }
        }
    }

    override fun usbAttached(port: String) {
        _usbDeviceStatus.value = UsbDeviceStatus(true, port)
    }

    override fun usbDetached() {
        val wasAttached = _usbDeviceStatus.value.isAttached
        _usbDeviceStatus.value = UsbDeviceStatus(false)
        val alert = printerAlertTracker.onUsbDetached(
            wasAttached = wasAttached,
            suppressDisconnect = isStopping.get() || isRestarting.get()
        )
        if (alert != null) {
            _printerAlertEvent.value = alert
        }
    }

    override fun consumePrinterAlertEvent(eventId: Long) {
        if (_printerAlertEvent.value?.id == eventId) {
            _printerAlertEvent.value = null
        }
    }

    override fun getDefaultDeviceAlias(): String =
        PrinterAliasHelper.defaultDeviceName(context)

    override fun hasCustomServerAlias(): Boolean =
        PrinterAliasHelper.sanitizeAlias(preferences.serverAlias).isNotEmpty()

    private fun computeEffectiveServerAlias(): String =
        PrinterAliasHelper.resolveEffectiveAlias(
            customAlias = preferences.serverAlias,
            defaultName = PrinterAliasHelper.defaultDeviceName(context)
        )

    override fun updateServerAlias(rawAlias: String?) {
        val sanitizedCustom = PrinterAliasHelper.sanitizeAlias(rawAlias)
        preferences.serverAlias = sanitizedCustom
        val effective = PrinterAliasHelper.resolveEffectiveAlias(
            customAlias = sanitizedCustom,
            defaultName = getDefaultDeviceAlias()
        )
        _serverAlias.value = effective
        logger.log(this) { "Updated network display alias to '$effective' (custom=${sanitizedCustom.isNotEmpty()})" }

        if (_serverState.value == ServerStatus.Running) {
            mdnsAdvertiser.start(effective)
        } else {
            mdnsAdvertiser.updateServiceName(effective)
        }

        Thread {
            syncDiscoveryAndAliasConfig(effective)
        }.start()
    }

    private fun syncDiscoveryAndAliasConfig(effectiveAlias: String) {
        try {
            synchronized(configLock) {
                if (!configFile.exists()) return
                val map = getConfig()
                if (applyDiscoveryAndAliasConfig(map, effectiveAlias)) {
                    saveConfig(map)
                    logger.log(this) { "Synced config.yaml appearance.name='$effectiveAlias' and disabled built-in discovery plugin." }
                }
            }
        } catch (e: Exception) {
            logger.log(this) { "Failed to sync alias to config.yaml: $e" }
        }
    }

    private fun insertInitialConfig() {
        bootstrapRepository.ensureHomeDirectory()
        synchronized(configLock) {
            val map = getConfig()
            map["webcam"] = mapOf(
                "stream" to "http://${context.ipAddress}:5001/mjpeg",
                "ffmpeg" to "/usr/bin/ffmpeg",
                "snapshot" to "http://localhost:5001/snapshot"
            )
            map["serial"] = mapOf(
                "autorefresh" to false,
                "exclusive" to false,
                "additionalPorts" to listOf("/dev/ttyOcto4a")
            )
            applySoftwareUpdateDefaults(map)
            applyDiscoveryAndAliasConfig(map, _serverAlias.value)
            saveConfig(map)
        }
    }

    private fun ensureSoftwareUpdateConfig() {
        try {
            bootstrapRepository.ensureHomeDirectory()
            synchronized(configLock) {
                val map = getConfig()
                val swChanged = applySoftwareUpdateDefaults(map)
                val discoveryChanged = applyDiscoveryAndAliasConfig(map, _serverAlias.value)
                if (swChanged || discoveryChanged) {
                    saveConfig(map)
                    logger.log(this) { "Updated config.yaml with Software Update, alias, and discovery settings." }
                }
            }
        } catch (e: Exception) {
            logger.log(this) { "Failed to verify Software Update config: $e" }
        }
    }

    private fun ensureBundledLanguagePack() {
        OctoPrintLanguagePackInstaller.ensureInstalled(
            context = context,
            octoPrintBaseDir = File(octoPrintStoragePath),
            preferences = preferences
        ) { msg ->
            logger.log(this) { msg }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun applySoftwareUpdateDefaults(map: MutableMap<String, Any>): Boolean {
        var modified = false

        val serverMap = (map["server"] as? Map<String, Any>)?.toMutableMap() ?: mutableMapOf()
        val commandsMap = (serverMap["commands"] as? Map<String, Any>)?.toMutableMap() ?: mutableMapOf()
        if ((commandsMap["serverRestartCommand"] as? String).isNullOrBlank()) {
            commandsMap["serverRestartCommand"] = SERVER_RESTART_COMMAND
            modified = true
        }
        if ((commandsMap["systemShutdownCommand"] as? String).isNullOrBlank()) {
            commandsMap["systemShutdownCommand"] = SYSTEM_SHUTDOWN_COMMAND
            modified = true
        }
        if (modified) {
            serverMap["commands"] = commandsMap
            map["server"] = serverMap
        }

        val pluginsMap = (map["plugins"] as? Map<String, Any>)?.toMutableMap() ?: mutableMapOf()
        val softwareUpdateMap =
            (pluginsMap["softwareupdate"] as? Map<String, Any>)?.toMutableMap() ?: mutableMapOf()
        var swModified = false
        if ((softwareUpdateMap["octoprint_type"] as? String).isNullOrBlank()) {
            softwareUpdateMap["octoprint_type"] = "github_release"
            swModified = true
        }
        if ((softwareUpdateMap["octoprint_method"] as? String).isNullOrBlank()) {
            softwareUpdateMap["octoprint_method"] = "pip"
            swModified = true
        }
        if ((softwareUpdateMap["octoprint_pip_target"] as? String).isNullOrBlank()) {
            softwareUpdateMap["octoprint_pip_target"] = DEFAULT_PIP_UPDATE_TARGET
            swModified = true
        }
        if (swModified) {
            pluginsMap["softwareupdate"] = softwareUpdateMap
            map["plugins"] = pluginsMap
            modified = true
        }

        return modified
    }

    private fun getConfig(): MutableMap<String, Any> {
        var output = emptyMap<String, Any>()
        if (configFile.exists()) {
            @Suppress("UNCHECKED_CAST")
            output = (yaml.load(configFile.inputStream()) as? Map<String, Any>) ?: emptyMap()
        } else {
            val file = File(octoPrintStoragePath)
            file.mkdirs()
            configFile.createNewFile()
        }
        return output.toMutableMap()
    }

    fun saveConfig(config: MutableMap<String, Any>) {
        val writer = FileWriter(configFile, false)
        yaml.dump(config, writer)
        writer.flush()
        writer.close()
        val backupFile = File("$octoPrintStoragePath/config.backup")
        backupFile.delete()
    }

    override val isSSHConfigured: Boolean
        get() = bootstrapRepository.isSSHConfigured

    val isInstalledProperly: Boolean
        get() {
            if (hasHostOctoPrintInstallation(bootstrapPrefixDir)) {
                return true
            }
            return try {
                bootstrapRepository
                    .runCommand("ls $octoprintPath && echo available")
                    .getOutputAsString()
                    .contains("available")
            } catch (e: Exception) {
                logger.log(this) { "Fallback installation probe failed: ${e.message}" }
                false
            }
        }
}
