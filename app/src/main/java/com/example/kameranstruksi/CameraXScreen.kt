package com.example.kameranstruksi

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

@Composable
fun CameraXScreen(onCaptured: (MediaItem) -> Unit, onExit: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCameraPermission = it }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }
    DisposableEffect(Unit) {
        onDispose { recording?.stop(); executor.shutdown() }
    }

    if (!hasCameraPermission) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Izin kamera diperlukan untuk menggunakan kamera dalam aplikasi.")
            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) { Text("Izinkan kamera") }
            TextButton(onClick = onExit) { Text("Kembali") }
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
            val view = PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE }
            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                val still = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                val recorder = Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build()
                val video = VideoCapture.withOutput(recorder)
                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, still, video)
                    imageCapture = still
                    videoCapture = video
                } catch (e: Exception) { message = "Gagal menyiapkan kamera: ${e.message}" }
            }, ContextCompat.getMainExecutor(ctx))
            view
        })
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(12.dp)) {
            TextButton(onClick = {
                if (isRecording) recording?.stop()
                recording = null
                isRecording = false
                onExit()
            }) { Text("← Kembali", color = MaterialTheme.colorScheme.onPrimary) }
            if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.onPrimary)
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = imageCapture != null && !isRecording, onClick = {
                val capturedAt = System.currentTimeMillis()
                val name = "IMG_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(capturedAt)) + ".jpg"
                val tempFile = File(context.cacheDir, "capture_${capturedAt}.jpg")
                val output = ImageCapture.OutputFileOptions.Builder(tempFile).build()
                imageCapture?.takePicture(output, executor, object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                        try {
                            val uri = savePhotoWithTimestamp(context, tempFile, name, capturedAt)
                            tempFile.delete()
                            ContextCompat.getMainExecutor(context).execute { onCaptured(MediaItem(uri, false)) }
                        } catch (e: Exception) {
                            tempFile.delete()
                            ContextCompat.getMainExecutor(context).execute { message = "Gagal memasang timestamp: ${e.message}" }
                        }
                    }
                    override fun onError(exception: ImageCaptureException) {
                        tempFile.delete()
                        ContextCompat.getMainExecutor(context).execute { message = "Foto gagal: ${exception.message}" }
                    }
                })
            }) { Text("📸 Foto") }

            Button(enabled = videoCapture != null, onClick = {
                if (isRecording) {
                    recording?.stop()
                    recording = null
                    isRecording = false
                } else {
                    val name = "VID_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".mp4"
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                        put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/Konstruksi/Belum Dipilih")
                    }
                    val output = MediaStoreOutputOptions.Builder(context.contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(values).build()
                    recording = videoCapture?.output?.prepareRecording(context, output)?.start(ContextCompat.getMainExecutor(context)) { event ->
                        when (event) {
                            is VideoRecordEvent.Start -> { isRecording = true; message = "Merekam video..." }
                            is VideoRecordEvent.Finalize -> {
                                isRecording = false
                                recording = null
                                if (!event.hasError()) {
                                    onCaptured(MediaItem(event.outputResults.outputUri, true))
                                    message = ""
                                } else message = "Video gagal disimpan: ${event.error}"
                            }
                        }
                    }
                }
            }) { Text(if (isRecording) "■ Stop" else "● Video") }
        }
    }
}


private fun savePhotoWithTimestamp(
    context: android.content.Context,
    sourceFile: File,
    displayName: String,
    capturedAt: Long
): Uri {
    val sourceBitmap = BitmapFactory.decodeFile(sourceFile.absolutePath)
        ?: throw IllegalStateException("File foto tidak dapat dibaca")

    val orientation = ExifInterface(sourceFile.absolutePath)
        .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    val rotation = when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    val uprightBitmap = if (rotation != 0f) {
        val matrix = android.graphics.Matrix().apply { postRotate(rotation) }
        Bitmap.createBitmap(sourceBitmap, 0, 0, sourceBitmap.width, sourceBitmap.height, matrix, true)
            .also { if (it !== sourceBitmap) sourceBitmap.recycle() }
    } else sourceBitmap

    val bitmap = uprightBitmap.copy(Bitmap.Config.ARGB_8888, true)
        ?: throw IllegalStateException("Gagal menyiapkan foto")
    if (bitmap !== uprightBitmap) uprightBitmap.recycle()

    val canvas = Canvas(bitmap)
    val scale = bitmap.width / 1080f
    val textSize = (bitmap.width * 0.026f).coerceIn(24f, 58f)
    val padding = textSize * 0.55f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        this.textSize = textSize
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        setShadowLayer(2f * scale, 1f * scale, 1f * scale, Color.BLACK)
    }
    val timestamp = SimpleDateFormat("dd/MM/yyyy  HH:mm:ss", Locale.getDefault()).format(Date(capturedAt))
    val textWidth = paint.measureText(timestamp)
    val boxHeight = textSize + padding * 2
    val boxWidth = textWidth + padding * 2
    val margin = (bitmap.width * 0.035f).coerceAtLeast(24f)
    val left = margin
    val top = bitmap.height - margin - boxHeight
    val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(145, 0, 0, 0) }
    canvas.drawRoundRect(RectF(left, top, left + boxWidth, top + boxHeight), padding * 0.35f, padding * 0.35f, backgroundPaint)
    canvas.drawText(timestamp, left + padding, top + padding + textSize * 0.82f, paint)

    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
        put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/Konstruksi/Belum Dipilih")
        put(MediaStore.MediaColumns.DATE_TAKEN, capturedAt)
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw IllegalStateException("Tidak dapat membuat file foto di Galeri")
    try {
        resolver.openOutputStream(uri)?.use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) {
                throw IllegalStateException("Gagal menyimpan foto JPEG")
            }
        } ?: throw IllegalStateException("Tidak dapat membuka file tujuan")
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    } finally {
        bitmap.recycle()
    }
    return uri
}
