package com.rsudkwaingga.timestampcamera

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.concurrent.futures.await
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TimestampApp() }
    }
}

enum class Screen { CAMERA, SETTINGS, ABOUT }

@Composable
fun TimestampApp() {
    MaterialTheme(colorScheme = darkColorScheme()) {
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            val ctx = LocalContext.current
            val prefs = remember { Prefs(ctx) }
            var name by remember { mutableStateOf(prefs.fullName) }
            var screen by remember { mutableStateOf(Screen.CAMERA) }
            BackHandler(enabled = screen != Screen.CAMERA) { screen = Screen.CAMERA }

            when (screen) {
                Screen.CAMERA -> PermissionGate {
                    CameraScreen(
                        name = name,
                        onSettings = { screen = Screen.SETTINGS },
                        onAbout = { screen = Screen.ABOUT }
                    )
                }
                Screen.SETTINGS -> SettingsScreen(
                    initial = name,
                    onSave = { prefs.fullName = it; name = prefs.fullName; screen = Screen.CAMERA },
                    onBack = { screen = Screen.CAMERA }
                )
                Screen.ABOUT -> AboutScreen(onBack = { screen = Screen.CAMERA })
            }
        }
    }
}

/* ---------------- Izin runtime ---------------- */

@Composable
fun PermissionGate(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val required = remember {
        buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT <= 28) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
    fun allGranted() = required.all {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }
    var granted by remember { mutableStateOf(allGranted()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = allGranted()
    }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch((required + Manifest.permission.ACCESS_COARSE_LOCATION).toTypedArray())
    }
    if (granted) {
        content()
    } else {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Izin diperlukan", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text("Aplikasi membutuhkan izin Kamera dan Lokasi (serta Penyimpanan pada Android 9 ke bawah) untuk mengambil foto ber-watermark.")
            Spacer(Modifier.height(20.dp))
            Button(onClick = {
                launcher.launch((required + Manifest.permission.ACCESS_COARSE_LOCATION).toTypedArray())
            }) { Text("Berikan Izin") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                )
            }) { Text("Buka Pengaturan Aplikasi") }
        }
    }
}

/* ---------------- Kamera ---------------- */

private fun rotate(src: Bitmap, degrees: Int): Bitmap {
    if (degrees == 0) return src
    val m = Matrix().apply { postRotate(degrees.toFloat()) }
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
}

@Composable
fun CameraScreen(name: String, onSettings: () -> Unit, onAbout: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val previewView = remember { PreviewView(ctx) }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    val locHelper = remember { LocationHelper(ctx) }
    var lens by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var busy by remember { mutableStateOf(false) }
    var liveLoc by remember { mutableStateOf<Location?>(null) }

    LaunchedEffect(lens) {
        try {
            val provider = ProcessCameraProvider.getInstance(ctx).await()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            provider.unbindAll()
            provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.Builder().requireLensFacing(lens).build(),
                preview, imageCapture
            )
        } catch (e: Exception) {
            Toast.makeText(ctx, "Kamera tidak tersedia", Toast.LENGTH_SHORT).show()
            lens = CameraSelector.LENS_FACING_BACK
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            liveLoc = locHelper.current(4000) ?: liveLoc
            delay(8000)
        }
    }

    fun shoot() {
        if (busy) return
        busy = true
        val takenAt = Date() // waktu saat tombol ditekan
        imageCapture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val rotation = image.imageInfo.rotationDegrees
                val raw = try { image.toBitmap() } catch (e: Exception) { null } finally { image.close() }
                scope.launch {
                    val result = withContext(Dispatchers.Default) {
                        runCatching {
                            val bmp = rotate(raw ?: error("Gagal membaca foto"), rotation)
                            val loc = locHelper.current(6000) ?: liveLoc
                            val address = loc?.let { locHelper.address(it) }
                            val map = loc?.let { MapTiles.fetch(it.latitude, it.longitude) }
                            val out = WatermarkRenderer.render(bmp, WatermarkData(name, takenAt, address, loc, map))
                            MediaSaver.save(ctx, out, takenAt)
                        }
                    }
                    busy = false
                    Toast.makeText(
                        ctx,
                        if (result.isSuccess) "Foto tersimpan di Galeri (Pictures/TimestampCamera)"
                        else "Gagal menyimpan: ${result.exceptionOrNull()?.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            override fun onError(exception: ImageCaptureException) {
                busy = false
                Toast.makeText(ctx, "Gagal mengambil foto: ${exception.message}", Toast.LENGTH_LONG).show()
            }
        })
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        Row(
            Modifier.fillMaxWidth().systemBarsPadding().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onSettings) { Icon(Icons.Default.Settings, "Pengaturan nama", tint = Color.White) }
            IconButton(onClick = onAbout) { Icon(Icons.Default.Info, "Tentang", tint = Color.White) }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val status = buildString {
                append(if (name.isBlank()) "⚠ Nama belum diisi (buka Pengaturan)" else name)
                append("  •  ")
                append(liveLoc?.let { "GPS ±${it.accuracy.toInt()} m" } ?: "Mencari lokasi…")
            }
            Text(
                status, color = Color.White, fontSize = 13.sp,
                modifier = Modifier.background(Color(0x99000000), CircleShape).padding(horizontal = 14.dp, vertical = 6.dp)
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.size(56.dp))
                Box(
                    Modifier.size(80.dp).border(4.dp, Color.White, CircleShape).padding(8.dp)
                        .clip(CircleShape).background(if (busy) Color.Gray else Color.White)
                        .clickable(enabled = !busy) { shoot() }
                )
                IconButton(
                    onClick = {
                        lens = if (lens == CameraSelector.LENS_FACING_BACK) CameraSelector.LENS_FACING_FRONT
                        else CameraSelector.LENS_FACING_BACK
                    },
                    modifier = Modifier.size(56.dp)
                ) { Icon(Icons.Default.Cameraswitch, "Ganti kamera", tint = Color.White, modifier = Modifier.size(32.dp)) }
            }
        }
    }
}

/* ---------------- Pengaturan & Tentang ---------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(initial: String, onSave: (String) -> Unit, onBack: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopAppBar(
            title = { Text("Pengaturan") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") } }
        )
        Column(Modifier.padding(20.dp)) {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text("Nama Lengkap") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text("Nama ini akan tercetak di watermark setiap foto.", fontSize = 12.sp, color = Color.Gray)
            Spacer(Modifier.height(20.dp))
            Button(onClick = { onSave(text) }, modifier = Modifier.fillMaxWidth()) { Text("Simpan") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopAppBar(
            title = { Text("Tentang") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") } }
        )
        Column(Modifier.padding(24.dp)) {
            Text("Timestamp Camera", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Versi 1.0", color = Color.Gray)
            Spacer(Modifier.height(24.dp))
            Text("Aplikasi Timestamp Camera", fontWeight = FontWeight.SemiBold)
            Text("Pembuat : Jany Loji - RSUD Kwaingga")
            Spacer(Modifier.height(24.dp))
            Text(
                "Mengambil foto dengan watermark otomatis: nama, tanggal & jam, alamat, koordinat GPS, dan mini-map lokasi.",
                color = Color.Gray, fontSize = 13.sp
            )
        }
    }
}
