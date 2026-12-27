package com.jyan.nebulatv.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.delay
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Lista descargada correctamente pero sin contenido. */
class EmptyListException(message: String) : Exception(message)

/** La respuesta no es una lista válida (por ejemplo una página HTML de error en vez de un M3U). */
class InvalidFormatException(message: String) : Exception(message)

/** Error HTTP con su código, para poder explicarlo con claridad. */
class HttpStatusException(val code: Int, message: String) : IOException(message)

object NetErrors {
    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Mensaje comprensible para el usuario; no depende de buscar palabras sueltas en el texto del error. */
    fun describe(e: Throwable, context: Context): String {
        if (!isOnline(context)) return "Sin conexión a internet. Comprueba el cable o el Wi-Fi."
        val root = generateSequence(e) { it.cause }.last()
        return when {
            e is HttpStatusException || root is HttpStatusException -> {
                val code = ((e as? HttpStatusException) ?: (root as HttpStatusException)).code
                when (code) {
                    401, 403 -> "Usuario o contraseña incorrectos, o la cuenta no tiene acceso (HTTP $code)."
                    404 -> "URL incorrecta: el servidor no encuentra la lista (HTTP 404)."
                    in 500..599 -> "El servidor de la lista está caído o saturado (HTTP $code). Reintenta en unos minutos."
                    else -> "El servidor respondió con un error (HTTP $code)."
                }
            }
            e is EmptyListException -> e.message ?: "La lista está vacía."
            e is InvalidFormatException -> e.message ?: "El formato de la lista no es válido."
            e is IllegalStateException && !e.message.isNullOrBlank() -> e.message!!
            root is UnknownHostException -> "No se encuentra el servidor. Revisa que la URL esté bien escrita."
            root is SocketTimeoutException -> "El servidor tarda demasiado en responder (tiempo agotado)."
            root is ConnectException -> "No se puede conectar con el servidor: puede estar caído o bloqueado."
            root is SSLException -> "Error de conexión segura (HTTPS). Prueba con http:// o revisa la fecha del equipo."
            e is OutOfMemoryError -> "Memoria insuficiente al cargar la lista. Bloquea categorías que no uses."
            else -> "Error al cargar la lista: ${(e.message ?: e.javaClass.simpleName)}"
        }
    }

    /** Solo se reintenta lo que puede arreglarse solo: red, tiempos agotados y errores 5xx / 429. */
    fun isTransient(e: Throwable): Boolean = when (e) {
        is HttpStatusException -> e.code in 500..599 || e.code == 429 || e.code == 408
        is EmptyListException, is InvalidFormatException -> false
        is SocketTimeoutException, is ConnectException, is UnknownHostException -> true
        is IOException -> true
        else -> false
    }

    /** Reintentos con espera creciente (1 s, 2 s, 4 s). */
    suspend fun <T> withRetry(
        attempts: Int = 3,
        onRetry: (attempt: Int, total: Int) -> Unit = { _, _ -> },
        block: suspend () -> T,
    ): T {
        var last: Throwable? = null
        for (attempt in 1..attempts) {
            try {
                return block()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                last = e
                if (attempt == attempts || !isTransient(e)) throw e
                onRetry(attempt + 1, attempts)
                delay(1000L shl (attempt - 1))
            }
        }
        throw last ?: IllegalStateException("Error desconocido")
    }
}
