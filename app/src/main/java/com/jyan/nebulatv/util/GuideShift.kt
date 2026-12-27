package com.jyan.nebulatv.util

import com.jyan.nebulatv.data.model.Program

/**
 * Desfase horario de la guía EPG.
 *
 * Algunos paneles entregan las horas en otra zona (o sin zona). El usuario puede
 * corregirlo desde Ajustes y este es el ÚNICO sitio donde se aplica: parrilla,
 * cabecera y ficha del programa usan siempre el mismo cálculo.
 */
object GuideShift {
    fun apply(list: List<Program>, minutes: Int): List<Program> {
        if (minutes == 0) return list
        val shift = minutes * 60_000L
        return list.map { it.copy(start = it.start + shift, end = it.end + shift) }
    }
}
