package com.example.kameranstruksi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { CameraDocApp() } }
    }
}

@Composable
fun CameraDocApp() {
    val context = LocalContext.current
    val store = remember { AlbumStore(context) }
    var albums by remember { mutableStateOf(store.getAlbums()) }

    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingIsVideo by rememberSaveable { mutableStateOf(false) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var status by remember { mutableStateOf("Siap. Tekan Foto atau Video.") }

    fun onCaptureResult(ok: Boolean) {
        if (ok) showPicker = true
        else { pendingPath?.let { File(it).delete() }; pendingPath = null }
    }

    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { onCaptureResult(it) }
    val videoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { onCaptureResult(it) }

    fun launchCamera(isVideo: Boolean) {
        val tmp = File(context.cacheDir, "tmp/${System.currentTimeMillis()}" + if (isVideo) ".mp4" else ".jpg")
        tmp.parentFile?.mkdirs()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmp)
        pendingPath = tmp.absolutePath
        pendingIsVideo = isVideo
        if (isVideo) videoLauncher.launch(uri) else photoLauncher.launch(uri)
    }

    fun saveTo(album: String) {
        val path = pendingPath ?: return
        val clean = MediaSaver.sanitize(album)
        if (clean.isEmpty()) return
        store.addAlbum(clean)
        store.setLast(clean)
        albums = store.getAlbums()
        val result = MediaSaver.save(context, File(path), clean, pendingIsVideo)
        status = if (result != null) "Tersimpan di album: $clean" else "Gagal menyimpan."
        pendingPath = null
        showPicker = false
    }

    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Kamera Konstruksi", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(32.dp))
        Button(onClick = { launchCamera(false) }, modifier = Modifier.fillMaxWidth().height(64.dp)) { Text("📷  Foto") }
        Spacer(Modifier.height(16.dp))
        Button(onClick = { launchCamera(true) }, modifier = Modifier.fillMaxWidth().height(64.dp)) { Text("🎥  Video") }
        Spacer(Modifier.height(32.dp))
        Text(status)
    }

    if (showPicker) {
        var newAlbum by remember { mutableStateOf("") }
        val last = store.getLast()
        AlertDialog(
            onDismissRequest = { /* sengaja tidak bisa ditutup sembarangan */ },
            title = { Text(if (pendingIsVideo) "Simpan video ke mana?" else "Simpan foto ke mana?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    albums.forEach { name ->
                        val label = if (name == last) "$name  (terakhir)" else name
                        OutlinedButton(onClick = { saveTo(name) }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                    }
                    HorizontalDivider()
                    OutlinedTextField(
                        value = newAlbum, onValueChange = { newAlbum = it },
                        label = { Text("Album baru") }, singleLine = true
                    )
                    Button(
                        onClick = { saveTo(newAlbum) },
                        enabled = newAlbum.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Buat & simpan") }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = {
                    pendingPath?.let { File(it).delete() }
                    pendingPath = null; showPicker = false; status = "Dibuang."
                }) { Text("Buang") }
            }
        )
    }
}
