package com.suprastudios.geostamp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.PorterDuff
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.OrientationEventListener
import android.view.ScaleGestureDetector
import android.view.Surface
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.EditLocationAlt
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.suprastudios.geostamp.camera.LensDiscovery
import com.suprastudios.geostamp.location.OfflineLocationController
import com.suprastudios.geostamp.location.OnlineGeoHelper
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
import kotlin.math.roundToInt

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
    val haptics = LocalHapticFeedback.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()
    val prefs = remember { PrefsStore(context) }

    var showWelcome by remember { mutableStateOf(true) }
    var captureMode by remember { mutableStateOf(CaptureMode.PHOTO) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var micEnabled by remember { mutableStateOf(true) }
    var metadata by remember { mutableStateOf(prefs.loadInitialMetadata()) }
    var recentPlaces by remember { mutableStateOf(prefs.getRecentPlaces()) }
    var rollDegrees by remember { mutableFloatStateOf(0f) }
    var isLocationServiceOn by remember { mutableStateOf(true) }
    var liveMapTile by remember { mutableStateOf<Bitmap?>(null) }
    var lastGeocodedKey by remember { mutableStateOf("") }

    var showEditorSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var importedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var focusTapOffset by remember { mutableStateOf<Offset?>(null) }
    var shutterFlashActive by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) importedPhotoUri = uri
    }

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
    var permissionDialogSettled by remember { mutableStateOf(hasCameraPermission) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true || hasCameraPermission
        hasLocationPermission = (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) || hasLocationPermission
        hasAudioPermission = grants[Manifest.permission.RECORD_AUDIO] == true || hasAudioPermission
        permissionDialogSettled = true
    }

    LaunchedEffect(showWelcome) {
        if (!showWelcome) {
            val needed = mutableListOf<String>()
            if (!hasCameraPermission) needed.add(Manifest.permission.CAMERA)
            if (!hasLocationPermission) {
                needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
                needed.add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (!hasAudioPermission) needed.add(Manifest.permission.RECORD_AUDIO)
            if (needed.isNotEmpty()) {
                permLauncher.launch(needed.toTypedArray())
            } else {
                permissionDialogSettled = true
            }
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

    LaunchedEffect(shutterFlashActive) {
        if (shutterFlashActive) {
            delay(110L)
            shutterFlashActive = false
        }
    }

    val liveMetaRef = remember { AtomicReference(metadata) }
    LaunchedEffect(metadata, clockTick) {
        liveMetaRef.set(metadata)
    }

    // Real-time optional satellite/street map tile fetch (shared with LiveStampPill, Video & Photo exports)
    val tileBucketKey = "${metadata.mapTileMode.name}_${(metadata.latitude * 4000.0).roundToInt()}_${(metadata.longitude * 4000.0).roundToInt()}_${metadata.enableOnlineMaps}"
    LaunchedEffect(tileBucketKey) {
        if (metadata.hasFix || metadata.sourceMode == CoordSourceMode.MANUAL) {
            val bmp = withContext(Dispatchers.IO) {
                OnlineGeoHelper.fetchMapTile(
                    context = context,
                    lat = metadata.latitude,
                    lon = metadata.longitude,
                    mode = metadata.mapTileMode,
                    onlineAllowed = metadata.enableOnlineMaps
                )
            }
            liveMapTile = bmp
        }
    }

    // Automatic optional reverse geocoding (populates City, State, Country + Flag & 2-line Full Address)
    val geoBucketKey = "${(metadata.latitude * 2500.0).roundToInt()}_${(metadata.longitude * 2500.0).roundToInt()}_${metadata.enableOnlineMaps}"
    LaunchedEffect(geoBucketKey, metadata.userEditedPlace) {
        if (metadata.enableOnlineMaps &&
            !metadata.userEditedPlace &&
            (metadata.hasFix || metadata.sourceMode == CoordSourceMode.MANUAL) &&
            (metadata.latitude != 0.0 || metadata.longitude != 0.0) &&
            (geoBucketKey != lastGeocodedKey || metadata.placeName.isBlank())
        ) {
            val place = withContext(Dispatchers.IO) {
                OnlineGeoHelper.reverseGeocode(context, metadata.latitude, metadata.longitude, onlineAllowed = true)
            }
            if (place != null && !liveMetaRef.get().userEditedPlace) {
                lastGeocodedKey = geoBucketKey
                metadata = metadata.copy(
                    placeName = place.title.ifBlank { metadata.placeName },
                    fullAddress = place.fullAddress.ifBlank { metadata.fullAddress }
                )
                prefs.savePreferences(metadata)
            }
        }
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
            },
            onProviderStateChange = { enabled ->
                isLocationServiceOn = enabled
            }
        )
    }

    DisposableEffect(lifecycleOwner, hasLocationPermission) {
        locationController.start(hasLocationPermission)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isLocationServiceOn = locationController.isLocationEnabled()
                if (hasLocationPermission) {
                    locationController.stop()
                    locationController.start(true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            locationController.stop()
        }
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

    // Real-time physical screen orientation listener (Portrait / Landscape / Reverse-Landscape)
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
                    locationController.displayRotation = nextRot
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
    var lastSavedThumb by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(lastSavedUri, lastSavedMime) {
        val uri = lastSavedUri
        if (uri != null && lastSavedMime.startsWith("image/")) {
            val thumb = withContext(Dispatchers.IO) {
                MediaStorageManager.loadGalleryThumbnail(context, uri, maxEdge = 160)
            }
            if (thumb != null) {
                val old = lastSavedThumb
                lastSavedThumb = thumb
                if (old != null && old !== thumb) old.recycle()
            }
        }
    }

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
            lastSavedThumb?.recycle()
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
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        if (captureMode == CaptureMode.PHOTO) {
            val cap = imageCapture
            if (cap != null && !isCapturingPhoto) {
                isCapturingPhoto = true
                shutterFlashActive = true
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
                                    val aiTag = saved.sceneLabel?.let { " · AI $it" } ?: ""
                                    Toast.makeText(context, "Saved (${saved.sizeKb} KB$aiTag)", Toast.LENGTH_SHORT).show()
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

    LaunchedEffect(showEditorSheet, showSettingsSheet, importedPhotoUri, showWelcome, captureMode, isRecording, isCapturingPhoto, metadata) {
        val unobstructed = !showEditorSheet && !showSettingsSheet && importedPhotoUri == null && !showWelcome
        onBindVolumeShutter(if (unobstructed) triggerShutter else null)
    }

    val flashOverlayAlpha by animateFloatAsState(
        targetValue = if (shutterFlashActive) 0.55f else 0f,
        animationSpec = tween(durationMillis = 100),
        label = "shutterFlash"
    )

    val openGallery: () -> Unit = {
        val intent = if (lastSavedUri != null) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(lastSavedUri, lastSavedMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        }
        runCatching { context.startActivity(intent) }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0B0C0E))) {
        if (hasCameraPermission) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
        } else if (permissionDialogSettled && !showWelcome) {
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
                val lineColor = Color.White.copy(alpha = 0.24f)
                val sw = 1.dp.toPx()
                drawLine(lineColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), sw)
                drawLine(lineColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), sw)
                drawLine(lineColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), sw)
                drawLine(lineColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), sw)
            }
        }

        // High-Contrast Precision Horizon Spirit Level (Portrait & Landscape calibrated)
        if (metadata.showHorizonLevel && hasCameraPermission) {
            val isLevel = abs(rollDegrees) <= 1.5f
            Canvas(
                modifier = Modifier
                    .size(136.dp, 34.dp)
                    .align(Alignment.Center)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val casingW = 4.5.dp.toPx()
                val barW = 2.4.dp.toPx()
                val tickInner = 34.dp.toPx()
                val tickOuter = 50.dp.toPx()
                val barHalf = 26.dp.toPx()
                val levelColor = if (isLevel) Color(0xFF34D399) else Color.White

                drawLine(Color(0x99000000), Offset(cx - tickOuter, cy), Offset(cx - tickInner, cy), casingW, StrokeCap.Round)
                drawLine(Color(0x99000000), Offset(cx + tickInner, cy), Offset(cx + tickOuter, cy), casingW, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.72f), Offset(cx - tickOuter, cy), Offset(cx - tickInner, cy), 1.8.dp.toPx(), StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.72f), Offset(cx + tickInner, cy), Offset(cx + tickOuter, cy), 1.8.dp.toPx(), StrokeCap.Round)

                rotate(degrees = -rollDegrees, pivot = Offset(cx, cy)) {
                    drawLine(Color(0xAA000000), Offset(cx - barHalf, cy), Offset(cx + barHalf, cy), casingW, StrokeCap.Round)
                    drawLine(levelColor, Offset(cx - barHalf, cy), Offset(cx + barHalf, cy), barW, StrokeCap.Round)
                }
            }
        }

        // Tap-to-Focus Reticle Ring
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

        // Shutter Visual Blink Flash
        if (flashOverlayAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashOverlayAlpha))
            )
        }

        // Top Bar (Adapts cleanly in Portrait & Landscape)
        Column(
            modifier = Modifier
                .then(if (isLandscape) Modifier.fillMaxWidth(0.76f) else Modifier.fillMaxWidth())
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .align(Alignment.TopStart),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        modifier = Modifier.clip(CircleShape).background(Color(0xA6101216))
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
                            modifier = Modifier.clip(CircleShape).background(Color(0xA6101216))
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xB4101216))
                                .border(1.dp, Color(0x36FFFFFF), RoundedCornerShape(20.dp))
                                .clickable { showEditorSheet = true }
                                .padding(horizontal = 11.dp, vertical = 6.dp),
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
                                CoordSourceMode.LOCKED -> "LOCKED"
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

                        // Instant GPS Refresh Button
                        IconButton(
                            onClick = {
                                if (!isLocationServiceOn) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                                } else {
                                    locationController.requestImmediateFix(hasLocationPermission)
                                    Toast.makeText(context, "Refreshing GPS fix...", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0xA6101216))
                        ) {
                            Icon(
                                imageVector = if (isLocationServiceOn) Icons.Rounded.MyLocation else Icons.Rounded.LocationOff,
                                contentDescription = "Refresh GPS",
                                tint = if (isLocationServiceOn) Color(0xFF34D399) else Color(0xFFFBBF24),
                                modifier = Modifier.size(18.dp)
                            )
                        }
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
                        modifier = Modifier.clip(CircleShape).background(Color(0xA6101216))
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Import Photo", tint = Color.White)
                    }
                    IconButton(
                        onClick = { showEditorSheet = true },
                        modifier = Modifier.clip(CircleShape).background(Color(0xA6101216))
                    ) {
                        Icon(Icons.Rounded.EditLocationAlt, contentDescription = "Edit GPS", tint = Color.White)
                    }
                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.clip(CircleShape).background(Color(0xA6101216))
                    ) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                    }
                }
            }

            // Clear actionable banner if device Location Service is turned OFF
            if (!isLocationServiceOn && metadata.sourceMode == CoordSourceMode.LIVE && !isRecording) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xD92B1D0E))
                        .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(14.dp))
                        .clickable {
                            runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.LocationOff, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(15.dp))
                    Text(
                        text = "Phone Location is OFF · Tap to enable GPS",
                        color = Color(0xFFFDE68A),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        @Suppress("UNUSED_EXPRESSION")
        clockTick

        if (isLandscape) {
            // LANDSCAPE LAYOUT: GPS Strip bottom-left + Studio Shutter Rail on the right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(start = 16.dp, bottom = 14.dp, end = 12.dp)
                    .widthIn(max = 440.dp)
            ) {
                LiveStampPill(
                    meta = metadata,
                    mapBitmap = liveMapTile,
                    onEditClick = { showEditorSheet = true }
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(end = 16.dp, top = 12.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                // Mode Pill (PHOTO / VIDEO)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xB4101216))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    listOf(CaptureMode.PHOTO to "PIC", CaptureMode.VIDEO to "VID").forEach { (mode, label) ->
                        val active = captureMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (active) Color(0xFF282D38) else Color.Transparent)
                                .clickable(enabled = !isRecording) { captureMode = mode }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else Color(0xFF949CA9),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Switch Camera
                IconButton(
                    onClick = { if (hasFrontCamera) isFrontSelected = !isFrontSelected },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0xB4181B22))
                        .border(1.dp, Color(0x38FFFFFF), CircleShape)
                ) {
                    Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch Camera", tint = Color.White)
                }

                // Shutter Button
                ShutterButton(
                    captureMode = captureMode,
                    isRecording = isRecording,
                    isCapturingPhoto = isCapturingPhoto,
                    onClick = triggerShutter
                )

                // Gallery Thumbnail / Pause-Resume
                GalleryOrPauseButton(
                    isRecording = isRecording,
                    isPaused = isPaused,
                    isSaving = isCapturingPhoto,
                    thumb = lastSavedThumb,
                    onPauseResume = { if (isPaused) activeRecording?.resume() else activeRecording?.pause() },
                    onOpenGallery = openGallery
                )

                // Compact Lens Switcher
                if (!isFrontSelected && rearLenses.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xB4101216))
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        rearLenses.take(4).forEach { lens ->
                            val selected = selectedRearLens.id == lens.id
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (selected) Color(0xFFE84A27) else Color.Transparent)
                                    .clickable { selectedRearLens = lens }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lens.label,
                                    color = if (selected) Color.White else Color(0xFFD0D6E0),
                                    fontSize = 10.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // PORTRAIT LAYOUT: Bottom Controls Stack
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiveStampPill(
                    meta = metadata,
                    mapBitmap = liveMapTile,
                    onEditClick = { showEditorSheet = true }
                )

                if (!isFrontSelected && rearLenses.size > 1) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xB0101216))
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
                        .background(Color(0xB0101216))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(CaptureMode.PHOTO to "PHOTO", CaptureMode.VIDEO to "VIDEO").forEach { (mode, label) ->
                        val active = captureMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) Color(0xFF282D38) else Color.Transparent)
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
                    GalleryOrPauseButton(
                        isRecording = isRecording,
                        isPaused = isPaused,
                        isSaving = isCapturingPhoto,
                        thumb = lastSavedThumb,
                        onPauseResume = { if (isPaused) activeRecording?.resume() else activeRecording?.pause() },
                        onOpenGallery = openGallery
                    )

                    ShutterButton(
                        captureMode = captureMode,
                        isRecording = isRecording,
                        isCapturingPhoto = isCapturingPhoto,
                        onClick = triggerShutter
                    )

                    IconButton(
                        onClick = { if (hasFrontCamera) isFrontSelected = !isFrontSelected },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xB4181B22))
                            .border(1.dp, Color(0x38FFFFFF), CircleShape)
                    ) {
                        Icon(Icons.Rounded.Cameraswitch, contentDescription = "Switch Camera", tint = Color.White)
                    }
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

