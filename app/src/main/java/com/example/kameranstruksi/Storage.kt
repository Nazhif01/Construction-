package com.example.kameranstruksi

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore

data class MediaItem(val uri: Uri, val isVideo: Boolean)

/** Menyimpan daftar album, album terakhir, dan penanda waktu "sudah dirapikan sampai kapan". */
class AlbumStore(context: Context) {
    private val prefs = context.getSharedPreferences("albums", Context.MODE_PRIVATE)
    private val defaults = setOf("Dokumentasi", "Pengecekan")

    fun getAlbums(): List<String> = (prefs.getStringSet("list", null) ?: defaults).sorted()

    fun addAlbum(name: String) {
        val set = (prefs.getStringSet("list", null) ?: defaults).toMutableSet()
        set.add(name)
        prefs.edit().putStringSet("list", set).apply()
    }

    fun getLast(): String? = prefs.getString("last", null)
    fun setLast(name: String) = prefs.edit().putString("last", name).apply()

    /** Detik (epoch). Foto/video DCIM yang masuk setelah waktu ini dianggap belum dirapikan. */
    fun getSince(): Long = prefs.getLong("since", 0L)
    fun setSince(sec: Long) = prefs.edit().putLong("since", sec).apply()
}

object MediaSaver {
    fun sanitize(name: String) = name.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")

    /** Cari foto & video baru hasil kamera bawaan (folder DCIM) sejak [sinceSec]. */
    fun queryNew(context: Context, sinceSec: Long): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        fun query(collection: Uri, isVideo: Boolean) {
            context.contentResolver.query(
                collection,
                arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.DATE_ADDED} >= ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
                arrayOf(sinceSec.toString(), "DCIM/%"),
                "${MediaStore.MediaColumns.DATE_ADDED} ASC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                while (c.moveToNext()) {
                    out += MediaItem(ContentUris.withAppendedId(collection, c.getLong(idCol)), isVideo)
                }
            }
        }
        query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false)
        query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
        return out
    }

    /**
     * Pindahkan file ke Pictures/Konstruksi/<album> (foto) atau Movies/Konstruksi/<album> (video)
     * dengan mengubah RELATIVE_PATH. Butuh izin tulis dari createWriteRequest lebih dulu.
     */
    fun move(context: Context, items: List<MediaItem>, album: String): Int {
        var ok = 0
        for (item in items) {
            val base = if (item.isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$base/Konstruksi/${sanitize(album)}")
            }
            try {
                if (context.contentResolver.update(item.uri, values, null, null) > 0) ok++
            } catch (_: Exception) {
            }
        }
        return ok
    }
}
