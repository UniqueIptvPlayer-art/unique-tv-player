package com.jyan.nebulatv.data

/**
 * Campos Xtream que aceptan texto pegado o arrastrado.
 *
 * Vive en la capa de datos (sin tipos de Android) para que la lógica de
 * reparto y de persistencia se pueda probar con JVM puro y sea exactamente la
 * misma que usa la pantalla de listas.
 */
enum class CredentialField { SERVER, USER, PASSWORD }

/** Rectángulo en coordenadas de ventana, sin depender de android.graphics. */
data class DropBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom

    val area: Float get() = ((right - left).coerceAtLeast(0f)) * ((bottom - top).coerceAtLeast(0f))

    val isValid: Boolean get() = right > left && bottom > top
}

/** Resultado de aplicar un texto soltado: valores por campo y si era un bloque. */
data class CredentialAssignment(
    val values: Map<CredentialField, String>,
    val block: Boolean = false,
    val changed: Boolean = false,
)

/** Copia persistible de las credenciales; nunca incluye marcas ni cabeceras. */
data class CredentialSnapshot(
    val server: String = "",
    val username: String = "",
    val password: String = "",
) {
    /** Nunca se imprime la contraseña. */
    override fun toString(): String = "CredentialSnapshot(server=$server, username=$username, password=***)"
}

/**
 * Borrador de credenciales Xtream.
 *
 * [applyDrop] es la única ruta que usa la interfaz para pegar/arrastrar:
 * - Un bloque con dos o más componentes (servidor, usuario, contraseña) se
 *   reparte entre todos los campos que se hayan podido identificar.
 * - Un único dato se escribe EXCLUSIVAMENTE en el campo de destino.
 * - Un texto vacío no modifica nada.
 */
data class CredentialDraft(
    val server: String = "",
    val username: String = "",
    val password: String = "",
) {
    /** Nunca se imprime la contraseña. */
    override fun toString(): String = "CredentialDraft(server=$server, username=$username, password=***)"

    fun valueOf(field: CredentialField): String = when (field) {
        CredentialField.SERVER -> server
        CredentialField.USER -> username
        CredentialField.PASSWORD -> password
    }

    fun applyDrop(raw: String, target: CredentialField): CredentialAssignment {
        val text = raw.trim()
        if (text.isEmpty()) return CredentialAssignment(emptyMap(), block = false, changed = false)
        val parsed = XtreamCredentialsParser.parse(text)
        val values: Map<CredentialField, String>
        val block: Boolean
        if (parsed.componentCount >= 2) {
            val map = LinkedHashMap<CredentialField, String>()
            if (parsed.server.isNotBlank()) map[CredentialField.SERVER] = parsed.server
            if (parsed.username.isNotBlank()) map[CredentialField.USER] = parsed.username
            if (parsed.password.isNotBlank()) map[CredentialField.PASSWORD] = parsed.password
            values = map
            block = true
        } else {
            values = mapOf(target to text)
            block = false
        }
        val changed = values.any { (field, value) -> valueOf(field) != value }
        return CredentialAssignment(values, block, changed)
    }

    fun with(values: Map<CredentialField, String>): CredentialDraft = copy(
        server = values[CredentialField.SERVER] ?: server,
        username = values[CredentialField.USER] ?: username,
        password = values[CredentialField.PASSWORD] ?: password,
    )

    fun snapshot(): CredentialSnapshot = CredentialSnapshot(server, username, password)

    companion object {
        fun from(snapshot: CredentialSnapshot): CredentialDraft =
            CredentialDraft(snapshot.server, snapshot.username, snapshot.password)
    }
}

/** Lógica pura de selección de campo por coordenadas (testeable sin Android). */
object CredentialDrop {
    /**
     * Campo cuyo rectángulo contiene el punto. Si varios se solapan gana el
     * más pequeño (el campo real, no un contenedor padre).
     */
    fun fieldAt(x: Float, y: Float, boxes: Map<CredentialField, DropBox>): CredentialField? =
        boxes.entries
            .filter { it.value.isValid && it.value.contains(x, y) }
            .minByOrNull { it.value.area }
            ?.key
}

/**
 * Registro que conecta el arrastre nativo de Android (interceptado en la raíz
 * de la actividad) con los campos Compose y sus posiciones reales en pantalla.
 *
 * La actividad entrega el texto soltado y las coordenadas; aquí se decide el
 * campo y se aplica. No conoce credenciales concretas ni registra su contenido.
 */
object CredentialDropRouter {
    private val boxes = LinkedHashMap<CredentialField, DropBox>()
    @Volatile
    private var apply: ((String, CredentialField) -> Unit)? = null

    fun register(field: CredentialField, box: DropBox) {
        if (box.isValid) boxes[field] = box
    }

    fun unregister(field: CredentialField) {
        boxes.remove(field)
    }

    fun clearFields() = boxes.clear()

    fun attach(callback: (String, CredentialField) -> Unit) {
        apply = callback
    }

    fun detach() {
        apply = null
    }

    fun isAttached(): Boolean = apply != null

    fun fieldAt(x: Float, y: Float): CredentialField? = CredentialDrop.fieldAt(x, y, boxes)

    /**
     * True solo si hay un campo Xtream bajo el punto y la pantalla está
     * escuchando: en ese caso la actividad consume el evento y evita que el
     * campo de texto lo descarte.
     */
    fun handleDrop(x: Float, y: Float, text: String): Boolean {
        if (text.isBlank()) return false
        val field = fieldAt(x, y) ?: return false
        val callback = apply ?: return false
        callback(text, field)
        return true
    }

    /** Fallback cuando el drop cae fuera de una casilla concreta (coords inter-ventana). */
    fun handleLooseDrop(text: String): Boolean {
        if (text.isBlank()) return false
        val callback = apply ?: return false
        val available = boxes.keys.toSet()
        if (available.isEmpty()) return false
        val target = when {
            XtreamCredentialsParser.parse(text).componentCount >= 2 -> CredentialField.SERVER
            available.size == 1 -> available.first()
            CredentialField.SERVER in available -> CredentialField.SERVER
            else -> available.first()
        }
        callback(text, target)
        return true
    }
}
