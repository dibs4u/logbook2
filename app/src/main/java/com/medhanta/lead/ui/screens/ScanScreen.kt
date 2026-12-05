package com.medhanta.lead.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.medhanta.lead.AppViewModel
import com.medhanta.lead.data.Repo
import com.medhanta.lead.ui.components.BrandHeader
import com.medhanta.lead.ui.theme.Muted
import java.util.concurrent.Executors

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
fun ScanScreen(vm: AppViewModel, onResolved: (Long) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var message by remember { mutableStateOf<String?>(null) }
    var handled by remember { mutableStateOf(false) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        if (vm.list.value.equipment.isEmpty()) vm.loadAll()
        if (!granted) permLauncher.launch(Manifest.permission.CAMERA)
    }

    Scaffold(topBar = { BrandHeader(title = "Scan equipment QR", onBack = onBack) }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
            if (!granted) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                    Text("Camera permission is needed to scan QR codes.", textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { c ->
                        val previewView = PreviewView(c)
                        val providerFuture = ProcessCameraProvider.getInstance(c)
                        providerFuture.addListener({
                            val provider = providerFuture.get()
                            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                            val scanner = BarcodeScanning.getClient()
                            val analysis = ImageAnalysis.Builder()
                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                            analysis.setAnalyzer(Executors.newSingleThreadExecutor()) { proxy ->
                                val img = proxy.image
                                if (img == null || handled) { proxy.close(); return@setAnalyzer }
                                val input = InputImage.fromMediaImage(img, proxy.imageInfo.rotationDegrees)
                                scanner.process(input)
                                    .addOnSuccessListener { codes ->
                                        val raw = codes.firstOrNull { it.format == Barcode.FORMAT_QR_CODE || it.rawValue != null }?.rawValue
                                        if (raw != null && !handled) {
                                            val eq = Repo.resolveQr(raw, vm.list.value.equipment)
                                            if (eq != null) {
                                                handled = true
                                                previewView.post { vm.select(eq); onResolved(eq.id) }
                                            } else {
                                                previewView.post { message = "Scanned code didn't match any equipment." }
                                            }
                                        }
                                    }
                                    .addOnCompleteListener { proxy.close() }
                            }
                            provider.unbindAll()
                            provider.bindToLifecycle(lifecycle, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                        }, ContextCompat.getMainExecutor(c))
                        previewView
                    }
                )
                Column(Modifier.align(Alignment.BottomCenter).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f), shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)) {
                        Text(
                            message ?: "Point the camera at the equipment's QR label",
                            color = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.padding(12.dp), textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
