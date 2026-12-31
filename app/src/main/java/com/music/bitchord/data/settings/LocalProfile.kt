package com.music.bitchord.data.settings

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

/**
 * Who the listener is on this device, without an account: a name, a photo and
 * a colour. Shown in the top bar, on the Replay cards and in the profile sheet.
 *
 * Kept on the device only. The photo is copied into the app's own storage, so
 * it keeps working after the gallery picker's temporary access has ended.
 */
object LocalProfile {

    private const val PREFS = "verso_profile"
    private const val KEY_NAME = "name"
    private const val KEY_PHOTO = "photo"
    private const val KEY_COLOR = "color"
    private const val MAX_NAME = 30
    private const val PHOTO_SIDE = 512

    /** The colours the initial's circle can take. */
    val COLORS: List<Long> = listOf(
        0xFF5E5CE6, 0xFF0A84FF, 0xFF30B0C7, 0xFF32D74B,
        0xFFFFD60A, 0xFFFF9F0A, 0xFFFF375F, 0xFFBF5AF2,
    )

    private lateinit var prefs: SharedPreferences

    val name = MutableStateFlow("")

    /** A `file://` uri of the photo, or null. A new photo is a new file, so a new string. */
    val photo = MutableStateFlow<String?>(null)
    val colorIndex = MutableStateFlow(0)

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        name.value = prefs.getString(KEY_NAME, "").orEmpty()
        colorIndex.value = prefs.getInt(KEY_COLOR, 0).coerceIn(0, COLORS.lastIndex)
        photo.value = prefs.getString(KEY_PHOTO, null)?.takeIf { stored ->
            Uri.parse(stored).path?.let { File(it).exists() } == true
        }
    }

    fun setName(value: String) {
        val trimmed = value.take(MAX_NAME)
        name.value = trimmed
        if (::prefs.isInitialized) prefs.edit().putString(KEY_NAME, trimmed).apply()
    }

    fun setColor(index: Int) {
        val safe = index.coerceIn(0, COLORS.lastIndex)
        colorIndex.value = safe
        if (::prefs.isInitialized) prefs.edit().putInt(KEY_COLOR, safe).apply()
    }

    /** Copies [source] in as a square photo. Call off the main thread. */
    fun setPhoto(context: Context, source: Uri): Boolean = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > PHOTO_SIDE * 2 && bounds.outHeight / sample > PHOTO_SIDE * 2) sample *= 2
        val decoded = resolver.openInputStream(source)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Could not read the picture")
        val side = minOf(decoded.width, decoded.height)
        val square = Bitmap.createBitmap(
            decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side,
        )
        val scaled = if (side > PHOTO_SIDE) Bitmap.createScaledBitmap(square, PHOTO_SIDE, PHOTO_SIDE, true) else square
        val folder = File(context.filesDir, "profile").apply { mkdirs() }
        val file = File(folder, "photo-${System.currentTimeMillis()}.jpg")
        file.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        removeFile(photo.value)
        photo.value = Uri.fromFile(file).toString()
        prefs.edit().putString(KEY_PHOTO, photo.value).apply()
        true
    }.getOrDefault(false)

    fun clearPhoto() {
        removeFile(photo.value)
        photo.value = null
        if (::prefs.isInitialized) prefs.edit().remove(KEY_PHOTO).apply()
    }

    private fun removeFile(uri: String?) {
        uri?.let { Uri.parse(it).path }?.let { File(it).delete() }
    }
}
