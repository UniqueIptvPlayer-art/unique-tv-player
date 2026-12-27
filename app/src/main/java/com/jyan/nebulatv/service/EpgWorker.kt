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

/** Actualiza la guía cada 3 horas aunque la app esté cerrada. */
class EpgWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return runCatching {
            (applicationContext as NebulaApp).container.catalog.refreshEpg(silent = true, wait = true)
            Log.i(TAG, "EPG automático de 3 horas completado")
            Result.success()
        }.getOrElse {
            Log.w(TAG, "EPG automático falló: ${it.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "NebulaTV-EPG"
        private const val UNIQUE = "nebula-epg-3h"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<EpgWorker>(3, TimeUnit.HOURS)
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
