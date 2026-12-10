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
    val perms = remember { mediaPerms() }
    val requestPerms = remember { allPerms() }

    var albums by remember { mutableStateOf(store.getAlbums()) }
    var pending by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var chosen by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var autoDone by rememberSaveable { mutableStateOf(false) }

    fun hasPerms() = perms.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    var permOk by remember { mutableStateOf(hasPerms()) }

    fun nowSec() = System.currentTimeMillis() / 1000

    fun stopWatching() {
        context.stopService(Intent(context, WatchService::class.java))
        context.getSystemService(NotificationManager::class.java).cancel(WatchService.NOTIF_NEW)
    }

    fun openCamera() {
        if (store.getSince() == 0L) store.setSince(nowSec() - 5)
        try {
            ContextCompat.startForegroundService(context, Intent(context, WatchService::class.java))
        } catch (_: Exception) {
        }
        try {
            context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
        } catch (e: Exception) {
            status = "Tidak bisa membuka kamera bawaan."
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
            stopWatching()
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

    // Minta izin saat pertama kali
    LaunchedEffect(Unit) { if (!permOk) permLauncher.launch(requestPerms) }

    // Langsung buka kamera bawaan saat app dibuka
    LaunchedEffect(permOk) {
        if (permOk && autoLaunch && !autoDone) {
            autoDone = true
            openCamera()
        }
    }

    // Setiap kembali ke app: cek foto/video baru
    LaunchedEffect(resumeTick, permOk) {
        if (permOk) {
            val since = store.getSince()
            if (since > 0L) pending = MediaSaver.queryNew(context, since)
        }
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Kamera Konstruksi", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(32.dp))
        if (!permOk) {
            Text("Butuh izin akses foto & video untuk merapikan hasil kamera.")
            Spacer(Modifier.height(16.dp))
            Button(onClick = { permLauncher.launch(requestPerms) }, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text("Beri izin")
            }
        } else {
            Button(onClick = { openCamera() }, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text("📷  Buka kamera")
            }
        }
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(status)
        }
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
                    store.setSince(nowSec())
                    pending = emptyList()
                    stopWatching()
                    status = "Dilewati. File tetap di folder kamera."
                }) { Text("Lewati") }
            }
        )
    }
}