@Composable
private fun ShutterButton(
    captureMode: CaptureMode,
    isRecording: Boolean,
    isCapturingPhoto: Boolean,
    onClick: () -> Unit
) {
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
            .clickable(onClick = onClick)
    )
}

@Composable
private fun GalleryOrPauseButton(
    isRecording: Boolean,
    isPaused: Boolean,
    isSaving: Boolean,
    thumb: Bitmap?,
    onPauseResume: () -> Unit,
    onOpenGallery: () -> Unit
) {
    if (isSaving && !isRecording) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0xB4181B22))
                .border(1.dp, Color(0x38FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                color = Color(0xFFE84A27),
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
        }
        return
    }
    if (isRecording) {
        IconButton(
            onClick = onPauseResume,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0xB4181B22))
                .border(1.dp, Color(0x38FFFFFF), CircleShape)
        ) {
            Icon(
                imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = if (isPaused) "Resume" else "Pause",
                tint = Color.White
            )
        }
    } else if (thumb != null && !thumb.isRecycled) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .border(2.dp, Color.White, CircleShape)
                .clickable(onClick = onOpenGallery)
        ) {
            Image(
                bitmap = thumb.asImageBitmap(),
                contentDescription = "Last Photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        IconButton(
            onClick = onOpenGallery,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Color(0xB4181B22))
                .border(1.dp, Color(0x38FFFFFF), CircleShape)
        ) {
            Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Gallery", tint = Color.White)
        }
    }
}
