package com.suprastudios.geostamp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.graphics.PorterDuff
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.Surface
import android.view.ScaleGestureDetector
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.effects.OverlayEffect
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.ExperimentalPersistentRecording
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.suprastudios.geostamp.camera.LensDiscovery
import com.suprastudios.geostamp.location.OfflineLocationController
import com.suprastudios.geostamp.model.CaptureMode
import com.suprastudios.geostamp.model.CoordSourceMode
import com.suprastudios.geostamp.model.LensOption
import com.suprastudios.geostamp.model.PrefsStore
import com.suprastudios.geostamp.security.ShieldBridge
import com.suprastudios.geostamp.storage.MediaStorageManager
import com.suprastudios.geostamp.ui.ImportPhotoStudio
import com.suprastudios.geostamp.ui.LiveStampPill
import com.suprastudios.geostamp.ui.MetadataEditorSheet
import com.suprastudios.geostamp.ui.StampSettingsSheet
import com.suprastudios.geostamp.ui.WelcomeOverlay
import com.suprastudios.geostamp.watermark.StampRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private val volumeShutterRef = AtomicReference<(() -> Unit)?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (ShieldBridge.isTampered()) {
            finishAffinity()
            return
        }

        setContent {
            GeoStampApp(onBindVolumeShutter = { action -> volumeShutterRef.set(action) })
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val action = volumeShutterRef.get()
            if (action != null) {
                if (event == null || event.repeatCount == 0) {
                    action.invoke()
                }
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}

@OptIn(ExperimentalPersistentRecording::class, ExperimentalCamera2Interop::class)
@SuppressLint("MissingPermission", "ClickableViewAccessibility")
@Composable
private fun GeoStampApp(
    onBindVolumeShutter: ((() -> Unit)?) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = remember { PrefsStore(context) }

    var showWelcome by remember { mutableStateOf(true) }
    var captureMode by remember { mutableStateOf(CaptureMode.PHOTO) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var micEnabled by remember { mutableStateOf(true) }
    var metadata by remember { mutableStateOf(prefs.loadInitialMetadata()) }
    var recentPlaces by remember { mutableStateOf(prefs.getRecentPlaces()) }
    var rollDegrees by remember { mutableFloatStateOf(0f) }

    var showEditorSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var importedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }

    // 1. Single Photo Import Picker (WYSIWYG Studio)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) importedPhotoUri = uri
    }

    // 2. Batch Multi-Photo Import Picker (Up to 30 photos stamped in 1 go)
    val batchImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(30)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val snap = metadata
            Toast.makeText(context, "Stamping ${uris.size} photos...", Toast.LENGTH_SHORT).show()
            scope.launch(Dispatchers.IO) {
                var savedCount = 0
                uris.forEachIndexed { idx, u ->
                    if (MediaStorageManager.saveStampedImportedPhoto(context, u, snap, batchIndex = idx + 1) != null) {
                        savedCount++
                    }
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Saved $savedCount/${uris.size} GPS-tagged photos", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // 3. Offline A4 PDF Site Report Picker (Up to 20 photos -> Downloads/GeoStamp)
    val pdfReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val snap = metadata
            Toast.makeText(context, "Generating offline A4 PDF report...", Toast.LENGTH_SHORT).show()
            scope.launch(Dispatchers.IO) {
                val pdfUri = MediaStorageManager.exportOfflinePdfReport(context, uris, snap)
                withContext(Dispatchers.Main) {
                    if (pdfUri != null) {
                        Toast.makeText(context, "PDF Report saved to Downloads/GeoStamp", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "Failed to create PDF report", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true || hasCameraPermission
        hasLocationPermission = (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) || hasLocationPermission
        hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO] == true || hasAudioPermission
    }

    // Request runtime permissions AFTER the welcome animation finishes so it plays unobstructed
    LaunchedEffect(showWelcome) {
        if (!showWelcome) {
            val needed = mutableListOf<String>()
            if (!hasCameraPermission) needed.add(Manifest.permission.CAMERA)
            if (!hasLocationPermission) {
                needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
                needed.add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (!hasAudioPermission) needed.add(Manifest.permission.RECORD_AUDIO)
            if (needed.isNotEmpty()) permLauncher.launch(needed.toTypedArray())
        }
    }

    var clockTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(metadata.useCustomTime) {
        while (!metadata.useCustomTime) {
            clockTick = System.currentTimeMillis()
            delay(1000L)
        }
    }

    LaunchedEffect(focusTapOffset) {
        if (focusTapOffset != null) {
            delay(900L)
            focusTapOffset = null
        }
    }

    val liveMetaRef = remember { AtomicReference(metadata) }
    LaunchedEffect(metadata, clockTick) {
        liveMetaRef.set(metadata)
    }

    val locationController = remember {
        OfflineLocationController(
            context = context,
            onLocationUpdate = { loc ->
                prefs.saveLastFix(loc.latitude, loc.longitude)
                if (liveMetaRef.get().sourceMode == CoordSourceMode.LIVE) {
                    metadata = metadata.copy(
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        hasFix = true,
                        altitudeMeters = if (loc.hasAltitude()) loc.altitude else metadata.altitudeMeters,
                        accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else metadata.accuracyMeters
                    )
                }
            },
            onBearingUpdate = { deg ->
                metadata = metadata.copy(bearingDegrees = deg)
            },
            onRollUpdate = { roll ->
                rollDegrees = roll
            }
        )
    }

    DisposableEffect(hasLocationPermission) {
        locationController.start(hasLocationPermission)
        onDispose { locationController.stop() }
    }


    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }
    var rearLenses by remember { mutableStateOf(listOf(LensOption("back_1x", "1×", false, 1.0f))) }
    var hasFrontCamera by remember { mutableStateOf(false) }
    var isFrontSelected by remember { mutableStateOf(false) }
    var selectedRearLens by remember { mutableStateOf(LensOption("back_1x", "1×", false, 1.0f)) }

    var deviceRotation by remember { mutableIntStateOf(Surface.ROTATION_0) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }

    // Real-time physical screen orientation listener (portrait / landscape / reverse-landscape)
    // Keeps CameraX Photo & Video output orientation + GPS stamp 100% upright when tilted sideways
    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val nextRot = when (orientation) {
                    in 45..134 -> Surface.ROTATION_270
                    in 135..224 -> Surface.ROTATION_180
                    in 225..314 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                if (nextRot != deviceRotation) {
                    deviceRotation = nextRot
                    imageCapture?.targetRotation = nextRot
                    videoCapture?.targetRotation = nextRot
                }
            }
        }
        if (listener.canDetectOrientation()) listener.enable()
        onDispose { listener.disable() }
    }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableLongStateOf(0L) }
    var isCapturingPhoto by remember { mutableStateOf(false) }
    var lastSavedUri by remember { mutableStateOf<Uri?>(null) }
    var lastSavedMime by remember { mutableStateOf("image/*") }

    val ioExecutor = remember { Executors.newSingleThreadExecutor() }
    val overlayThread = remember { HandlerThread("GeoStampOverlay").apply { start() } }
    val overlayHandler = remember { Handler(overlayThread.looper) }
    var overlayEffectRef by remember { mutableStateOf<OverlayEffect?>(null) }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(activeCamera) {
        val cam = activeCamera
        val scaleDetector = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val state = cam?.cameraInfo?.zoomState?.value ?: return false
                    val next = (state.zoomRatio * detector.scaleFactor).coerceIn(state.minZoomRatio, state.maxZoomRatio)
                    cam.cameraControl.setZoomRatio(next)
                    return true
                }
            }
        )
        previewView.setOnTouchListener { view, event ->
            scaleDetector.onTouchEvent(event)
            if (event.action == MotionEvent.ACTION_UP && !scaleDetector.isInProgress && cam != null) {
                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                    .setAutoCancelDuration(3, TimeUnit.SECONDS)
                    .build()
                cam.cameraControl.startFocusAndMetering(action)
                focusTapOffset = Offset(event.x, event.y)
                view.performClick()
            }
            true
        }
    }

    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = runCatching { future.get() }.getOrNull() ?: return@addListener
            cameraProvider = provider
            val discovered = LensDiscovery.discoverLenses(provider)
            if (discovered.isNotEmpty()) {
                rearLenses = discovered
                selectedRearLens = discovered.firstOrNull { it.label == "1×" } ?: discovered.first()
            }
            hasFrontCamera = LensDiscovery.hasFrontCamera(provider)
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            onBindVolumeShutter(null)
            runCatching { activeRecording?.stop() }
            runCatching { cameraProvider?.unbindAll() }
            runCatching { overlayEffectRef?.close() }
            overlayEffectRef = null
            overlayThread.quitSafely()
            ioExecutor.shutdown()
        }
    }

    val activeLensOption = if (isFrontSelected) {
        LensOption("front", "Selfie", isFront = true, zoomRatio = 1.0f)
    } else {
        selectedRearLens
    }

    LaunchedEffect(
        cameraProvider,
        hasCameraPermission,
        captureMode,
        isFrontSelected,
        selectedRearLens.physicalCameraId,
        metadata.antibanding50Hz
    ) {
        val provider = cameraProvider ?: return@LaunchedEffect
        if (!hasCameraPermission) return@LaunchedEffect

        val antibandMode = if (metadata.antibanding50Hz) {
            CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_50HZ
        } else {
            CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
        }

        val previewBuilder = Preview.Builder()
        Camera2Interop.Extender(previewBuilder)
            .setCaptureRequestOption(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, antibandMode)
        val preview = previewBuilder.build().also {
            it.surfaceProvider = previewView.surfaceProvider
        }

        val camSelector = LensDiscovery.buildSelector(activeLensOption)

        if (captureMode == CaptureMode.PHOTO) {
            runCatching { overlayEffectRef?.close() }
            overlayEffectRef = null

            val resSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()
            val imgBuilder = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setJpegQuality(100)
                .setResolutionSelector(resSelector)
                .setFlashMode(flashMode)
                .setTargetRotation(deviceRotation)
            Camera2Interop.Extender(imgBuilder)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, antibandMode)
            val imgCap = imgBuilder.build()
            imageCapture = imgCap

            val groupBuilder = UseCaseGroup.Builder()
                .addUseCase(preview)
                .addUseCase(imgCap)
            previewView.viewPort?.let { groupBuilder.setViewPort(it) }

            try {
                provider.unbindAll()
                val cam = provider.bindToLifecycle(lifecycleOwner, camSelector, groupBuilder.build())
                activeCamera = cam
                if (!isFrontSelected && selectedRearLens.physicalCameraId == null) {
                    cam.cameraControl.setZoomRatio(selectedRearLens.zoomRatio)
                }
            } catch (_: Throwable) {
                runCatching {
                    provider.unbindAll()
                    val fallback = if (isFrontSelected) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    val cam = provider.bindToLifecycle(lifecycleOwner, fallback, preview, imgCap)
                    activeCamera = cam
                    if (!isFrontSelected) cam.cameraControl.setZoomRatio(selectedRearLens.zoomRatio)
                }
            }
        } else {
            val vidCap = videoCapture ?: run {
                val selector = QualitySelector.fromOrderedList(
                    listOf(Quality.FHD, Quality.HD, Quality.SD),
                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                )
                val recorder = Recorder.Builder()
                    .setQualitySelector(selector)
                    .build()
                VideoCapture.withOutput(recorder).apply { targetRotation = deviceRotation }
            }
            videoCapture = vidCap

            runCatching { overlayEffectRef?.close() }
            val effect = OverlayEffect(
                CameraEffect.VIDEO_CAPTURE,
                0,
                overlayHandler
            ) { /* handled safely */ }.apply {
                setOnDrawListener { frame ->
                    val canvas = frame.overlayCanvas
                    canvas.drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    val snap = liveMetaRef.get()
                    StampRenderer.drawStamp(canvas, canvas.width, canvas.height, snap)
                    true
                }
            }
            overlayEffectRef = effect

            val groupBuilder = UseCaseGroup.Builder()
                .addUseCase(preview)
                .addUseCase(vidCap)
                .addEffect(effect)
            previewView.viewPort?.let { groupBuilder.setViewPort(it) }

            try {
                provider.unbindAll()
                val cam = provider.bindToLifecycle(lifecycleOwner, camSelector, groupBuilder.build())
                activeCamera = cam
                if (!isFrontSelected && selectedRearLens.physicalCameraId == null) {
                    cam.cameraControl.setZoomRatio(selectedRearLens.zoomRatio)
                }
            } catch (_: Throwable) {
                runCatching {
                    provider.unbindAll()
                    val fallback = if (isFrontSelected) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    val fallbackGroup = UseCaseGroup.Builder()
                        .addUseCase(preview)
                        .addUseCase(vidCap)
                        .addEffect(effect)
                        .build()
                    val cam = provider.bindToLifecycle(lifecycleOwner, fallback, fallbackGroup)
                    activeCamera = cam
                    if (!isFrontSelected) cam.cameraControl.setZoomRatio(selectedRearLens.zoomRatio)
                }
            }
        }
    }

    LaunchedEffect(selectedRearLens.zoomRatio, isFrontSelected) {
        if (!isFrontSelected && selectedRearLens.physicalCameraId == null) {
            activeCamera?.cameraControl?.setZoomRatio(selectedRearLens.zoomRatio)
        }
    }

    LaunchedEffect(flashMode) {
        imageCapture?.flashMode = flashMode
        if (isRecording) {
            activeCamera?.cameraControl?.enableTorch(flashMode == ImageCapture.FLASH_MODE_ON)
        }
    }

    val triggerShutter: () -> Unit = {
        if (captureMode == CaptureMode.PHOTO) {
            val cap = imageCapture
            if (cap != null && !isCapturingPhoto) {
                isCapturingPhoto = true
                val snapMeta = metadata
                cap.takePicture(
                    ioExecutor,
                    object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val bytes = try {
                                val buf = image.planes[0].buffer
                                ByteArray(buf.remaining()).also { buf.get(it) }
                            } finally {
                                image.close()
                            }
                            val saved = MediaStorageManager.saveStampedPhoto(context, bytes, snapMeta)
                            ContextCompat.getMainExecutor(context).execute {
                                isCapturingPhoto = false
                                if (saved != null) {
                                    lastSavedUri = saved.uri
                                    lastSavedMime = if (snapMeta.losslessPng && snapMeta.targetSizeKb == null) "image/png" else "image/jpeg"
                                    Toast.makeText(context, "GPS-tagged photo saved (${saved.sizeKb} KB)", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Failed to save photo", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }

                        override fun onError(exception: ImageCaptureException) {
                            ContextCompat.getMainExecutor(context).execute {
                                isCapturingPhoto = false
                                Toast.makeText(context, "Capture error", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }
        } else {
            if (isRecording) {
                activeRecording?.stop()
                activeRecording = null
                activeCamera?.cameraControl?.enableTorch(false)
            } else {
                val vidCap = videoCapture
                if (vidCap != null) {
                    val snapMeta = metadata
                    val outputOptions = MediaStoreOutputOptions.Builder(
                        context.contentResolver,
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    )
                        .setContentValues(MediaStorageManager.buildVideoContentValues(snapMeta.effectiveTimestampMs()))
                        .apply {
                            MediaStorageManager.buildLocationForMetadata(snapMeta)?.let { setLocation(it) }
                        }
                        .build()

                    var pending = vidCap.output.prepareRecording(context, outputOptions)
                        .asPersistentRecording()
                    if (hasAudioPermission && micEnabled) {
                        pending = pending.withAudioEnabled()
                    }
                    if (flashMode == ImageCapture.FLASH_MODE_ON) {
                        activeCamera?.cameraControl?.enableTorch(true)
                    }

                    activeRecording = pending.start(ContextCompat.getMainExecutor(context)) { event ->
                        when (event) {
                            is VideoRecordEvent.Start -> {
                                isRecording = true
                                isPaused = false
                                recordingSeconds = 0L
                            }
                            is VideoRecordEvent.Pause -> isPaused = true
                            is VideoRecordEvent.Resume -> isPaused = false
                            is VideoRecordEvent.Status -> {
                                recordingSeconds = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                            }
                            is VideoRecordEvent.Finalize -> {
                                isRecording = false
                                isPaused = false
                                activeRecording = null
                                activeCamera?.cameraControl?.enableTorch(false)
                                if (!event.hasError()) {
                                    lastSavedUri = event.outputResults.outputUri
                                    lastSavedMime = "video/mp4"
                                    Toast.makeText(context, "GPS-tagged video saved", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Video recording error", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Bind hardware Volume Up/Down shutter only when viewfinder is unobstructed
    LaunchedEffect(showEditorSheet, showSettingsSheet, importedPhotoUri, showWelcome, captureMode, isRecording, isCapturingPhoto, metadata) {
        val unobstructed = !showEditorSheet && !showSettingsSheet && importedPhotoUri == null && !showWelcome
        onBindVolumeShutter(if (unobstructed) triggerShutter else null)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0C0E))) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("Camera permission is required", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { permLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.RECORD_AUDIO)) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE84A27))
                ) {
                    Text("Grant Camera Access", color = Color.White)
                }
            }
        }

        // Optional 3x3 Rule-of-Thirds Composition Grid
        if (metadata.showGrid && hasCameraPermission) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val lineColor = Color.White.copy(alpha = 0.22f)
                val sw = 1.dp.toPx()
                drawLine(lineColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), sw)
                drawLine(lineColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), sw)
                drawLine(lineColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), sw)
                drawLine(lineColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), sw)
            }
        }

        // Live Precision Horizon Spirit Level
        if (metadata.showHorizonLevel && hasCameraPermission) {
            val isLevel = abs(rollDegrees) <= 1.5f
            Canvas(
                modifier = Modifier
                    .size(110.dp, 28.dp)
                    .align(Alignment.Center)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val levelColor = if (isLevel) Color(0xFF34D399) else Color.White.copy(alpha = 0.55f)
                // Reference ticks
                drawLine(Color.White.copy(alpha = 0.35f), Offset(cx - 46f, cy), Offset(cx - 34f, cy), 2f, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.35f), Offset(cx + 34f, cy), Offset(cx + 46f, cy), 2f, StrokeCap.Round)
                rotate(degrees = -rollDegrees, pivot = Offset(cx, cy)) {
                    drawLine(levelColor, Offset(cx - 26f, cy), Offset(cx + 26f, cy), 3f, StrokeCap.Round)
                }
            }
        }

        // Animated Tap-to-Focus Reticle Ring
        focusTapOffset?.let { pt ->
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color(0xFFE84A27),
                    radius = 34.dp.toPx(),
                    center = pt,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 4.dp.toPx(),
                    center = pt
                )
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                            ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                    },
                    modifier = Modifier.clip(CircleShape).background(Color(0x99101216))
                ) {
                    Icon(
                        imageVector = when (flashMode) {
                            ImageCapture.FLASH_MODE_AUTO -> Icons.Rounded.FlashAuto
                            ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                            else -> Icons.Rounded.FlashOff
                        },
                        contentDescription = "Flash",
                        tint = if (flashMode == ImageCapture.FLASH_MODE_ON) Color(0xFFE84A27) else Color.White
                    )
                }

                if (captureMode == CaptureMode.VIDEO && !isRecording) {
                    IconButton(
                        onClick = { micEnabled = !micEnabled },
                        modifier = Modifier.clip(CircleShape).background(Color(0x99101216))
                    ) {
                        Icon(
                            imageVector = if (micEnabled) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                            contentDescription = "Toggle Mic",
                            tint = if (micEnabled) Color.White else Color(0xFFFF6B57)
                        )
                    }
                }
            }

            if (isRecording) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (isPaused) Color(0xDD4B5563) else Color(0xDDE84A27))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val mins = recordingSeconds / 60
                    val secs = recordingSeconds % 60
                    val tag = if (isPaused) "PAUSED" else "REC"
                    Text(
                        text = String.format(Locale.US, "%s  %02d:%02d", tag, mins, secs),
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xAA101216))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(20.dp))
                        .clickable { showEditorSheet = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val dotColor = when (metadata.sourceMode) {
                        CoordSourceMode.LIVE -> if (metadata.hasFix) Color(0xFF34D399) else Color(0xFFFBBF24)
                        CoordSourceMode.LOCKED -> Color(0xFF60A5FA)
                        CoordSourceMode.MANUAL -> Color(0xFFE84A27)
                    }
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                    Spacer(modifier = Modifier.width(6.dp))
                    val baseStatus = when (metadata.sourceMode) {
                        CoordSourceMode.LIVE -> if (metadata.hasFix) "LIVE GPS" else "WAITING GPS"
                        CoordSourceMode.LOCKED -> "GPS LOCKED"
                        CoordSourceMode.MANUAL -> "MANUAL"
                    }
                    val sizeTag = metadata.targetSizeKb?.let { " · ${metadata.targetSizeLabel()}" } ?: ""
                    Text(
                        text = "$baseStatus$sizeTag",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = {
                        if (!isRecording) {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    modifier = Modifier.clip(CircleShape).background(Color(0x99101216))
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Import Photo", tint = Color.White)
                }
                IconButton(
                    onClick = { showEditorSheet = true },
                    modifier = Modifier.clip(CircleShape).background(Color(0x99101216))
                ) {
                    Icon(Icons.Rounded.EditLocationAlt, contentDescription = "Edit GPS", tint = Color.White)
                }
                IconButton(
                    onClick = { showSettingsSheet = true },
                    modifier = Modifier.clip(CircleShape).background(Color(0x99101216))
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                }
            }
        }

        // Bottom Controls Stack
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            @Suppress("UNUSED_EXPRESSION")
            clockTick
            LiveStampPill(
                meta = metadata,
                onEditClick = { showEditorSheet = true }
            )

            if (!isFrontSelected && rearLenses.size > 1) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xA6101216))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rearLenses.forEach { lens ->
                        val selected = selectedRearLens.id == lens.id
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) Color(0xFFE84A27) else Color.Transparent)
                                .clickable { selectedRearLens = lens }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = lens.label,
                                color = if (selected) Color.White else Color(0xFFD0D6E0),
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xA6101216))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(CaptureMode.PHOTO to "PHOTO", CaptureMode.VIDEO to "VIDEO").forEach { (mode, label) ->
                    val active = captureMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (active) Color(0xFF232730) else Color.Transparent)
                            .clickable(enabled = !isRecording) { captureMode = mode }
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else Color(0xFF949CA9),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRecording) {
                    IconButton(
                        onClick = {
                            if (isPaused) activeRecording?.resume() else activeRecording?.pause()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xAA181B22))
                            .border(1.dp, Color(0x33FFFFFF), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (isPaused) "Resume" else "Pause",
                            tint = Color.White
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            val intent = if (lastSavedUri != null) {
                                Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(lastSavedUri, lastSavedMime)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            } else {
                                Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                            }
                            runCatching { context.startActivity(intent) }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xAA181B22))
                            .border(1.dp, Color(0x33FFFFFF), CircleShape)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Gallery", tint = Color.White)
                    }
                }

                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .border(3.5.dp, Color.White, CircleShape)
                        .padding(6.dp)
                        .clip(if (isRecording) RoundedCornerShape(10.dp) else CircleShape)
                        .background(
                            when {
                                captureMode == CaptureMode.VIDEO -> Color(0xFFE84A27)
                                isCapturingPhoto -> Color(0xFF9CA3AF)
                                else -> Color(0xFFF4F4F0)
                            }
                        )
                        .clickable { triggerShutter() }
                )

                IconButton(
                    onClick = {
                        if (hasFrontCamera) isFrontSelected = !isFrontSelected
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA181B22))
                        .border(1.dp, Color(0x33FFFFFF), CircleShape)
                ) {
                    Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch Camera", tint = Color.White)
                }
            }
        }

        if (showEditorSheet) {
            MetadataEditorSheet(
                current = metadata,
                recentPlaces = recentPlaces,
                onApply = { updated ->
                    metadata = updated
                    prefs.savePreferences(updated)
                    prefs.pushRecentPlace(updated.placeName)
                    recentPlaces = prefs.getRecentPlaces()
                },
                onDismiss = { showEditorSheet = false }
            )
        }

        if (showSettingsSheet) {
            StampSettingsSheet(
                current = metadata,
                onUpdate = { updated ->
                    metadata = updated
                    prefs.savePreferences(updated)
                },
                onBatchImportClick = {
                    batchImportLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onPdfReportClick = {
                    pdfReportLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onDismiss = { showSettingsSheet = false }
            )
        }

        importedPhotoUri?.let { uri ->
            ImportPhotoStudio(
                imageUri = uri,
                baseMetadata = metadata,
                recentPlaces = recentPlaces,
                onSaved = { savedUri, usedPlace ->
                    lastSavedUri = savedUri
                    lastSavedMime = if (metadata.losslessPng) "image/png" else "image/jpeg"
                    prefs.pushRecentPlace(usedPlace)
                    recentPlaces = prefs.getRecentPlaces()
                    importedPhotoUri = null
                },
                onClose = { importedPhotoUri = null }
            )
        }

        if (showWelcome) {
            WelcomeOverlay(onFinished = { showWelcome = false })
        }
    }
}
