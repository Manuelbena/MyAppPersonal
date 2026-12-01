package com.syncro.maildigest.domain.model

import java.time.Instant

/**
 * Apps de correo cuyos avisos se leen. Gmail viene activada; Outlook y Samsung Email están
 * preparadas y el usuario las activa en Ajustes ([MailDigestSettings.apps]).
 * Al añadir una, añadir también su paquete a `<queries>` en el AndroidManifest del módulo.
 */
enum class MailApp(val packageName: String, val label: String) {
    GMAIL("com.google.android.gm", "Gmail"),
    OUTLOOK("com.microsoft.office.outlook", "Outlook"),
    SAMSUNG_EMAIL("com.samsung.android.email.provider", "Samsung Email");

    companion object {
        fun fromPackage(packageName: String): MailApp? = entries.firstOrNull { it.packageName == packageName }
    }
}

/**
 * Un correo tal y como lo cuenta el aviso de su app: no hay cuerpo completo, solo remitente,
 * asunto y, si el aviso lo trae, un fragmento.
 */
data class MailItem(
    /** Estable para el mismo aviso con el mismo contenido (ver [mailItemId]): así no se guarda dos veces. */
    val id: String,
    val sender: String,
    val subject: String,
    val snippet: String?,
    val receivedAt: Instant,
    val app: MailApp
)

enum class MailCategory {
    /** Pide algo de ti: personas, bancos, trámites, trabajo, facturas, reservas. */
    IMPORTANT,

    /** Conviene saberlo, pero no hay que hacer nada: pedidos, envíos, recibos. */
    TO_KNOW,

    /** Newsletters y promociones: solo se cuentan. */
    IGNORE
}

/** El resumen de las últimas 24 h, en tres grupos. Los correos van del más reciente al más antiguo. */
data class MailDigest(
    val important: List<MailItem>,
    val toKnow: List<MailItem>,
    val ignoredCount: Int,
    /** Una frase con lo esencial (la escribe un [com.syncro.maildigest.domain.repository.MailSummarizer]). */
    val summary: String = ""
) {
    val total: Int get() = important.size + toKnow.size + ignoredCount
    val isEmpty: Boolean get() = total == 0
}

/** Lo que el usuario ha elegido. Desactivado de fábrica: se activa expresamente, tras el aviso de privacidad. */
data class MailDigestSettings(
    val enabled: Boolean = false,
    val apps: Set<MailApp> = setOf(MailApp.GMAIL)
)

/** En qué punto está la función, para que la tarjeta y Ajustes sepan qué ofrecer. */
enum class MailDigestStatus {
    /** Apagada en la app (de fábrica, o la apagó el usuario). */
    DISABLED,

    /** Encendida, pero Android no le da (o le ha quitado) el acceso a las notificaciones. */
    NEEDS_ACCESS,

    /** Leyendo los avisos. */
    READY
}
