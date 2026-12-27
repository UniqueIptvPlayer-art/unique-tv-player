package com.jyan.nebulatv.entitlement

/**
 * Estado de la licencia tal como lo ve la interfaz.
 */
data class Entitlement(
    /** true cuando hay una licencia Pro válida guardada. */
    val pro: Boolean = false,
    /** Momento en que empezó la prueba (0 si aún no se ha registrado). */
    val trialStart: Long = 0L,
    /** Momento en que termina la prueba. */
    val trialEnd: Long = 0L,
    /** Reloj «efectivo» usado para calcular (nunca menor que lo ya visto). */
    val now: Long = 0L,
) {
    val trialActive: Boolean get() = !pro && now < trialEnd
    val expired: Boolean get() = !pro && now >= trialEnd
    val millisLeft: Long get() = (trialEnd - now).coerceAtLeast(0L)
    val daysLeft: Int get() = ((millisLeft + DAY_MS - 1) / DAY_MS).toInt()
    val hoursLeft: Int get() = ((millisLeft + HOUR_MS - 1) / HOUR_MS).toInt()

    companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 86_400_000L
        /** Duración de la prueba gratuita: 48 horas. */
        const val TRIAL_HOURS = 48
    }
}

/** Copia local del estado de licencia (se guarda cifrada en varios sitios a la vez). */
data class LicenseSnapshot(
    val trialStart: Long = 0L,
    val lastSeen: Long = 0L,
    val proToken: String = "",
) {
    /** Formato interno sencillo: los tres campos no contienen «|». */
    fun encode(): String = "$trialStart|$lastSeen|$proToken"

    companion object {
        fun decode(text: String): LicenseSnapshot? {
            val parts = text.split('|')
            if (parts.size != 3) return null
            val start = parts[0].toLongOrNull() ?: return null
            val seen = parts[1].toLongOrNull() ?: return null
            return LicenseSnapshot(start, seen, parts[2])
        }
    }
}

/**
 * Lógica pura (sin Android) de la prueba y la licencia, para poder probarla con JUnit normal.
 */
object EntitlementLogic {
    /**
     * Reloj efectivo: nunca menor que lo último visto. Si alguien atrasa la fecha
     * del dispositivo, la prueba no gana días.
     */
    fun effectiveNow(now: Long, lastSeen: Long): Long = maxOf(now, lastSeen)

    /**
     * Une las copias guardadas: manda la prueba MÁS ANTIGUA (la más conservadora),
     * el último reloj visto más alto y cualquier licencia Pro presente.
     */
    fun merge(snapshots: List<LicenseSnapshot>): LicenseSnapshot? {
        val valid = snapshots.filter { it.trialStart > 0L }
        if (valid.isEmpty()) return null
        return LicenseSnapshot(
            trialStart = valid.minOf { it.trialStart },
            lastSeen = snapshots.maxOf { it.lastSeen },
            proToken = snapshots.firstOrNull { it.proToken.isNotBlank() }?.proToken.orEmpty(),
        )
    }

    fun state(snapshot: LicenseSnapshot, now: Long, proValid: Boolean): Entitlement {
        val effective = effectiveNow(now, snapshot.lastSeen)
        return Entitlement(
            pro = proValid,
            trialStart = snapshot.trialStart,
            trialEnd = snapshot.trialStart + Entitlement.TRIAL_HOURS * Entitlement.HOUR_MS,
            now = effective,
        )
    }
}

/**
 * true si se puede reproducir: sin límite ([allowed] null) o el elemento está entre los
 * permitidos con la prueba terminada (por clave, id de canal o clave de historial).
 */
fun trialAllows(itemKey: String, channelId: String, historyKey: String, allowed: Set<String>?): Boolean =
    allowed == null || itemKey in allowed ||
        (channelId.isNotBlank() && channelId in allowed) ||
        (historyKey.isNotBlank() && historyKey in allowed)
