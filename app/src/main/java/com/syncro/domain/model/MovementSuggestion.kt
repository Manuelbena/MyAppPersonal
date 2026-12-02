package com.syncro.domain.model

/*
 * Categoría de un ingreso o gasto adivinada por el texto ("30 en gasolina" → Transporte, un ticket
 * de Mercadona → Supermercado). La usan el asistente al apuntar un gasto dicho con palabras y la
 * lectura de tickets. Mismas reglas que [suggestEventCategory]: sin tildes, por palabras enteras,
 * "*" = raíz, gana la que aparece antes.
 */

private val EXPENSE_KEYWORDS: List<Pair<MovementCategory, List<String>>> = listOf(
    MovementCategory.GROCERIES to listOf(
        "supermercado", "comida de casa",
        "super", "supermercado", "mercadona", "lidl", "carrefour", "supermercados dia", "alcampo", "eroski", "aldi", "consum",
        "hipercor", "ahorramas", "bonpreu", "fruteria", "carniceria", "panaderia", "pescaderia", "compra"
    ),
    MovementCategory.RESTAURANTS to listOf(
        "restaurantes", "comer fuera",
        "restaurante", "cena", "comida fuera", "bar", "cafe", "cafeteria", "cañas", "copas", "telepizza",
        "burger*", "mcdonald*", "kfc", "pizzeria", "glovo", "just eat", "uber eats", "desayuno", "menu"
    ),
    MovementCategory.TRANSPORT to listOf(
        "transporte", "coche",
        "gasolina", "gasoil", "diesel", "repsol", "cepsa", "galp", "bp", "parking", "aparcamiento", "taxi",
        "cabify", "uber", "metro", "bus", "autobus", "renfe", "tren", "peaje", "itv", "taller", "abono transporte"
    ),
    MovementCategory.SUBSCRIPTIONS to listOf(
        "suscripciones",
        "netflix", "spotify", "hbo", "hbo max", "disney*", "prime", "amazon prime", "youtube premium", "icloud",
        "google one", "dazn", "filmin", "movistar", "suscripcion*", "chatgpt", "playstation plus", "xbox"
    ),
    MovementCategory.BILLS to listOf(
        "facturas", "recibos",
        "luz", "agua", "gas", "internet", "fibra", "movil", "telefono", "iberdrola", "endesa", "naturgy",
        "vodafone", "orange", "digi", "factura*", "seguro", "comunidad"
    ),
    MovementCategory.HOUSING to listOf("vivienda", "alquiler", "hipoteca", "piso", "casa", "ibi"),
    MovementCategory.HEALTH to listOf(
        "salud",
        "farmacia", "medico", "dentista", "fisio*", "psicolog*", "optica", "gafas", "lentillas", "medicina*"
    ),
    MovementCategory.LEISURE to listOf(
        "ocio", "planes",
        "cine", "concierto", "entradas", "teatro", "museo", "viaje", "hotel", "airbnb", "vuelo", "juego*",
        "fiesta", "festival", "escapada"
    ),
    MovementCategory.SHOPPING to listOf(
        "compras", "caprichos",
        "ropa", "zapatillas", "zara", "primark", "decathlon", "ikea", "amazon", "mediamarkt", "fnac", "regalo*",
        "el corte ingles", "h&m", "pull", "bershka"
    ),
    MovementCategory.EDUCATION to listOf("educacion", "formacion", "curso", "libro*", "academia", "matricula", "clases", "universidad"),
    MovementCategory.SAVINGS to listOf("fondo indexado", "fondo", "inversion", "hucha", "ahorro", "plan de pensiones")
).map { (category, words) -> category to words.map(::normalizeForMatch) }

private val INCOME_KEYWORDS: List<Pair<MovementCategory, List<String>>> = listOf(
    MovementCategory.SALARY to listOf("nomina", "sueldo", "salario"),
    MovementCategory.EXTRA_WORK to listOf("extra", "freelance", "factura", "trabajo", "horas extra"),
    MovementCategory.SALES to listOf("venta", "vendi", "wallapop", "vinted"),
    MovementCategory.REFUNDS to listOf("devolucion", "reembolso", "hacienda", "renta"),
    MovementCategory.GIFTS to listOf("regalo", "bizum de", "me regalaron", "cumpleaños"),
    MovementCategory.INVESTMENTS to listOf("dividendo*", "intereses", "inversion*")
).map { (category, words) -> category to words.map(::normalizeForMatch) }

/** La categoría que sugiere [text] para un movimiento de [type], o "Otros" si no encaja ninguna. */
fun suggestMovementCategory(text: String, type: MovementType): MovementCategory {
    val keywords = if (type == MovementType.EXPENSE) EXPENSE_KEYWORDS else INCOME_KEYWORDS
    return keywords
        .mapNotNull { (category, words) -> words.mapNotNull { firstWordIndex(text, it) }.minOrNull()?.let { category to it } }
        .minByOrNull { it.second }
        ?.first
        ?: MovementCategory.other(type)
}

/** Dónde aparece [word] en [text] como palabra entera (o raíz con "*"), o null. */
private fun firstWordIndex(text: String, word: String): Int? {
    val haystack = normalizeForMatch(text)
    val isStem = word.endsWith("*")
    val needle = word.removeSuffix("*")
    var from = 0
    while (true) {
        val index = haystack.indexOf(needle, from)
        if (index < 0) return null
        val end = index + needle.length
        val startsWord = index == 0 || !haystack[index - 1].isLetterOrDigit()
        val endsWord = isStem || end == haystack.length || !haystack[end].isLetterOrDigit()
        if (startsWord && endsWord) return index
        from = index + 1
    }
}
