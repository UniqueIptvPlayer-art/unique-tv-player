package com.jyan.nebulatv.data

import kotlinx.serialization.Serializable

/**
 * Orden manual por sección y lista. Se guarda en `filesDir/manual_order.json`
 * y sobrevive a reinicios y actualizaciones. Sin entradas, cada lista usa su
 * orden natural ("Por defecto").
 */
@Serializable
data class ManualOrder(
    val liveGroups: Map<String, List<String>> = emptyMap(),
    val liveChannels: Map<String, List<String>> = emptyMap(),
    val vodCategories: Map<String, List<String>> = emptyMap(),
    val vodItems: Map<String, List<String>> = emptyMap(),
)

enum class OrderSection { LIVE_GROUPS, LIVE_CHANNELS, VOD_CATEGORIES, VOD_ITEMS }

/**
 * Aplica un orden guardado a una lista: los elementos conocidos van en el
 * orden manual y los nuevos conservan su orden natural al final.
 */
fun <T> applyManualOrder(items: List<T>, order: List<String>, name: (T) -> String): List<T> {
    if (order.isEmpty()) return items
    val index = order.withIndex().associate { (i, n) -> n to i }
    return items.sortedBy { item -> index[name(item)] ?: Int.MAX_VALUE }
}
