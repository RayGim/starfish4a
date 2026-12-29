package mobi.pocketcad.starfish4a.repository

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import mobi.pocketcad.starfish4a.utils.TarGzExtractor
import mobi.pocketcad.starfish4a.utils.getArchString
import mobi.pocketcad.starfish4a.utils.setPassword
import mobi.pocketcad.starfish4a.utils.waitAndPrintOutput
import mobi.pocketcad.starfish4a.viewmodel.BootstrapItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

interface BootstrapRepository {
    val commandsFlow: SharedFlow<String>
    val downloadProgressData: LiveData<Int>
    val isBootstrapInstallItemSelected: Boolean
    suspend fun downloadBootstrap()
    suspend fun extractBootstrap()
    fun runCommand(
        command: String,
        prooted: Boolean = true,
        root: Boolean = true,
        bash: Boolean = false
    ): Process

    fun ensureHomeDirectory()
    fun resetSSHPassword(newPassword: String)

    fun selectReleaseForInstallation(release: BootstrapItem)

    val isBootstrapInstalled: Boolean
    val isSSHConfigured: Boolean
    val bootstrapVersion: String
}

class BootstrapRepositoryImpl(
    private val logger: LoggerRepository,
    @Suppress("UNUSED_PARAMETER") private val githubRepository: GithubRepository,
    val context: Context
) : BootstrapRepository {
    private val internalFilesDir: String by lazy {
        try {
            // Resolve symlinks (e.g. /data/user/0 -> /data/data on Android 7-9) so
            // PWD, ROOTFS_DIR, and PROOT_L2S_DIR match proot's internal realpath().
            context.filesDir.canonicalPath
        } catch (_: IOException) {
            context.filesDir.absolutePath
        }
    }
    val prefixPath: String by lazy { "$internalFilesDir/bootstrap" }
    val rootfsPath: String by lazy { "$prefixPath/bootstrap" }
    val homePath: String by lazy { internalFilesDir }

    val filesPath: String by lazy {
        (context.getExternalFilesDir(null) ?: context.filesDir).absolutePath
    }

    private var _commandsFlow = MutableSharedFlow<String>(100)
    private var _downloadProgressFlow = MutableStateFlow(0)
    private var _selectedGitHubRelease: BootstrapItem? = defaultOfflineBundle()

    override val commandsFlow: SharedFlow<String>
        get() = _commandsFlow

    override val downloadProgressData: LiveData<Int>
        get() = _downloadProgressFlow.asLiveData()

    override val isBootstrapInstallItemSelected: Boolean
        get() = true

    override fun selectReleaseForInstallation(release: BootstrapItem) {
        _selectedGitHubRelease = release
    }

    /**
     * Reads ELF e_machine from extracted nativeLibraryDir/libproot.so so the Alpine rootfs
     * architecture is guaranteed to match the exact ABI Android selected for this app process.
     */
    private fun resolveAlpineArch(): String {
        val prootFile = File(context.applicationInfo.nativeLibraryDir, "libproot.so")
        if (prootFile.isFile && prootFile.length() >= 20) {
            try {
                RandomAccessFile(prootFile, "r").use { raf ->
                    val header = ByteArray(20)
                    raf.readFully(header)
                    if (header[0] == 0x7f.toByte() &&
                        header[1] == 'E'.code.toByte() &&
                        header[2] == 'L'.code.toByte() &&
                        header[3] == 'F'.code.toByte()
                    ) {
                        val machine = (header[18].toInt() and 0xFF) or
                            ((header[19].toInt() and 0xFF) shl 8)
                        return when (machine) {
                            183 -> "aarch64" // EM_AARCH64 (arm64-v8a)
                            40 -> "armv7"    // EM_ARM (armeabi-v7a)
                            62 -> "x86_64"   // EM_X86_64 (x86_64)
                            else -> getArchString()
                        }
                    }
                }
            } catch (e: Exception) {
                logger.log(this) { "Failed to inspect libproot.so ELF header, falling back: $e" }
            }
        }
        return getArchString()
    }

    override suspend fun downloadBootstrap() {
        withContext(Dispatchers.IO) {
            _downloadProgressFlow.value = 0

            val installedMarker = File(prefixPath, ".installed")
            if (installedMarker.exists()) {
                _downloadProgressFlow.value = 100
                return@withContext
            }

            val prefixDir = File(prefixPath)
            if (prefixDir.exists()) {
                logger.log(this) { "Cleaning previous incomplete bootstrap directory..." }
                deleteFolder(prefixDir)
            }

            val rootfsDir = File(rootfsPath)
            val tmpDir = File(prefixDir, "tmp")
            ensureDirectoryExists(prefixDir)
            ensureDirectoryExists(rootfsDir)
            ensureDirectoryExists(tmpDir)

            val alpineArch = resolveAlpineArch()
            val assetName = "alpine-minirootfs-$alpineArch.tgz"
            logger.log(this) { "Unpacking offline Alpine 3.21.10 ($alpineArch) bundle from APK assets..." }
            _downloadProgressFlow.value = 10

            // Copy shell script and normalize LF line endings
            copyTextAssetNormalized("entrypoint.sh", File(prefixDir, "entrypoint.sh"))
            File(prefixDir, "entrypoint.sh").setExecutable(true, false)
            copyTextAssetNormalized("fake_proc_stat", File(prefixDir, "fake_proc_stat"))
            copyTextAssetNormalized("ioctl-hook.c", File(prefixDir, "ioctl-hook.c"))
            File(prefixDir, "build-version.txt").writeText("alpine-3.21.10-$alpineArch-offline")
            _downloadProgressFlow.value = 20

            logger.log(this) { "Extracting $assetName directly to $rootfsPath (pure Kotlin extractor)..." }
            context.assets.open(assetName).use { assetStream ->
                val count = TarGzExtractor.extract(assetStream, rootfsDir) { entries ->
                    // Alpine 3.21 minirootfs has ~521 entries; report progress smoothly 20 -> 85%
                    val pct = (20 + (entries * 65 / 521)).coerceIn(20, 85)
                    if (pct != _downloadProgressFlow.value) {
                        _downloadProgressFlow.value = pct
                    }
                }
                logger.log(this) { "Extracted $count entries from $assetName." }
            }
            _downloadProgressFlow.value = 90

            // Configure DNS, hosts, and Alpine v3.21 repositories (main + community)
            val etcDir = File(rootfsDir, "etc")
            ensureDirectoryExists(etcDir)
            File(etcDir, "resolv.conf").writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n")
            File(etcDir, "hosts").writeText("127.0.0.1 localhost\n::1 localhost\n")

            val apkDir = File(etcDir, "apk")
            ensureDirectoryExists(apkDir)
            File(apkDir, "repositories").writeText(
                "https://dl-cdn.alpinelinux.org/alpine/v3.21/main\n" +
                    "https://dl-cdn.alpinelinux.org/alpine/v3.21/community\n"
            )

            // Stage ioctl-hook.c inside rootfs /tmp for musl compilation
            val rootfsTmp = File(rootfsDir, "tmp")
            ensureDirectoryExists(rootfsTmp)
            File(prefixDir, "ioctl-hook.c").copyTo(File(rootfsTmp, "ioctl-hook.c"), overwrite = true)

            _downloadProgressFlow.value = 100
            logger.log(this) { "Alpine minirootfs ($alpineArch) ready." }
        }
    }

    override suspend fun extractBootstrap() {
        withContext(Dispatchers.IO) {
            logger.log(this) { "Verifying proot + Alpine environment..." }
            runCommand("uname -a && cat /etc/alpine-release").waitAndPrintOutput(logger)

            logger.log(this) { "Installing Python 3.12, prebuilt C-extension wheels, and build tools via apk..." }
            runCommand(
                "apk update && apk add --no-cache " +
                    "bash curl ca-certificates dropbear " +
                    "python3 py3-pip py3-wheel py3-setuptools " +
                    "py3-yaml py3-psutil py3-pillow py3-netifaces py3-cryptography py3-cffi py3-lxml " +
                    "gcc musl-dev python3-dev linux-headers libffi-dev openssl-dev zlib-dev jpeg-dev"
            ).waitAndPrintOutput(logger)

            logger.log(this) { "Setting up octoprint user and compiling ioctl-hook.so..." }
            runCommand(
                "(id octoprint >/dev/null 2>&1 || adduser -D octoprint) && " +
                    "mkdir -p /home/octoprint && " +
                    "gcc -shared -fPIC -O2 /tmp/ioctl-hook.c -o /home/octoprint/ioctl-hook.so -ldl && " +
                    "rm -f /tmp/ioctl-hook.c"
            ).waitAndPrintOutput(logger)

            logger.log(this) { "Creating Python virtual environment and installing OctoPrint from PyPI..." }
            runCommand(
                "python3 -m venv --system-site-packages /home/octoprint/octoprint-venv && " +
                    "MAX_CONCURRENCY=2 /home/octoprint/octoprint-venv/bin/pip install --no-cache-dir OctoPrint"
            ).waitAndPrintOutput(logger)

            logger.log(this) { "Preparing external OctoPrint directories..." }
            runCommand("mkdir -p /mnt/external/.octoprint/plugins /mnt/external/extensions").waitAndPrintOutput(logger)

            // Mark installation complete only after every step succeeded
            File(prefixPath, ".installed").writeText("ok\n")
            logger.log(this) { "Offline Alpine + OctoPrint installation completed." }
        }
    }

    private fun copyTextAssetNormalized(assetName: String, destination: File) {
        val text = context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        destination.writeText(text.replace("\r\n", "\n"), Charsets.UTF_8)
    }

    private fun ensureDirectoryExists(directory: File) {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw RuntimeException("Unable to create directory: " + directory.absolutePath)
        }
    }

    @Throws(IOException::class)
    fun deleteFolder(fileOrDirectory: File) {
        if (fileOrDirectory.isDirectory) {
            val canonicalDir = fileOrDirectory.canonicalFile
            val children = fileOrDirectory.listFiles()
            if (children != null) {
                for (child in children) {
                    val canonicalChild = child.canonicalFile
                    val isRealSubdirectory = child.isDirectory &&
                        canonicalChild.parentFile == canonicalDir &&
                        canonicalChild.name == child.name
                    if (isRealSubdirectory) {
                        deleteFolder(child)
                    } else {
                        child.delete()
                    }
                }
            }
        }
        fileOrDirectory.delete()
    }

    override fun runCommand(
        command: String,
        prooted: Boolean,
        root: Boolean,
        bash: Boolean
    ): Process {
        logger.log { ">$command" }
        val filesDirPath = internalFilesDir
        val externalDir = File(filesPath)
        if (!externalDir.exists()) {
            externalDir.mkdirs()
        }
        val pb = ProcessBuilder()
        pb.redirectErrorStream(true)
        pb.environment()["HOME"] = "$filesDirPath/bootstrap"
        pb.environment()["LANG"] = "C.UTF-8"
        pb.environment()["PWD"] = "$filesDirPath/bootstrap"
        pb.environment()["NATIVE_LIB_DIR"] = context.applicationInfo.nativeLibraryDir
        logger.log(this) { filesPath }
        val extraBinds = mutableListOf("-b ${filesPath}:/mnt/external")
        val serialPipe = File(filesDirPath, "serialpipe")
        if (serialPipe.exists()) {
            extraBinds.add("-b ${serialPipe.absolutePath}:/dev/ttyOcto4a")
        }
        pb.environment()["EXTRA_BIND"] = extraBinds.joinToString(" ")
        pb.environment()["PATH"] =
            "/sbin:/system/sbin:/product/bin:/apex/com.android.runtime/bin:/system/bin:/system/xbin:/odm/bin:/vendor/bin:/vendor/xbin"
        pb.directory(File("$filesDirPath/bootstrap"))
        val user = if (root) "root" else "octoprint"
        if (prooted) {
            val shell = if (bash) "/bin/bash" else "/bin/sh"
            pb.command("sh", "entrypoint.sh", user, shell, "-c", command)
        } else {
            pb.command("sh", "-c", command)
        }
        return pb.start()
    }

    override fun ensureHomeDirectory() {
        val homeFile = File(homePath)
        if (!homeFile.exists()) {
            homeFile.mkdir()
        }
    }

    override val isSSHConfigured: Boolean
        get() {
            return File("$rootfsPath/home/octoprint/.ssh_configured").exists()
        }

    override val bootstrapVersion: String
        get() = File(prefixPath, "build-version.txt").let {
            if (it.exists()) it.readText().trim() else "alpine-3.21.10-offline"
        }

    override fun resetSSHPassword(newPassword: String) {
        logger.log(this) { "Deleting password just in case" }
        try {
            runCommand("passwd -d octoprint").waitAndPrintOutput(logger)
        } catch (e: java.lang.Exception) {
            logger.log(this) { "Failed to delete password: $e" }
        }
        runCommand("passwd octoprint").setPassword(newPassword)
        try {
            runCommand("passwd -d root").waitAndPrintOutput(logger)
        } catch (e: java.lang.Exception) {
            logger.log(this) { "Failed to delete password: $e" }
        }
        runCommand("passwd root").setPassword(newPassword)
        runCommand("touch /home/octoprint/.ssh_configured", root = true)
    }

    override val isBootstrapInstalled: Boolean
        get() = File(prefixPath, ".installed").exists()

    companion object {
        fun defaultOfflineBundle(): BootstrapItem {
            val arch = getArchString()
            return BootstrapItem(
                title = "OctoPrint (Latest PyPI)",
                bootstrapVersion = "Alpine 3.21.10 (offline • $arch)",
                assetUrl = "asset://alpine-minirootfs-$arch.tgz",
                prerelease = false,
                recommended = true
            )
        }
    }
}
