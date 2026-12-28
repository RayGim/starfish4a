package mobi.pocketcad.starfish4a.camera

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.annotation.AnyThread
import androidx.annotation.RequiresApi
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import mobi.pocketcad.starfish4a.R
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.OnLifecycleEvent
import mobi.pocketcad.starfish4a.repository.LoggerRepository
import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepository
import mobi.pocketcad.starfish4a.utils.CancelableTimer
import mobi.pocketcad.starfish4a.utils.WaitableEvent
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences
import org.koin.android.ext.android.inject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine


const val UNBIND_DELAY_MS: Long = 5 * 60 * 1000 // Unbind the camera after 5 minutes of no use
const val UNBIND_STREAM_DELAY_MS: Long = 10 * 1000 // Unbind streams faster to save CPU
const val SNAPSHOT_FLASH_DELAY_MS: Long = 1000 // How long to turn flash on before taking snapshot
const val SNAPSHOT_STREAM_FALLBACK_TIMEOUT_MS: Long = 3000
const val SNAPSHOT_FRESH_FRAME_MAX_AGE_MS: Long = 2000
const val JPEG_QUALITY: Int = 70
const val CAMERA_NOTIFICATION_ID: Int = 2

@RequiresApi(Build.VERSION_CODES.LOLLIPOP)
class CameraService : LifecycleService(), MJpegFrameProvider {

  enum class InitState {
    NOT_INITIALIZED,
    INITIALIZING,
    INITIALIZED,
    UNINITIALIZING,
    FAILED
  }

  data class CompletableInitState(
      var state: InitState,
      val callback: ((CompletableInitState) -> Unit)? = null,
      val unbindDelayMs: Long = UNBIND_DELAY_MS,
      var refcnt: Int = 0,
      var waitEvent: WaitableEvent = WaitableEvent(),
      val unbindTimer: CancelableTimer = CancelableTimer(),
      var cameraControl: CameraControl? = null,
      var minFocalLength: Float? = null
  )

  private fun CompletableInitState.setState(newState: InitState) {
    state = newState
    callback?.invoke(this)
  }

  data class LatestFrameInfo(
      val waitEvent: WaitableEvent = WaitableEvent(),
      var frameInfo: MJpegFrameProvider.FrameInfo,
      var lastFrameTimestampMs: Long = 0L
  )

  private val _cameraSettings: MainPreferences by inject()
  private val _logger: LoggerRepository by inject()

  private val _latestFrameInfo: LatestFrameInfo =
      LatestFrameInfo(frameInfo = MJpegFrameProvider.FrameInfo(id = 1))
  private val _frameConditionLock = ReentrantLock()
  private val _frameAvailableCondition = _frameConditionLock.newCondition()

  @Volatile
  private var _cameraProcessProvider: ProcessCameraProvider? = null
  private val _cameraProviderLock = ReentrantLock()
  private val _cameraProviderReady = _cameraProviderLock.newCondition()
  private val _cameraBoundUseCases: MutableMap<UseCase, CompletableInitState> = HashMap()
  private var _fpsLimit: Int = -1
  private var _torchRefCnt = AtomicInteger(0)
  private val _octoprintHandler: OctoPrintHandlerRepository by inject()
  private val _cameraEnumerationRepository: CameraEnumerationRepository by inject()
  private val _captureExecutor by lazy { Executors.newCachedThreadPool() }
  private val nativeUtils by lazy { NativeCameraUtils() }

  private val _mjpegServer by lazy { MJpegServer(5001, this) }
  private val _callbackExecutorPool by lazy { Executors.newCachedThreadPool() }
  private var _lastImageMilliseconds = System.currentTimeMillis()

  fun getCameraMinFocalLength(): Float? {
    var minFocalLength: Float? = null
    _cameraBoundUseCases.entries
      .firstOrNull { it.value.cameraControl != null }
      ?.let { entry -> minFocalLength = entry.value.minFocalLength }
    _logger.log(this) { "Got min focal length : $minFocalLength" }
    return minFocalLength
  }

