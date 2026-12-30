package com.music.bitchord.ui.components

import android.app.Activity
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.icons.SfIcons

/** The MediaStore address of a song's file on this phone, or null. */
private fun deviceUri(song: Song): Uri? =
    listOfNotNull(song.localUri, song.videoId)
        .firstOrNull { it.startsWith("content://media/") }
        ?.let(Uri::parse)

/** "Delete from phone" row for the song menu. Draws nothing for songs with no file. */
@Composable
internal fun VersoDeleteRow(song: Song) {
    val uri = deviceUri(song) ?: return
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) toast("Lagu dihapus")
    }
    ActionRow(SfIcons.Trash, "Hapus dari HP") { confirm = true }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Hapus lagu ini?") },
            text = { Text("File lagu akan dihapus permanen dari HP.") },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Batal") } },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    runCatching {
                        if (Build.VERSION.SDK_INT >= 30) {
                            val sender = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri)).intentSender
                            launcher.launch(IntentSenderRequest.Builder(sender).build())
                        } else {
                            val done = context.contentResolver.delete(uri, null, null) > 0
                            toast(if (done) "Lagu dihapus" else "Gagal menghapus")
                        }
                    }.onFailure { toast("Gagal menghapus") }
                }) { Text("Hapus") }
            },
        )
    }
}
