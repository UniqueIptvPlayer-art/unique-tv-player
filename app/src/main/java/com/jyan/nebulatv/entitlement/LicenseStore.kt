package com.jyan.nebulatv.entitlement

import android.content.Context
import android.provider.Settings
import java.io.File

/**
 * Guarda la copia de licencia/prueba en TRES sitios a la vez (preferencias y dos
 * archivos), cifrada con [LicenseSeal]. Al leer se juntan las copias válidas: si
 * alguien borra una, las demás siguen mandando. No se puede impedir que alguien
 * con acceso total al dispositivo lo reinicie, pero sí el reinicio casual.
 */
class LicenseStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("uip_entitlement", Context.MODE_PRIVATE)
    private val fileMain = File(app.filesDir, ".uip_ent")
    private val fileNoBackup = File(app.noBackupFilesDir, ".uip_ent")

    private val key: ByteArray by lazy {
        LicenseSeal.deriveKey(
            "unique-iptv-player",
            app.packageName,
            deviceId(),
            "licencia-v1",
        )
    }

    private fun deviceId(): String = runCatching {
        Settings.Secure.getString(app.contentResolver, Settings.Secure.ANDROID_ID)
    }.getOrNull().orEmpty().ifBlank { "sin-id" }

    /** Copias que se han podido descifrar (pueden ser 0, 1, 2 o 3). */
    fun readAll(): List<LicenseSnapshot> {
        val blobs = listOfNotNull(
            prefs.getString(KEY, null),
            readFile(fileMain),
            readFile(fileNoBackup),
        )
        return blobs.mapNotNull { blob ->
            LicenseSeal.open(key, blob)?.let(LicenseSnapshot::decode)
        }
    }

    fun write(snapshot: LicenseSnapshot) {
        val blob = LicenseSeal.seal(key, snapshot.encode())
        if (blob.isEmpty()) return
        prefs.edit().putString(KEY, blob).commit()
        writeFile(fileMain, blob)
        writeFile(fileNoBackup, blob)
    }

    private fun readFile(file: File): String? =
        runCatching { if (file.length() in 1..4096) file.readText() else null }.getOrNull()

    private fun writeFile(file: File, text: String) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.writeText(text)
                tmp.delete()
            }
        }
    }

    private companion object {
        const val KEY = "state"
    }
}
