package com.jyan.nebulatv.entitlement

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Decide si la app está en prueba (48 horas), con Pro activo o con la prueba terminada,
 * y activa códigos de licencia. El estado se guarda cifrado y redundantemente en
 * [LicenseStore] y se verifica la firma del código con [LicenseVerifier].
 */
class EntitlementManager(context: Context) {
    private val app = context.applicationContext
    private val store = LicenseStore(app)
    private val _state = MutableStateFlow(Entitlement())
    val state: StateFlow<Entitlement> = _state.asStateFlow()

    init {
        refresh()
    }

    /** Recalcula el estado leyendo las copias guardadas y pone al día el reloj visto. */
    @Synchronized
    fun refresh() {
        val now = System.currentTimeMillis()
        val copies = store.readAll()
        val saved = EntitlementLogic.merge(copies)
        val snapshot = saved ?: LicenseSnapshot(trialStart = now, lastSeen = now)
        val pro = snapshot.proToken.isNotBlank() &&
            LicenseVerifier.verify(snapshot.proToken, app.packageName) != null
        _state.value = EntitlementLogic.state(snapshot, now, pro)
        // El reloj visto se guarda al día: atrasar la fecha del equipo no regala días.
        val next = snapshot.copy(lastSeen = maxOf(snapshot.lastSeen, now))
        if (saved == null || copies.size < 3 || next != snapshot) store.write(next)
    }

    /** Activa un código de licencia. Devuelve true solo si la firma es válida para esta app. */
    @Synchronized
    fun activate(code: String): Boolean {
        val clean = code.trim()
        LicenseVerifier.verify(clean, app.packageName) ?: return false
        val now = System.currentTimeMillis()
        val current = EntitlementLogic.merge(store.readAll())
            ?: LicenseSnapshot(trialStart = now, lastSeen = now)
        store.write(
            current.copy(
                lastSeen = maxOf(current.lastSeen, now),
                proToken = clean,
            ),
        )
        refresh()
        return true
    }
}
