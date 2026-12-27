package com.jyan.nebulatv.entitlement

import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Contenido firmado de una licencia Pro. */
@Serializable
data class LicensePayload(
    val v: Int = 0,
    val app: String = "",
    val type: String = "",
    val iat: Long = 0L,
)

/**
 * Verificación OFFLINE de códigos de licencia Pro.
 *
 * Formato: `UIP1.<contenido en base64url>.<firma en base64url>`
 *
 * La app solo lleva la clave PÚBLICA: puede comprobar una licencia pero no
 * crearla. La clave privada (la que firma las licencias) no está en la app.
 */
object LicenseVerifier {
    private const val PREFIX = "UIP1"

    /** Clave pública RSA del desarrollador (solo verifica, no permite generar licencias). */
    private const val PUBLIC_KEY_B64 =
        "MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEApTuM3livyAP1NBxM2UvDhuiwGPTFfR/SMfI5HZi+KB7JCDHD/Xbq1C9SNTScGCtdYR6ITXS7SO8bjCPFVSed5IqBX3umKgJ/gXnpt3a2j+k3ydqtswU9EzoM1Ggs1Ut1HMRdpR2VEpirR8ATuvLL68JF5s17wBo7+YMQss5Wm/NZ/Qm7SonCaadW6odmN1RIAthTUTMcr+WJ3+WINk4L/aecV7cVK2hlE/L7qVhBBkbVRcjJ2RHr0UYY37/z/r+HKqym+90DIB7voPfryz5XXJ+ZXkNGG3gDxh6wEV5GBjs9KsE1s6uvUGCL/Gt/Luz7VTKi42XJUlb1oohNQ7RGlhyA8u985P7Bb+MYgDEgEhmfiwTZlDam1QCRBlw4OaGuRfPQa7qPRXmpFR0v9QihoeeP3fiiKYgrmQdXulq8l0sJm2XQXiWb7QngeuQ4UMuZTnxCh8dPT93SsGwVqQ2/WglvBcY9cm9p/nWMyPt4q2bzctGZ4Vxhi23ogA97Q3V7AgMBAAE="

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Devuelve los datos de la licencia si el código es auténtico y de esta app; si no, null. */
    fun verify(token: String, packageName: String): LicensePayload? = runCatching {
        verify(token, packageName, publicKey(PUBLIC_KEY_B64))
    }.getOrNull()

    internal fun verify(token: String, packageName: String, key: PublicKey): LicensePayload? {
        val clean = token.trim().replace(Regex("\\s+"), "")
        val parts = clean.split('.')
        if (parts.size != 3 || !parts[0].equals(PREFIX, ignoreCase = true)) return null
        val payloadBytes = b64UrlDecode(parts[1]) ?: return null
        val signature = b64UrlDecode(parts[2]) ?: return null
        val authentic = Signature.getInstance("SHA256withRSA").run {
            initVerify(key)
            update(payloadBytes)
            verify(signature)
        }
        if (!authentic) return null
        val payload = runCatching {
            json.decodeFromString<LicensePayload>(payloadBytes.toString(Charsets.UTF_8))
        }.getOrNull() ?: return null
        return payload.takeIf { it.v == 1 && it.type == "pro" && it.app == packageName }
    }

    internal fun publicKey(b64: String): PublicKey =
        KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(b64)))

    private fun b64UrlDecode(text: String): ByteArray? =
        runCatching { Base64.getUrlDecoder().decode(text) }.getOrNull()
}
