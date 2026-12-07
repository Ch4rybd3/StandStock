package fr.standstock.ui.screens

import android.hardware.Camera
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraFront
import androidx.compose.material.icons.outlined.CameraRear
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.zxing.BarcodeFormat
import com.google.zxing.ResultPoint
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory
import fr.standstock.data.Money
import fr.standstock.ui.AppViewModel
import fr.standstock.ui.ScanFeedback
import fr.standstock.ui.theme.StockOk
import fr.standstock.ui.theme.StockOut

/**
 * Scan en continu : on présente les étiquettes une par une devant la caméra,
 * chaque QR reconnu ajoute l'article au panier (bip + message).
 */
@Composable
fun ScannerDialog(vm: AppViewModel, onClose: () -> Unit) {
    val cart by vm.cart.collectAsState()
    val discount by vm.discount.collectAsState()
    var front by remember { mutableStateOf(vm.scannerFrontCamera) }
    val history = remember { mutableStateListOf<ScanFeedback>() }
    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tone?.release() } }

    // Anti-rebond : un même code n'est pris en compte qu'une fois toutes les 1,5 s
    var lastCode by remember { mutableStateOf("") }
    var lastAt by remember { mutableStateOf(0L) }

    val onCode: (String) -> Unit = remember {
        handler@{ code: String ->
        val now = System.currentTimeMillis()
        if (code == lastCode && now - lastAt < 1500) return@handler
        lastCode = code; lastAt = now
        val fb = vm.handleScan(code)
        history.add(0, fb)
        if (history.size > 30) history.removeAt(history.lastIndex)
        tone?.startTone(if (fb.ok) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_NACK, if (fb.ok) 120 else 300)
        Unit
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth > maxHeight
                val camera = @Composable { m: Modifier ->
                    Box(m.clip(MaterialTheme.shapes.extraLarge).background(Color.Black)) {
                        key(front) { CameraScanner(front) { onCode(it) } }
                        // cadre de visée
                        Box(
                            Modifier.align(Alignment.Center).size(220.dp)
                                .border(3.dp, Color.White.copy(alpha = 0.85f), MaterialTheme.shapes.large)
                        )
                        FilledTonalButton(
                            onClick = { front = !front; vm.scannerFrontCamera = front },
                            modifier = Modifier.align(Alignment.TopEnd).padding(12.dp),
                        ) {
                            Icon(if (front) Icons.Outlined.CameraRear else Icons.Outlined.CameraFront, null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (front) "Caméra arrière" else "Caméra avant")
                        }
                    }
                }
                val panel = @Composable { m: Modifier ->
                    Column(m.padding(20.dp)) {
                        Text("Scanner", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Présente les étiquettes QR une par une devant la caméra.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(history) { fb -> FeedbackRow(fb) }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "${cart.sumOf { it.qty }} article(s)", Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                Money.fmt((cart.sumOf { it.lineTotal } - discount).coerceAtLeast(0)),
                                style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClose, Modifier.fillMaxWidth().height(60.dp), shape = MaterialTheme.shapes.large) {
                            Text("Terminé — voir le panier")
                        }
                    }
                }
                if (wide) Row(Modifier.fillMaxSize().padding(16.dp)) {
                    camera(Modifier.weight(1.4f).fillMaxHeight())
                    panel(Modifier.weight(1f).fillMaxHeight())
                } else Column(Modifier.fillMaxSize().padding(16.dp)) {
                    camera(Modifier.fillMaxWidth().weight(1f))
                    panel(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FeedbackRow(fb: ScanFeedback) {
    val color = if (fb.ok) StockOk else StockOut
    Surface(shape = MaterialTheme.shapes.medium, color = color.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (fb.ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = color)
            Spacer(Modifier.width(8.dp))
            Text(fb.message, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Vue caméra ZXing en décodage continu, liée au cycle de vie de l'écran. */
@Composable
private fun CameraScanner(front: Boolean, onCode: (String) -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val callback by rememberUpdatedState(onCode)
    var view by remember { mutableStateOf<DecoratedBarcodeView?>(null) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            DecoratedBarcodeView(ctx).apply {
                barcodeView.decoderFactory = DefaultDecoderFactory(
                    listOf(BarcodeFormat.QR_CODE, BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.CODE_128, BarcodeFormat.UPC_A)
                )
                barcodeView.cameraSettings = barcodeView.cameraSettings.apply {
                    requestedCameraId = cameraId(front)
                    isAutoFocusEnabled = true
                    isContinuousFocusEnabled = true
                }
                setStatusText("")
                decodeContinuous(object : BarcodeCallback {
                    override fun barcodeResult(result: BarcodeResult) { result.text?.let { callback(it) } }
                    override fun possibleResultPoints(resultPoints: MutableList<ResultPoint>) {}
                })
                resume()
                view = this
            }
        },
        onRelease = { it.pause() },
    )

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> view?.resume()
                Lifecycle.Event.ON_PAUSE -> view?.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
}

@Suppress("DEPRECATION")
private fun cameraId(front: Boolean): Int {
    val wanted = if (front) Camera.CameraInfo.CAMERA_FACING_FRONT else Camera.CameraInfo.CAMERA_FACING_BACK
    val info = Camera.CameraInfo()
    for (i in 0 until Camera.getNumberOfCameras()) {
        Camera.getCameraInfo(i, info)
        if (info.facing == wanted) return i
    }
    return -1 // laisse ZXing choisir
}
