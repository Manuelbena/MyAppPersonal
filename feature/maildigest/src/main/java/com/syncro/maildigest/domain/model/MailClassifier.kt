package com.syncro.maildigest.domain.model

import java.text.Normalizer
import java.util.Locale

/*
 * Clasificación por reglas: palabras clave y remitentes, sin IA y sin conexión. Solo hay remitente
 * (el nombre que muestra el aviso, no la dirección), asunto y fragmento.
 *
 * Orden: ante la duda, que un correo importante no se pierda.
 *  1. Algo que pide acción (factura, cita previa, código de verificación, reserva…) → importante.
 *  2. Promoción o newsletter → ignorar (aunque venga del banco: "10 % de descuento" no pide nada).
 *  3. Bancos y administración → importante.
 *  4. Pedidos, envíos y recibos → para saber.
 *  5. Parece una persona ("Ana García") → importante.
 *  6. El resto (empresas que avisan de algo) → para saber.
 *
 * Las palabras se buscan sin tildes ni mayúsculas y enteras; "*" al final = cualquier terminación.
 */

fun classifyMail(item: MailItem): MailCategory {
    val sender = item.sender.normalized()
    val content = listOfNotNull(item.subject, item.snippet).joinToString(" ").normalized()
    val all = "$sender $content"
    return when {
        ACTION_KEYWORDS.matchesAny(all) -> MailCategory.IMPORTANT
        PROMO_KEYWORDS.matchesAny(all) || PROMO_SENDERS.matchesAny(sender) -> MailCategory.IGNORE
        IMPORTANT_SENDERS.matchesAny(sender) -> MailCategory.IMPORTANT
        TO_KNOW_KEYWORDS.matchesAny(all) || TO_KNOW_SENDERS.matchesAny(sender) -> MailCategory.TO_KNOW
        looksLikePerson(item.sender) -> MailCategory.IMPORTANT
        else -> MailCategory.TO_KNOW
    }
}

/**
 * Un nombre de persona: de 2 a 5 palabras que empiezan por mayúscula (salvo partículas como "de" o
 * "la"), sin números ni palabras de empresa ("Ana García", "María de la Fuente"; no "Equipo de
 * Notion" ni "Amazon.es"). Una sola palabra ("Duolingo") suele ser una marca, así que no cuenta,
 * salvo en la lista de un hilo de Gmail ("Ana, Luis"), que son personas.
 */
internal fun looksLikePerson(sender: String): Boolean {
    val names = sender.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (names.isEmpty() || sender == UNKNOWN_SENDER) return false
    val minWords = if (names.size > 1) 1 else 2
    return names.all { name ->
        val words = name.split(' ').filter { it.isNotEmpty() }
        words.size in minWords..5 &&
            words.all { word ->
                (word.first().isUpperCase() || word in NAME_PARTICLES) && word.all { it.isLetter() || it == '-' || it == '\'' }
            } &&
            words.any { it.first().isUpperCase() } &&
            !COMPANY_WORDS.matchesAny(name.normalized())
    }
}

private val NAME_PARTICLES = setOf("de", "del", "la", "las", "los", "y", "i", "van", "von", "da", "di", "dos")

private fun String.normalized(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(DIACRITICS, "")

private val DIACRITICS = Regex("""\p{Mn}+""")

/** Lista de palabras como una sola expresión regular. */
private class Keywords(vararg words: String) {
    private val regex = Regex(
        words.joinToString("|") { word ->
            val stem = word.endsWith("*")
            val body = Regex.escape(word.removeSuffix("*").normalized())
            if (stem) """\b$body\w*""" else """\b$body\b"""
        }
    )

    fun matchesAny(text: String): Boolean = regex.containsMatchIn(text)
}

private val ACTION_KEYWORDS = Keywords(
    // Facturas y pagos
    "factura*", "pago pendiente", "impago", "vencimiento", "vence", "domiciliacion devuelta", "recibo devuelto",
    "adeudo", "deuda", "transferencia recibida",
    // Trámites
    "cita previa", "tu cita", "notificacion electronica", "sede electronica", "certificado", "requerimiento",
    "hacienda", "agencia tributaria", "aeat", "seguridad social", "dgt", "multa", "sancion", "renta",
    "contrato", "firma*", "documentacion", "plazo", "urgente", "accion requerida", "action required",
    // Seguridad de la cuenta
    "alerta de seguridad", "security alert", "contrasena", "password",
    "inicio de sesion", "nuevo dispositivo",
    // Trabajo
    "reunion", "entrevista", "meeting", "nomina", "propuesta", "presupuesto",
    // Reservas
    "reserva*", "booking", "check-in", "tarjeta de embarque", "boarding pass", "vuelo", "billete*", "confirmacion de cita"
)

private val PROMO_KEYWORDS = Keywords(
    "newsletter", "boletin", "promocion*", "promo", "oferta*", "descuento*", "rebaja*", "cupon*", "black friday",
    "cyber monday", "sorteo", "gana un", "ganador*", "no te pierdas", "ultimos dias", "ultima oportunidad", "solo hoy",
    "webinar", "novedades", "te echamos de menos", "dto", "gratis", "deal*", "unsubscribe", "darte de baja"
)

private val PROMO_SENDERS = Keywords("newsletter", "noticias", "marketing", "promociones", "news", "digest", "comunidad")

private val IMPORTANT_SENDERS = Keywords(
    // Bancos
    "banco", "bank", "santander", "bbva", "caixabank", "la caixa", "sabadell", "bankinter", "ing", "unicaja",
    "cajamar", "kutxabank", "abanca", "openbank", "ibercaja", "evo banco", "revolut", "n26", "imagin", "bizum",
    // Administración
    "hacienda", "agencia tributaria", "seguridad social", "dgt", "ayuntamiento", "junta de", "gobierno", "sepe",
    "ministerio", "notificaciones", "cl@ve", "correos notificaciones"
)

private val TO_KNOW_KEYWORDS = Keywords(
    "pedido*", "envio", "enviado", "en camino", "en reparto", "entrega*", "entregado", "paquete", "seguimiento",
    "recibo", "ticket", "tu compra", "compra", "devolucion", "reembolso", "suscripcion", "renovacion", "order", "shipped",
    "delivery", "receipt"
)

private val TO_KNOW_SENDERS = Keywords(
    "amazon", "aliexpress", "shein", "zalando", "correos", "seur", "mrw", "gls", "dhl", "ups", "nacex", "glovo",
    "just eat", "uber", "cabify", "paypal", "netflix", "spotify", "apple", "google", "wallapop", "vinted", "temu"
)

/** Palabras que delatan a una empresa o un buzón automático en el nombre del remitente. */
private val COMPANY_WORDS = Keywords(
    "equipo", "team", "info", "soporte", "support", "servicio", "atencion", "cliente*", "no-reply", "noreply",
    "notificacion*", "notification*", "alerta*", "s.a", "s.l", "inc", "ltd", "store", "tienda", "shop", "club",
    "app", "admin", "hola", "hello"
)