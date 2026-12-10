package com.example.kameranstruksi

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private const val MODE_NATIVE = "native"
private const val MODE_IN_APP = "in_app"

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val autoLaunch = savedInstanceState == null
        setContent { MaterialTheme { CameraDocApp(resumeTick, autoLaunch) } }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

private fun mediaPerms(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33)
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    else
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

private fun allPerms(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) mediaPerms() + Manifest.permission.POST_NOTIFICATIONS
    else mediaPerms()

@Composable
fun CameraDocApp(resumeTick: Int, autoLaunch: Boolean) {
    val context = LocalContext.current
    val store = remember { AlbumStore(context) }
    val settings = remember { context.getSharedPreferences("camera_settings", Context.MODE_PRIVATE) }
    val perms = remember { mediaPerms() }
    val requestPerms = remember { allPerms() }

    var albums by remember { mutableStateOf(store.getAlbums()) }
    var pending by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var autoDone by rememberSaveable { mutableStateOf(false) }
    var cameraMode by rememberSaveable {
        mutableStateOf(settings.getString("camera_mode", MODE_NATIVE) ?: MODE_NATIVE)
    }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var internalCamera by rememberSaveable { mutableStateOf(false) }

    fun hasPerms() = perms.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    var permOk by remember { mutableStateOf(hasPerms()) }

    fun nowSec() = System.currentTimeMillis() / 1000

    fun stopWatching() {
        context.stopService(Intent(context, WatchService::class.java))
        context.getSystemService(NotificationManager::class.java).cancel(WatchService.NOTIF_NEW)
    }

    fun openNativeCamera() {
        if (store.getSince() == 0L) store.setSince(nowSec() - 5)
        try {
            ContextCompat.startForegroundService(context, Intent(context, WatchService::class.java))
        } catch (_: Exception) {
        }
        try {
            context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        } catch (_: Exception) {
            status = "Tidak bisa membuka kamera bawaan."
        }
    }

    fun openSelectedCamera() {
        showSettings = false
        if (cameraMode == MODE_IN_APP) {
            internalCamera = true
        } else {
            openNativeCamera()
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permOk = hasPerms()
    }

    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val album = chosen
        if (result.resultCode == Activity.RESULT_OK && album != null) {
            val n = MediaSaver.move(context, pending, album)
            store.addAlbum(album)
            store.setLast(album)
            albums = store.getAlbums()
            store.setSince(nowSec())
            status = "$n file dipindah ke album: $album"
            pending = emptyList()
            if (!internalCamera) stopWatching()
        } else {
            status = "Dibatalkan. File belum dipindah."
        }
        chosen = null
    }

    fun requestMove(album: String) {
        val clean = MediaSaver.sanitize(album)
        if (clean.isEmpty() || pending.isEmpty()) return
        chosen = clean
        try {
            val sender = MediaStore.createWriteRequest(context.contentResolver, pending.map { it.uri }).intentSender
            writeLauncher.launch(IntentSenderRequest.Builder(sender).build())
        } catch (e: Exception) {
            status = "Gagal: ${e.message}"
            chosen = null
        }
    }

    LaunchedEffect(Unit) { if (!permOk) permLauncher.launch(requestPerms) }

    LaunchedEffect(permOk) {
        if (permOk && autoLaunch && !autoDone) {
            autoDone = true
            openSelectedCamera()
        }
    }

    LaunchedEffect(resumeTick, permOk, cameraMode, internalCamera) {
        if (permOk && cameraMode == MODE_NATIVE && !internalCamera) {
            val since = store.getSince()
            if (since > 0L) pending = MediaSaver.queryNew(context, since)
        }
    }

    if (internalCamera) {
        CameraXScreen(
            onCaptured = { item -> pending = listOf(item) },
            onExit = { internalCamera = false }
        )
    } else {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Kamera Konstruksi", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(
                if (cameraMode == MODE_NATIVE) "Mode: Kamera Bawaan HP" else "Mode: Kamera Dalam Aplikasi",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(28.dp))
            if (!permOk) {
                Text("Butuh izin akses foto & video untuk merapikan hasil kamera.")
                Spacer(Modifier.height(16.dp))
                Button(onClick = { permLauncher.launch(requestPerms) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text("Beri izin")
                }
            } else {
                Button(onClick = { openSelectedCamera() }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Text(if (cameraMode == MODE_NATIVE) "📷  Buka kamera bawaan" else "📷  Buka kamera aplikasi")
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showSettings = true },
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("⚙  Pengaturan kamera") }
            if (status.isNotEmpty()) {
                Spacer(Modifier.height(24.dp))
                Text(status)
            }
        }
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Pengaturan kamera") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Pilih mode kamera yang ingin digunakan.")
                    OutlinedButton(
                        onClick = {
                            cameraMode = MODE_NATIVE
                            settings.edit().putString("camera_mode", MODE_NATIVE).apply()
                            showSettings = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text((if (cameraMode == MODE_NATIVE) "✓  " else "") + "Kamera Bawaan HP")
                    }
                    Text(
                        "Menggunakan aplikasi kamera Xiaomi dan fitur bawaannya, termasuk watermark.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedButton(
                        onClick = {
                            cameraMode = MODE_IN_APP
                            settings.edit().putString("camera_mode", MODE_IN_APP).apply()
                            showSettings = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text((if (cameraMode == MODE_IN_APP) "✓  " else "") + "Kamera Dalam Aplikasi")
                    }
                    Text(
                        "Menggunakan kamera langsung di Kamera Konstruksi. Album tujuan muncul setelah setiap pengambilan.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Tutup") } }
        )
    }

    if (pending.isNotEmpty()) {
        var newAlbum by remember { mutableStateOf("") }
        val last = store.getLast()
        val photos = pending.count { !it.isVideo }
        val videos = pending.count { it.isVideo }
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Simpan $photos foto, $videos video ke mana?") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    albums.forEach { name ->
                        val label = if (name == last) "$name  (terakhir)" else name
                        OutlinedButton(onClick = { requestMove(name) }, modifier = Modifier.fillMaxWidth()) {
                            Text(label)
                        }
                    }
                    HorizontalDivider()
                    OutlinedTextField(
                        value = newAlbum, onValueChange = { newAlbum = it },
                        label = { Text("Album baru") }, singleLine = true
                    )
                    Button(
                        onClick = { requestMove(newAlbum) },
                        enabled = newAlbum.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Buat & simpan") }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = {
                    if (!internalCamera) {
                        store.setSince(nowSec())
                        stopWatching()
                    }
                    pending = emptyList()
                    status = "Dilewati. File tetap di folder kamera."
                }) { Text("Lewati") }
            }
        )
    }
}
