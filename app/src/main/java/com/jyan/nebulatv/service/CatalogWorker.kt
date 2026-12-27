package com.jyan.nebulatv.service

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jyan.nebulatv.NebulaApp
import java.util.concurrent.TimeUnit

/**
 * Autoactualiza las listas según el intervalo elegido por el usuario (AHORA,
 * 6H, 12H, 24H) aunque la app esté cerrada. `refreshAll(auto = true)` es quien
 * decide si ya toca según `lastUpdated` y respeta NUNCA.
 *
 * Nunca interfiere con lo que el usuario está viendo: si hay reproducción
 * activa o una descarga en curso, esta pasada termina sin hacer nada y se
 * reintenta en la siguiente (cada hora).
 */
class CatalogWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as NebulaApp).container
        // No tocar la lista mientras se reproduce o se está descargando otra.
        // Se usa el estado publicado: ExoPlayer solo puede consultarse desde el hilo principal.
        if (container.player.currentItem != null && container.player.status.value.playing) {
            Log.i(TAG, "Actualización automática aplazada: hay reproducción activa")
            return Result.success()
        }
        if (container.catalog.isBusy()) {
            Log.i(TAG, "Actualización automática aplazada: ya hay una descarga en curso")
            return Result.success()
        }
        return runCatching {
            container.catalog.refreshAll(auto = true)
            Log.i(TAG, "Actualización automática por intervalo completada")
            Result.success()
        }.getOrElse {
            Log.w(TAG, "Actualización automática falló: ${it.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "NebulaTV-AUTO"
        private const val UNIQUE = "nebula-listas-auto"

        /** Se comprueba cada hora; el intervalo real lo decide cada lista. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CatalogWorker>(1, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