  private val _cameraSelector by lazy {
    CameraSelector.Builder()
        .apply {
          requireLensFacing(
              _cameraEnumerationRepository
                  .cameraWithId(_cameraSettings.selectedCamera!!)
                  ?.lensFacing ?: CameraSelector.LENS_FACING_FRONT)
        }
        .build()
  }

  private val _cameraPreview by lazy {
    val builder =
      Preview.Builder()
        .setTargetResolution(
          Size.parseSize(_cameraSettings.selectedVideoResolution ?: "1280x720"))
        .setTargetRotation(getSettingsRotation())

    val ret = builder.build()
    _cameraBoundUseCases[ret] =
      CompletableInitState(
        InitState.NOT_INITIALIZED,
        callback = ::torchControlCallback,
        unbindDelayMs = UNBIND_STREAM_DELAY_MS)
    ret
  }

  private val _imageCapture by lazy {
    val builder =
        ImageCapture.Builder()
            .setTargetResolution(Size.parseSize(_cameraSettings.selectedResolution ?: "1280x720"))
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setTargetRotation(getSettingsRotation())
            .setFlashMode(ImageCapture.FLASH_MODE_OFF)
    val ret = builder.build()

    _cameraBoundUseCases[ret] =
        CompletableInitState(
            InitState.NOT_INITIALIZED,
            callback = ::torchControlCallback,
            unbindDelayMs = UNBIND_DELAY_MS)

    ret
  }

  private val _imageAnalysis by lazy {
    val builder =
        ImageAnalysis.Builder()
            .setTargetResolution(
                Size.parseSize(_cameraSettings.selectedVideoResolution ?: "1280x720"))
            .setTargetRotation(getSettingsRotation())
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)

    val ret = builder.build()
    _cameraBoundUseCases[ret] =
        CompletableInitState(
            InitState.NOT_INITIALIZED,
            callback = ::torchControlCallback,
            unbindDelayMs = UNBIND_STREAM_DELAY_MS)
    ret.setAnalyzer(_callbackExecutorPool, ::analyzeFrame)

