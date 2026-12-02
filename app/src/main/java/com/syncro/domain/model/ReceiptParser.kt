package com.syncro.domain.model

import java.time.LocalDate

/*
 * Leer un ticket: del texto que saca el reconocimiento de texto del móvil (ML Kit, sin red) se busca
 * el total, la fecha y la tienda, y con la tienda la categoría ("MERCADONA" → Supermercado). Es un
 * borrador: el formulario de gasto se abre relleno para revisarlo antes de guardar.
 */

data class ReceiptDraft(val amountCents: Long?, val date: LocalDate?, val merchant: String?, val category: MovementCategory)

private val PRICE = Regex("""(\d{1,5}[.,]\d{2})(?!\d)""")
private val TOTAL_LINE = Regex("""(?i)\b(total(\s+a\s+pagar|\s+compra|\s+eur|\s+€)?|importe(\s+total)?|a\s+pagar|tarjeta|efectivo)\b""")
private val NOT_TOTAL = Regex("""(?i)\b(subtotal|sub-total|iva|base\s+imponible|base|cambio|entregado|descuento|ahorro)\b""")
private val DATE = Regex("""\b(\d{1,2})[/.-](\d{1,2})[/.-](\d{2,4})\b""")
private val NOT_MERCHANT = Regex("""(?i)(factura|ticket|simplificada|cif|nif|tel[eé]fono|tlf|c/|calle|avda|www|http|@|\d{5})""")

fun parseReceipt(text: String, today: LocalDate): ReceiptDraft {
    val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }

    // El total: la línea "TOTAL" (o "IMPORTE", "A PAGAR", "TARJETA"…) con su importe, o la siguiente
    val total = lines.indices.firstNotNullOfOrNull { i ->
        val line = lines[i]
        if (!TOTAL_LINE.containsMatchIn(line) || NOT_TOTAL.containsMatchIn(line)) return@firstNotNullOfOrNull null
        (PRICE.findAll(line).lastOrNull() ?: lines.getOrNull(i + 1)?.let { PRICE.find(it) })?.groupValues?.get(1)
    } ?: PRICE.findAll(text).map { it.groupValues[1] }.maxByOrNull { parseAmountCents(it) ?: 0 }
    val cents = total?.let(::parseAmountCents)?.takeIf { it in 1..MAX_AMOUNT_CENTS }

    val date = DATE.findAll(text).firstNotNullOfOrNull { match ->
        val (d, m, y) = match.destructured
        val year = y.toInt().let { if (it < 100) 2000 + it else it }
        runCatching { LocalDate.of(year, m.toInt(), d.toInt()) }.getOrNull()?.takeIf { !it.isAfter(today) && it.year >= today.year - 1 }
    }

    // La tienda: la primera línea con letras que no sea el tipo de ticket, el CIF o la dirección
    val merchant = lines.take(6).firstOrNull { line ->
        line.count { it.isLetter() } >= 3 && !NOT_MERCHANT.containsMatchIn(line) && PRICE.find(line) == null
    }?.let { it.lowercase().replaceFirstChar { c -> c.titlecase() } }

    val category = suggestMovementCategory(merchant.orEmpty(), MovementType.EXPENSE)
        .takeIf { it != MovementCategory.OTHER_EXPENSE }
        ?: suggestMovementCategory(lines.take(10).joinToString(" "), MovementType.EXPENSE)
    return ReceiptDraft(cents, date, merchant, category)
}
