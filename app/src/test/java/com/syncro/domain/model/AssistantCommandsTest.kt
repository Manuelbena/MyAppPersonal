package com.syncro.domain.model

import com.syncro.domain.model.AssistantCommand.AddMovement
import com.syncro.domain.model.AssistantCommand.AskAgenda
import com.syncro.domain.model.AssistantCommand.AskMoney
import com.syncro.domain.model.AssistantCommand.AskWhen
import com.syncro.domain.model.AssistantCommand.CreateEvent
import com.syncro.domain.model.AssistantCommand.CreateTask
import com.syncro.domain.model.AssistantCommand.Move
import com.syncro.domain.model.AssistantCommand.SearchNotes
import com.syncro.testutil.DAY
import com.syncro.testutil.at
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Plan de pruebas del intérprete de frases del asistente (reglas en español, sin IA).
 *
 * Responsabilidades: distinguir crear (tarea si no hay hora, evento si la hay), apuntar un gasto o
 * ingreso, mover, y las preguntas (agenda, dinero, cuándo, notas); leer fechas ("mañana", "el
 * jueves", "el 3 de octubre", "ayer") y horas ("a las 5" = 17:00, "y media", "de 9 a 11", "de la
 * noche"), importes con coma y miles; dejar un título limpio.
 *
 * Riesgos: "mañana" de "de la mañana" tomado como fecha, un importe leído como día, una pregunta
 * que no entiende convertida en tarea, un gasto de "el lunes" puesto en el lunes que viene.
 */
class AssistantCommandsTest {

    // DAY es sábado 26 de septiembre de 2026
    private val now = DAY.atTime(10, 0)
    private fun parse(text: String) = parseCommand(text, now)

    @Test
    fun `con hora es un evento con su categoria, y a las 5 es por la tarde`() {
        assertEquals(
            CreateEvent("Dentista", DAY.plusDays(1), at("17:00"), DAY.plusDays(1), at("18:00"), "Salud"),
            parse("mañana dentista a las 5")
        )
        assertEquals(
            CreateEvent("Llamar a mamá", LocalDate.of(2026, 9, 28), at("10:30"), LocalDate.of(2026, 9, 28), at("11:30"), "Personal"),
            parse("Recuérdame llamar a mamá el lunes a las 10 y media")
        )
        assertEquals(
            CreateEvent("Reunión", LocalDate.of(2026, 10, 3), at("09:00"), LocalDate.of(2026, 10, 3), at("11:00"), "Trabajo"),
            parse("Reunión de 9 a 11 el 3 de octubre")
        )
        assertEquals(at("21:00"), (parse("Cena con Ana a las 9 de la noche") as CreateEvent).start)
        assertEquals(at("09:00"), (parse("mañana a las 9 de la mañana desayuno con Leo") as CreateEvent).start)
        assertEquals(DAY.plusDays(1), (parse("mañana a las 9 de la mañana desayuno con Leo") as CreateEvent).date)
    }

    @Test
    fun `sin hora es una tarea, de hoy si no se dice el dia`() {
        assertEquals(CreateTask("Comprar pilas", LocalDate.of(2026, 10, 2)), parse("Comprar pilas el viernes"))
        assertEquals(CreateTask("Llamar al seguro", DAY), parse("tengo que llamar al seguro"))
        assertEquals(CreateTask("Renovar el DNI", DAY.plusDays(2)), parse("Renovar el DNI pasado mañana"))
        // "El jueves" dicho un jueves es el de la semana que viene
        assertEquals(LocalDate.of(2026, 10, 3), (parseCommand("Ir al banco el sábado", now) as CreateTask).date)
    }

    @Test
    fun `un gasto o ingreso dicho con palabras`() {
        assertEquals(AddMovement(MovementType.EXPENSE, 1250, MovementCategory.GROCERIES, DAY, "Súper"), parse("gasté 12,50 en el súper"))
        assertEquals(
            AddMovement(MovementType.EXPENSE, 3000, MovementCategory.TRANSPORT, DAY.minusDays(1), "Gasolina"),
            parse("ayer pagué 30 € de gasolina")
        )
        assertEquals(
            AddMovement(MovementType.INCOME, 185_000, MovementCategory.SALARY, DAY, "Nómina"),
            parse("me han pagado la nómina 1.850 €")
        )
        // Un gasto de "el lunes" es el lunes pasado
        assertEquals(LocalDate.of(2026, 9, 21), (parse("el lunes gasté 20 en el cine") as AddMovement).date)
        // "Pagar" sin importe es algo por hacer
        assertTrue(parse("Pagar el alquiler el 1 de octubre") is CreateTask)
    }

    @Test
    fun `mover lo de algo a otro dia`() {
        assertEquals(Move("banco", LocalDate.of(2026, 10, 1)), parse("pasa lo del banco al jueves"))
        assertEquals(Move("dentista", DAY.plusDays(1)), parse("Mueve el dentista a mañana"))
    }

    @Test
    fun `las preguntas se contestan, no se apuntan`() {
        assertEquals(AskAgenda(DAY.plusDays(1)), parse("¿Qué tengo mañana?"))
        assertEquals(AskAgenda(DAY), parse("que tengo que hacer hoy"))
        assertEquals(
            AskMoney(MovementType.EXPENSE, MovementCategory.LEISURE, LocalDate.of(2025, 10, 1), LocalDate.of(2025, 10, 31), "en octubre de 2025"),
            parse("¿Cuánto gasté en ocio en octubre?")
        )
        assertEquals(
            AskMoney(MovementType.EXPENSE, null, LocalDate.of(2026, 9, 1), DAY, "este mes"),
            parse("¿cuánto he gastado este mes?")
        )
        assertEquals(AskWhen("dentista", past = true), parse("¿Cuándo fui al dentista?"))
        assertEquals(AskWhen("dentista", past = false), parse("¿cuándo tengo el dentista?"))
        assertEquals(SearchNotes("piso"), parse("¿Qué apunté sobre el piso?"))
    }

    @Test
    fun `lo que no entiende no se convierte en nada`() {
        assertTrue(parse("¿Qué tiempo hace?") is AssistantCommand.Unknown)
        assertTrue(parse("   ") is AssistantCommand.Unknown)
        assertTrue(parse("mañana a las 5") is AssistantCommand.Unknown)
    }

    @Test
    fun `los importes se leen con coma, punto y miles`() {
        assertEquals(1250L, parseAmountCents("12,50"))
        assertEquals(1250L, parseAmountCents("12.5"))
        assertEquals(120_000L, parseAmountCents("1.200"))
        assertEquals(120_050L, parseAmountCents("1.200,50"))
    }

    // Regresión: "(?U)" funcionaba en los tests (JVM) pero el motor de regex de Android (ICU) no lo
    // acepta y el chat del asistente se cerraba al abrirse. El límite de palabra va escrito a mano
    @Test
    fun `las expresiones no usan banderas que Android no entiende y aun asi respetan las tildes`() {
        val regex = rx("""\bgast[ée]\b""")

        assertTrue("(?U" !in regex.pattern)
        assertTrue(regex.containsMatchIn("ayer gasté 30"))
        assertTrue(!regex.containsMatchIn("gastéis"))
    }

    // Regresión: el dictado convirtió "Gasté en el súper 50 €" en "Gasteine Super 50 €" y, sin el
    // verbo, se propuso como tarea. Con euros y sin "recuérdame / tengo que" es un gasto
    @Test
    fun `con euros es un gasto aunque el dictado se coma el verbo, salvo que sea algo por hacer`() {
        val dictated = parse("Gasteine Super 50 € en la conjunta") as AddMovement
        assertEquals(5000L, dictated.amountCents)
        assertEquals(MovementCategory.GROCERIES, dictated.category)
        assertEquals("Gasteine Super en la conjunta", dictated.note)

        assertTrue(parse("Tengo que pagar 50 € de la luz") is CreateTask)
        assertTrue(parse("Recuérdame devolver 20 euros a Ana") is CreateTask)
    }

    @Test
    fun `una tarea dicha en voz alta lleva su dia o el que se esta mirando`() {
        val viewing = DAY.plusDays(3)

        assertEquals("Comprar pilas" to LocalDate.of(2026, 10, 2), spokenTask("comprar pilas el viernes", DAY, viewing))
        assertEquals("Llamar al seguro" to DAY.plusDays(1), spokenTask("Recuérdame llamar al seguro mañana", DAY, viewing))
        assertEquals("Regar las plantas" to viewing, spokenTask("regar las plantas", DAY, viewing))
        // Las tareas solo tienen día: la hora se queda en el título
        assertEquals("Llamar a mamá a las 5" to viewing, spokenTask("llamar a mamá a las 5", DAY, viewing))
        assertEquals(null, spokenTask("mañana", DAY, viewing))
    }

    @Test
    fun `al micro de Inicio con hora o lugar es un evento, con solo un titulo una tarea`() {
        val viewing = DAY.plusDays(3)

        assertEquals(SpokenItem.Task("Comprar pilas", LocalDate.of(2026, 10, 2)), spokenItem("comprar pilas el viernes", DAY, viewing))
        assertEquals(
            SpokenItem.Event("Dentista", DAY.plusDays(1), at("17:00"), DAY.plusDays(1), at("18:00"), null, "Salud"),
            spokenItem("dentista mañana a las 5", DAY, viewing)
        )
        // Solo el lugar: de todo el día, en el día que se mira
        assertEquals(
            SpokenItem.Event("Cena", viewing, java.time.LocalTime.MIDNIGHT, viewing, java.time.LocalTime.MIDNIGHT, "Casa de Ana", "Ocio"),
            spokenItem("cena en casa de Ana", DAY, viewing)
        )
        assertEquals("Mercadona", (spokenItem("compra semanal en Mercadona a las 7", DAY, viewing) as SpokenItem.Event).location)
        // "en" sin un sitio detrás no es un lugar
        assertTrue(spokenItem("terminar el libro en serio", DAY, viewing) is SpokenItem.Task)
    }
}
