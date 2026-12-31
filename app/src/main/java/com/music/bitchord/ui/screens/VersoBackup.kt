package com.music.bitchord.ui.screens

import android.content.Context
import android.net.Uri
import android.os.Process
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.music.bitchord.ui.icons.SfIcons
import org.json.JSONArray
import org.json.JSONObject
import kotlin.system.exitProcess

// Settings and local playlists only. Account and cookie stores are left out.
private val backedUp = listOf("bitchord_settings", "bitchord_local_playlists", "bitchord_offline_playlists", "verso_profile")

private fun export(context: Context, uri: Uri) {
    val root = JSONObject()
    backedUp.forEach { name ->
        val store = JSONObject()
        context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (key, value) ->
            val item = JSONObject()
            when (value) {
                is Boolean -> item.put("t", "b").put("v", value)
                is Int -> item.put("t", "i").put("v", value)
                is Long -> item.put("t", "l").put("v", value)
                is Float -> item.put("t", "f").put("v", value.toDouble())
                is String -> item.put("t", "s").put("v", value)
                is Set<*> -> item.put("t", "set").put("v", JSONArray(value.toList()))
                else -> return@forEach
            }
            store.put(key, item)
        }
        root.put(name, store)
    }
    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString().toByteArray()) }
}

private fun restore(context: Context, uri: Uri) {
    val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
    val root = JSONObject(text)
    require(backedUp.any { root.has(it) })
    backedUp.filter { root.has(it) }.forEach { name ->
        val store = root.getJSONObject(name)
        val edit = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
        store.keys().forEach { key ->
            val item = store.getJSONObject(key)
            when (item.getString("t")) {
                "b" -> edit.putBoolean(key, item.getBoolean("v"))
                "i" -> edit.putInt(key, item.getInt("v"))
                "l" -> edit.putLong(key, item.getLong("v"))
                "f" -> edit.putFloat(key, item.getDouble("v").toFloat())
                "s" -> edit.putString(key, item.getString("v"))
                "set" -> {
                    val array = item.getJSONArray("v")
                    edit.putStringSet(key, (0 until array.length()).map { array.getString(it) }.toSet())
                }
            }
        }
        check(edit.commit())
    }
}

@Composable
internal fun VersoBackupGroup() {
    val context = LocalContext.current
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    val save = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) runCatching { export(context, uri) }
            .onSuccess { toast("Backup tersimpan") }
            .onFailure { toast("Backup gagal") }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { restore(context, uri) }
            .onSuccess {
                toast("Data dipulihkan. Buka lagi aplikasinya.")
                // Stores are cached in memory, so restart to read the new values.
                (context as? android.app.Activity)?.finishAffinity()
                Process.killProcess(Process.myPid())
                exitProcess(0)
            }
            .onFailure { toast("File backup tidak valid") }
    }
    SettingsGroup(header = "Verso") {
        SettingsRow(
            icon = SfIcons.Storage,
            title = "Backup",
            subtitle = "Simpan setelan dan playlist lokal ke file",
            onClick = { save.launch("verso-backup.json") },
        )
        SettingsRow(
            icon = SfIcons.Storage,
            title = "Restore",
            subtitle = "Pulihkan dari file backup",
            onClick = { open.launch(arrayOf("*/*")) },
        )
    }
}
