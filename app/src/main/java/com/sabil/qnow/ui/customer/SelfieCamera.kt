package com.sabil.qnow.ui.customer

import android.graphics.Bitmap
import android.net.Uri
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sabil.qnow.ui.i18n.Text
import com.sabil.qnow.ui.theme.Space
import java.io.File

/**
 * QNow's own selfie camera: always the FRONT camera (the phone's camera app often opens the back
 * one). One big round button takes the picture, exactly as shown on screen, like a mirror.
 */
@Composable
fun SelfieCamera(onShot: (Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE // so the picture can be taken from the view
        }
    }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            provider = future.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            runCatching {
                provider?.unbindAll()
                provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { provider?.unbindAll() }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            Row(Modifier.statusBarsPadding().padding(Space.sm).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
                Text("Look at the screen and tap the circle", color = Color.White, style = MaterialTheme.typography.titleSmall)
            }
            // The shutter: a big white ring, easy to hit with a thumb.
            Box(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 32.dp)
                    .size(84.dp).clip(CircleShape).border(5.dp, Color.White, CircleShape)
                    .clickable(onClickLabel = "Take the photo") {
                        val bmp: Bitmap = previewView.bitmap ?: return@clickable
                        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                        val file = File(dir, "selfie-${System.currentTimeMillis()}.jpg")
                        runCatching { file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) } }
                            .onSuccess { onShot(Uri.fromFile(file)) }
                    },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(66.dp).clip(CircleShape).background(Color.White)) }
        }
    }
}
