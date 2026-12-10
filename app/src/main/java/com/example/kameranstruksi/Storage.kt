package com.example.kameranstruksi

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Menyimpan daftar album + album terakhir dipakai. */
class AlbumStore(context: Context) {
    private val prefs = context.getSharedPreferences("albums", Context.MODE_PRIVATE)

    fun getAlbums(): List<String> =
        (prefs.getStringSet("list", null) ?: setOf("Dokumentasi", "Pengecekan")).sorted()

    fun addAlbum(name: String) {
        val set = (prefs.getStringSet("list", null) ?: setOf("Dokumentasi", "Pengecekan")).toMutableSet()
        set.add(name)
        prefs.edit().putStringSet("list", set).apply()
    }

    fun getLast(): String? = prefs.getString("last", null)
    fun setLast(name: String) = prefs.edit().putString("last", name).apply()
}

object MediaSaver {
    /** Nama album tidak boleh mengandung karakter path. */
    fun sanitize(name: String) = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")

    /**
     * Pindahkan file sementara ke Pictures/Konstruksi/<album> (foto)
     * atau Movies/Konstruksi/<album> (video). Langsung muncul di Galeri.
     */
    fun save(context: Context, source: File, album: String, isVideo: Boolean): Uri? {
        val resolver = context.contentResolver
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = if (isVideo) "VID_$stamp.mp4" else "IMG_$stamp.jpg"
        val base = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, if (isVideo) "video/mp4" else "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$base/Konstruksi/${sanitize(album)}")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val collection = if (isVideo)
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

        val uri = resolver.insert(collection, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            source.inputStream().use { it.copyTo(out) }
        } ?: return null

        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        source.delete()
        return uri
    }
}
