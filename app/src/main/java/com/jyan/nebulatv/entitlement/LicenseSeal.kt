package com.jyan.nebulatv.entitlement

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cifrado (AES-GCM) de los datos de licencia y prueba.
 *
 * La clave se deriva en el dispositivo (no está escrita en la app) a partir del
 * identificador del equipo y del paquete, así que una copia de los archivos en
 * otro dispositivo no sirve. Sin dependencias de Android: se prueba en JVM.
 */
object LicenseSeal {
    private const val AAD = "unique-iptv-license-v1"
    private const val IV_BYTES = 12

    /** Deriva una clave de 256 bits de los datos indicados (separados, sin ambigüedad). */
    fun deriveKey(vararg parts: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        parts.forEach { part ->
            digest.update(part.toByteArray(Charsets.UTF_8))
            digest.update(0)
        }
        return digest.digest()
    }

    /** Devuelve el texto cifrado en Base64, o "" si algo falla. */
    fun seal(key: ByteArray, plain: String): String = try {
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        Base64.getEncoder().encodeToString(iv + encrypted)
    } catch (_: Throwable) {
        ""
    }

    /** Devuelve el texto original o null si el dato está corrupto, manipulado o es de otro equipo. */
    fun open(key: ByteArray, blob: String): String? = try {
        val raw = Base64.getDecoder().decode(blob)
        if (raw.size <= IV_BYTES) null else {
            val iv = raw.copyOfRange(0, IV_BYTES)
            val encrypted = raw.copyOfRange(IV_BYTES, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(AAD.toByteArray(Charsets.UTF_8))
            cipher.doFinal(encrypted).toString(Charsets.UTF_8)
        }
    } catch (_: Throwable) {
        null
    }
}