    ret
  }

  private fun getCameraControl(): CameraControl? {
    var cameraControl: CameraControl? = null
    _cameraBoundUseCases.entries
        .firstOrNull { it.value.cameraControl != null }
        ?.let { entry -> cameraControl = entry.value.cameraControl }
    _logger.log(this) { "Got camera control : $cameraControl" }
    return cameraControl
  }

  private fun addTorchUser(cameraControl: CameraControl? = null) {
      val refCnt = _torchRefCnt.incrementAndGet()
      if (refCnt == 1) {
        _logger.log(this) { "Torch now has users" }
      }
      if (refCnt > 0 ) {
        if (_cameraSettings.flashWhenObserved) {
          (cameraControl ?: getCameraControl())?.enableTorch(true)
        }
      }
  }

  private fun removeTorchUser(cameraControl: CameraControl? = null) {
      if (_torchRefCnt.get() > 0) {
        _torchRefCnt.decrementAndGet()
      } else {
        _logger.log(this) { "Excessive removeTorchUser calls!" }
      }
      if (_torchRefCnt.get() == 0) {
        if (_cameraSettings.flashWhenObserved) {
          (cameraControl ?: getCameraControl())?.enableTorch(false)
        }
        _logger.log(this) { "Torch has no more users" }
      }
  }

  private fun torchControlCallback(initState: CompletableInitState): Unit {
    when (initState.state) {
      InitState.INITIALIZED -> {
        addTorchUser(initState.cameraControl)
      }
      InitState.UNINITIALIZING -> {
        removeTorchUser(initState.cameraControl)
      }
      else -> {}
    }
  }

  private fun getSettingsRotation(): Int {
    val currentRotation = _cameraSettings.imageRotation?.toIntOrNull() ?: -1
    return when (currentRotation) {
      90 -> Surface.ROTATION_90
      180 -> Surface.ROTATION_180
      270 -> Surface.ROTATION_270
      else -> Surface.ROTATION_0
    }
  }

  private fun getBestAvailFps(): Int {
    val targetFps = _cameraSettings.fpsLimit?.toIntOrNull() ?: -1
    val availableFps =
        _cameraEnumerationRepository.cameraWithId(_cameraSettings.selectedCamera!!)?.frameRates
    val bestFps = availableFps?.firstOrNull { it >= targetFps } ?: -1
    return bestFps
  }

  private fun toBitmap(buffer: ByteBuffer, rotation: Float = 0f): Bitmap? {
    val bytes = ByteArray(buffer.remaining()).apply { buffer.get(this) }
    val original = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
    if (rotation == 0f) {
      return original
    }
    val matrix = Matrix().apply { postRotate(rotation) }
    val rotated = Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
    if (rotated !== original) {
      original.recycle()
    }
    return rotated
  }

  private fun compressNv21(
      nv21: ByteArray,
      width: Int,
      height: Int,
      quality: Int = JPEG_QUALITY
  ): ByteArray {
    val out = ByteArrayOutputStream()
    val yuvImage = YuvImage(nv21, ImageFormat.NV21, width, height, null)
    yuvImage.compressToJpeg(Rect(0, 0, width, height), quality, out)
    return out.toByteArray()
  }

  private fun setNextFrame(image: ByteArray) {
    synchronized(_latestFrameInfo) {
      _latestFrameInfo.frameInfo =
          _latestFrameInfo.frameInfo.copy(image = image, id = _latestFrameInfo.frameInfo.id + 1)
      _latestFrameInfo.lastFrameTimestampMs = System.currentTimeMillis()
    }
    _frameConditionLock.withLock {
      _frameAvailableCondition.signalAll()
    }
    _latestFrameInfo.waitEvent.set()
  }

  override fun getNewFrame(prevFrame: MJpegFrameProvider.FrameInfo?): MJpegFrameProvider.FrameInfo {
    while (_latestFrameInfo.frameInfo.id <= (prevFrame?.id ?: 0)) {
      _latestFrameInfo.waitEvent.wait(autoreset = true)
    }
    synchronized(_latestFrameInfo) {
      return _latestFrameInfo.frameInfo.copy()
    }
  }

  inner class LocalBinder : Binder() {
    fun getService(): CameraService = this@CameraService
  }

  private val binder = LocalBinder()

  @AnyThread
  private fun captureSnapshotFromStream(
      timeoutMs: Long = SNAPSHOT_STREAM_FALLBACK_TIMEOUT_MS
  ): ByteArray {
    val streamActive = synchronized(_cameraBoundUseCases) {
      val state = _cameraBoundUseCases[_imageAnalysis]?.state
      state == InitState.INITIALIZED || state == InitState.UNINITIALIZING
    }
    if (streamActive) {
      val existingFrame = synchronized(_latestFrameInfo) {
        val ageMs = System.currentTimeMillis() - _latestFrameInfo.lastFrameTimestampMs
        val img = _latestFrameInfo.frameInfo.image
        if (img != null && img.isNotEmpty() && ageMs <= SNAPSHOT_FRESH_FRAME_MAX_AGE_MS) img else null
      }
      if (existingFrame != null) {
        _logger.log(this) {
          "Using active MJPEG stream frame for snapshot fallback (${existingFrame.size} bytes)"
        }
        return existingFrame
      }
    }

    if (!registerListener()) {
      _logger.log(this) { "Snapshot stream fallback failed: could not initialize ImageAnalysis" }
      return ByteArray(0)
    }
    try {
      val prevId = synchronized(_latestFrameInfo) { _latestFrameInfo.frameInfo.id }
      val deadline = System.currentTimeMillis() + timeoutMs
      var captured = ByteArray(0)
      _frameConditionLock.withLock {
        while (true) {
          val frame = synchronized(_latestFrameInfo) { _latestFrameInfo.frameInfo }
          if (frame.id > prevId && frame.image != null && frame.image.isNotEmpty()) {
            _logger.log(this) {
              "Captured snapshot via ImageAnalysis fallback (${frame.image.size} bytes)"
            }
            captured = frame.image
            break
          }
          val remaining = deadline - System.currentTimeMillis()
          if (remaining <= 0) {
            val fallback = synchronized(_latestFrameInfo) { _latestFrameInfo.frameInfo.image }
            if (fallback != null && fallback.isNotEmpty()) {
              captured = fallback
            }
            break
          }
          try {
            _frameAvailableCondition.await(remaining, TimeUnit.MILLISECONDS)
          } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            break
          }
        }
      }
      return captured
    } finally {
      unregisterListener()
    }
  }

  override suspend fun takeSnapshot(): ByteArray = suspendCoroutine { cont ->
    _logger.log(this) { "Received takeSnapshot request" }
    val resumed = AtomicBoolean(false)
    fun resumeOnce(bytes: ByteArray) {
      if (resumed.compareAndSet(false, true)) {
        cont.resume(bytes)
      }
    }

    if (!initUseCase(_imageCapture, block = true)) {
      _logger.log(this) { "ImageCapture bind unavailable, falling back to MJPEG stream frame" }
      resumeOnce(captureSnapshotFromStream())
      return@suspendCoroutine
    }

    Handler(Looper.getMainLooper())
        .postDelayed(
            {
              _imageCapture.takePicture(
                  _captureExecutor,
                  object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                      _logger.log(this) { "Snapshot Capture Success" }
                      var result = ByteArray(0)
                      try {
                        val bitmap =
                            toBitmap(
                                image.planes[0].buffer,
                                image.imageInfo.rotationDegrees.toFloat())
                        if (bitmap != null) {
                          try {
                            val compressedStream = ByteArrayOutputStream()
                            bitmap.compress(
                                Bitmap.CompressFormat.JPEG, JPEG_QUALITY, compressedStream)
                            result = compressedStream.toByteArray()
                          } finally {
                            bitmap.recycle()
                          }
                        }
                      } catch (e: Exception) {
                        _logger.log(this) { "Failed to process captured snapshot: $e" }
                      } finally {
                        image.close()
                        deinitUseCase(_imageCapture)
                      }
                      if (result.isEmpty()) {
                        result = captureSnapshotFromStream()
                      }
                      resumeOnce(result)
                      super.onCaptureSuccess(image)
                    }

                    override fun onError(exception: ImageCaptureException) {
                      _logger.log(this) { "Failed to capture image: $exception" }
                      deinitUseCase(_imageCapture)
                      resumeOnce(captureSnapshotFromStream())
                      super.onError(exception)
                    }
                  })
            },
            SNAPSHOT_FLASH_DELAY_MS)
  }

  private fun sleepToLimitFps() {
    // Roughly limit fps to user's chosen value
    if (_fpsLimit > 0) {
      val timeDiff = System.currentTimeMillis() - _lastImageMilliseconds
      _lastImageMilliseconds = System.currentTimeMillis()
      val targetFrameTime = 1000 / _fpsLimit
      if (timeDiff < targetFrameTime) {
        Thread.sleep(targetFrameTime - timeDiff)
      }
    }
  }

  private fun analyzeFrame(image: ImageProxy) {
    val isI420 = (image.planes[1].pixelStride == 1)
    var nv21: ByteArray =
        if (isI420) nativeUtils.yuvToNv21Slow(image) else nativeUtils.toNv21(image)!!
    var realWidth = image.width
    var realHeight = image.height

    val rotation: Int = image.imageInfo.rotationDegrees
    if (rotation > 0) {
      nv21 = RotateUtils.rotate(nv21, realWidth, realHeight, rotation)!!
      if (rotation != 180) {
        realWidth = image.height
        realHeight = image.width
      }
    }
    setNextFrame(compressNv21(nv21, realWidth, realHeight))
    image.close()
    sleepToLimitFps()
  }

  override fun registerListener(): Boolean {
    _logger.log(this) { "Camera server register stream listener" }
    return initUseCase(_imageAnalysis, block = true)
  }

  override fun unregisterListener() {
    _logger.log(this) { "Camera server unregister stream listener" }
    deinitUseCase(_imageAnalysis)
  }

  override fun onBind(intent: Intent): IBinder {
    super.onBind(intent)
    return binder
  }

  override fun onDestroy() {
    super.onDestroy()
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    Thread { _mjpegServer.stopServer() }.start()
    _octoprintHandler.isCameraServerRunning = false
  }

  fun hookPreviewLifecycleObserver(lifecycleOwner: LifecycleOwner) {
    // Bind to preview destruction via the passed in lifecycleowner
    lifecycleOwner
      .lifecycle
      .addObserver(
        object : LifecycleObserver {
          @OnLifecycleEvent(Lifecycle.Event.ON_STOP)
          fun onStop() {
            _logger.log(this) { "Preview has stopped" }
            deinitUseCase(_cameraPreview)
            lifecycleOwner.lifecycle.removeObserver(this)
          }
        })
  }

  @SuppressLint("UnsafeExperimentalUsageError", "RestrictedApi")
  fun updateCameraParameters() {
    getCameraControl()?.apply {
      val control = Camera2CameraControl.from(this)
      val ext = CaptureRequestOptions.Builder()
      if (_cameraSettings.manualAF) {
        ext.setCaptureRequestOption(
          CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
        ext.setCaptureRequestOption(
          CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_CANCEL)
        ext.setCaptureRequestOption(
          CaptureRequest.LENS_FOCUS_DISTANCE, _cameraSettings.manualAFValue)
      }
      else {
        ext.setCaptureRequestOption(
          CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_AUTO)
      }

      if (_fpsLimit > 0) {
        ext.setCaptureRequestOption(
          CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range<Int>(_fpsLimit, _fpsLimit))
      }

      control.setCaptureRequestOptions(ext.build())
    }
  }
  fun getPreview(): Preview? {
    if (!initUseCase(_cameraPreview, block = true)) {
      return null
    }


    return _cameraPreview
  }

  override fun onCreate() {
    super.onCreate()
    initCameraProvider()
  }

  @SuppressLint("UnsafeExperimentalUsageError")
  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    super.onStartCommand(intent, flags, startId)
    startCameraForegroundIfPermitted()
    _fpsLimit = _cameraSettings.fpsLimit?.toIntOrNull() ?: -1
    Thread { _mjpegServer.startServer() }.start()
    _octoprintHandler.isCameraServerRunning = true
    return START_STICKY
  }

  private fun startCameraForegroundIfPermitted() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA) !=
        PackageManager.PERMISSION_GRANTED) {
      return
    }
    try {
      val channelId = "octo4a_camera_channel"
      val manager = getSystemService(NotificationManager::class.java)
      if (manager != null && manager.getNotificationChannel(channelId) == null) {
        manager.createNotificationChannel(
            NotificationChannel(
                channelId,
                getString(R.string.camera_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
      }
      val notification = NotificationCompat.Builder(this, channelId)
          .setContentTitle(getString(R.string.camera_notification_title))
          .setContentText(getString(R.string.camera_notification_text))
          .setSmallIcon(R.drawable.ic_videocam_24px)
          .setOngoing(true)
          .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
          .setSilent(true)
          .build()
      ServiceCompat.startForeground(
          this,
          CAMERA_NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
      )
    } catch (e: Exception) {
      _logger.log(this) { "Unable to promote CameraService to foreground: $e" }
    }
  }

  private fun initCameraProvider() {
    val isMainThread = Looper.getMainLooper().thread == Thread.currentThread()
    assert(isMainThread)
    if (_cameraProcessProvider != null) {
      return
    }

    if (!checkForCamera()) {
      return
    }

    val providerFuture = ProcessCameraProvider.getInstance(applicationContext)
    providerFuture.addListener(
        {
          try {
            _cameraProcessProvider = providerFuture.get()
            _cameraProcessProvider?.unbindAll()
            _logger.log(this) { "Camera initialized" }
          } catch (e: Exception) {
            _logger.log(this) { "Failed to bind to camera: $e" }
          } finally {
            _cameraProviderLock.withLock {
              _cameraProviderReady.signalAll()
            }
          }
        },
        ContextCompat.getMainExecutor(applicationContext))
  }

  private fun ensureCameraProviderReady(block: Boolean): Boolean {
    if (_cameraProcessProvider != null) return true
    val isMainThread = Looper.getMainLooper().thread == Thread.currentThread()
    if (isMainThread) {
      initCameraProvider()
      return _cameraProcessProvider != null
    }
    Handler(Looper.getMainLooper()).post { initCameraProvider() }
    if (!block) return _cameraProcessProvider != null
    val deadline = System.currentTimeMillis() + 3000L
    _cameraProviderLock.withLock {
      while (_cameraProcessProvider == null) {
        val remaining = deadline - System.currentTimeMillis()
        if (remaining <= 0) break
        try {
          _cameraProviderReady.await(remaining, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
          Thread.currentThread().interrupt()
          break
        }
      }
    }
    return _cameraProcessProvider != null
  }

  @AnyThread
  private fun initUseCase(useCase: UseCase, block: Boolean = false): Boolean {
    if (!ensureCameraProviderReady(block)) {
      _logger.log(this) { "Can't init use case $useCase, camera not initialized!" }
      return false
    }
    var waitForInitNeeded = false
    var initState: CompletableInitState
    synchronized(_cameraBoundUseCases) {
      if (!_cameraBoundUseCases.contains(useCase)) {
        _cameraBoundUseCases[useCase] = CompletableInitState(InitState.NOT_INITIALIZED)
      }
      initState = _cameraBoundUseCases[useCase]!!
    }
    _logger.log(this) { "Entering initUseCase: [$useCase]  [$initState]" }
    synchronized(initState) {
      if (initState.state == InitState.UNINITIALIZING) {
        initState.unbindTimer.cancel()
        initState.setState(InitState.INITIALIZED)
      }
      if (initState.state == InitState.INITIALIZED) {
        initState.refcnt += 1
        return true
      }
      if (initState.state == InitState.INITIALIZING && block) {
        waitForInitNeeded = true
      }
      if (initState.state == InitState.NOT_INITIALIZED || initState.state == InitState.FAILED) {
        initState.waitEvent.reset()
        initState.setState(InitState.INITIALIZING)
      }
    }
    if (waitForInitNeeded) {
      initState.waitEvent.wait()
    }
    if (initState.state != InitState.INITIALIZING) {
      return (initState.state == InitState.INITIALIZED)
    }

    @SuppressLint("UnsafeExperimentalUsageError", "RestrictedApi")
    fun bindCamera() {
      _logger.log(this) { "bind camera called" }
      var camera: Camera?
      try {
        camera = try {
          _cameraProcessProvider?.bindToLifecycle(this, _cameraSelector, useCase)
        } catch (e: IllegalArgumentException) {
          if (unbindIdleUseCases(exclude = useCase)) {
            _cameraProcessProvider?.bindToLifecycle(this, _cameraSelector, useCase)
          } else {
            throw e
          }
        }

        synchronized(initState) {
          initState.refcnt += 1
          initState.cameraControl = camera?.cameraControl
          initState.setState(InitState.INITIALIZED)
          initState.minFocalLength = null
          updateCameraParameters()

          try {
            val cameraInfo = camera?.cameraInfo!!
            val camChars = Camera2CameraInfo.extractCameraCharacteristics(cameraInfo)
            val minFocus = camChars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
            _logger.log(this) { "Min camera length focus $minFocus" }
            initState.minFocalLength = minFocus!!
          } catch (e: Exception) {
            _logger.log(this) { "Failed to get min focus length: $e" }
          }
        }
      } catch (e: Exception) {
        initState.setState(InitState.FAILED)
        _logger.log(this) { "Failed to bind camera: $e" }
      } finally {
        initState.waitEvent.set()
      }
    }

    val handler = Handler(Looper.getMainLooper())
    if (block) {
      val isMainThread = Looper.getMainLooper().thread == Thread.currentThread()
      if (isMainThread) {
        bindCamera()
      } else {
        /* Block while main loop binds */
        handler.post { bindCamera() }
        initState.waitEvent.wait()
      }
    } else {
      handler.post { bindCamera() }
    }
    return (initState.state == InitState.INITIALIZED ||
        (!block && initState.state == InitState.INITIALIZING))
  }

  private fun unbindIdleUseCases(exclude: UseCase): Boolean {
    val entries = synchronized(_cameraBoundUseCases) {
      _cameraBoundUseCases.entries.filter { it.key !== exclude }.map { it.key to it.value }
    }
    var unboundAny = false
    for ((otherUseCase, otherState) in entries) {
      synchronized(otherState) {
        if (otherState.state == InitState.UNINITIALIZING && otherState.refcnt == 0) {
          otherState.unbindTimer.cancel()
          _cameraProcessProvider?.unbind(otherUseCase)
          otherState.cameraControl = null
          otherState.setState(InitState.NOT_INITIALIZED)
          otherState.waitEvent.reset()
          unboundAny = true
          _logger.log(this) {
            "Immediately unbound idle use case $otherUseCase to free camera surfaces"
          }
        }
      }
    }
    return unboundAny
  }

  private fun deinitUseCase(useCase: UseCase) {
    var initState: CompletableInitState
    synchronized(_cameraBoundUseCases) {
      if (!_cameraBoundUseCases.contains(useCase)) {
        _cameraBoundUseCases[useCase] = CompletableInitState(InitState.NOT_INITIALIZED)
      }

      initState = _cameraBoundUseCases[useCase]!!
      if (initState.refcnt == 0) return
    }
    synchronized(initState) {
      _logger.log(this) { "Entering deinitUseCase [$useCase] : [$initState]" }
      assert(initState.refcnt > 0)
      initState.refcnt -= 1
      if (initState.refcnt == 0) {
        initState.setState(InitState.UNINITIALIZING)
        initState.unbindTimer.start(
            initState.unbindDelayMs
        ) {
          synchronized(initState) {
            if (initState.state == InitState.UNINITIALIZING) {
              _cameraProcessProvider?.unbind(useCase)
              initState.cameraControl = null
              initState.setState(InitState.NOT_INITIALIZED)
              initState.waitEvent.reset()

              _logger.log(this) {
                "Unbound use case $useCase after unreferenced for ${initState.unbindDelayMs} ms"
              }
            }
          }
        }
      }
    }
  }

  private fun checkForCamera(): Boolean {
    if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CAMERA) !=
        PackageManager.PERMISSION_GRANTED) {
      return false
    }
    // ensure that the cameras are enumerated synchronously before checking availability
    val cameras = _cameraEnumerationRepository.enumerateCameras()
    // check if the device has any cameras at all
    // some TV boxes have no cameras at all, and it causes cameraSelector to throw an exception
    return cameras.isNotEmpty()
  }
}
