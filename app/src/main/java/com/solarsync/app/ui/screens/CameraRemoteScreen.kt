package com.solarsync.app.ui.screens

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.concurrent.futures.await
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.solarsync.app.ui.components.ScreenHeader
import com.solarsync.app.ui.theme.SolarOrange
import com.solarsync.app.viewmodel.CameraRemoteViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Permissions the camera and the photo save need on this Android version. */
private fun cameraPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
        // Android 9 and older need storage permission to add the photo to the gallery.
        arrayOf(Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE)
    } else {
        arrayOf(Manifest.permission.CAMERA)
    }

private fun hasCameraPermissions(context: Context, permissions: Array<String>): Boolean =
    permissions.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

/**
 * Camera remote (0x0E 0x02 from the watch). The preview stays open while the screen is visible; the
 * watch's shutter button or the button below takes one photo, saved to Pictures/SolarSync.
 */
@Composable
fun CameraRemoteScreen(
    onBack: () -> Unit,
    viewModel: CameraRemoteViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissions = remember { cameraPermissions() }
    var granted by remember { mutableStateOf(hasCameraPermissions(context, permissions)) }
    var message by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }
    val executor = remember { ContextCompat.getMainExecutor(context) }
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        granted = result.values.all { it }
        if (!granted) message = "The camera needs your permission before it can take a photo."
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(permissions)
    }

    val takePhoto: () -> Unit = {
        if (granted && !capturing) {
            capturing = true
            message = null
            val name = "SolarSync_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SolarSync")
                }
            }
            val options = ImageCapture.OutputFileOptions
                .Builder(context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                .build()
            imageCapture.takePicture(options, executor, object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    capturing = false
                    message = "Photo saved in Pictures/SolarSync."
                }

                override fun onError(exception: ImageCaptureException) {
                    capturing = false
                    message = "No photo: ${exception.message}"
                }
            })
        }
    }
    // The watch press is collected once; rememberUpdatedState keeps the newest takePhoto lambda.
    val latestTakePhoto by rememberUpdatedState(takePhoto)
    LaunchedEffect(Unit) {
        viewModel.shutterRequests.collect { latestTakePhoto() }
    }

    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        try {
            val provider = ProcessCameraProvider.getInstance(context).await()
            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
        } catch (e: Exception) {
            message = "The camera did not start: ${e.message}"
        }
    }

    CameraRemoteContent(
        granted = granted,
        message = message,
        capturing = capturing,
        onTakePhoto = { latestTakePhoto() },
        onBack = onBack,
        preview = { AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize()) }
    )
}

/** The camera screen without the camera itself, so previews and tests can draw it. */
@Composable
fun CameraRemoteContent(
    granted: Boolean,
    message: String?,
    capturing: Boolean,
    onTakePhoto: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit = {}
) {
    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(
            title = "Camera remote",
            subtitle = "The watch shutter takes a photo while this screen is open",
            accent = SolarOrange,
            onBack = onBack
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
        ) {
            if (granted) {
                preview()
            } else {
                Text(
                    "Allow camera access to use the remote.",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                )
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                message?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(12.dp))
                }
                Button(
                    onClick = onTakePhoto,
                    enabled = granted && !capturing,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(if (capturing) "Taking photo..." else "Take photo")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Photos are saved to Pictures/SolarSync.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
