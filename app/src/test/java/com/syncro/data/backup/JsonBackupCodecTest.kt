package com.syncro.data.backup

import com.syncro.domain.model.ArgbColor
import com.syncro.domain.model.BackupContent
import com.syncro.domain.model.MAIN_ACCOUNT_ID
import com.syncro.domain.model.SavingsAccount
import com.syncro.domain.model.Budget
import com.syncro.domain.model.InvalidBackupException
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.MovementType
import com.syncro.testutil.aMovement
import com.syncro.testutil.aNote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Plan de pruebas de [JsonBackupCodec] (Robolectric: org.json es de Android).
 *
 * Responsabilidades: guardar y leer una copia sin perder nada. Riesgos: perder datos en el viaje
 * (conceptos nulos, colores, fechas), aceptar un archivo que no es una copia o uno dañado, y
 * romperse con categorías que ya no existen.
 */
@RunWith(RobolectricTestRunner::class)
class JsonBackupCodecTest {

    private val codec = JsonBackupCodec()

    @Test
    fun `una copia se lee exactamente como se guardo`() {
        val content = BackupContent(
            notes = listOf(aNote(id = "n1", title = "Ideas", content = "Línea 1\nLínea \"2\"")),
            movements = listOf(
                aMovement(id = "m1", note = null),
                aMovement(id = "m2", type = MovementType.INCOME, amountCents = 185_000, category = MovementCategory.SALARY, note = "Nómina", repeatsMonthly = true)
            ),
            budgets = listOf(Budget(MovementCategory.GROCERIES, 30_000))
        )

        assertEquals(content, codec.decode(codec.encode(content)))
    }

    @Test
    fun `un archivo que no es una copia de Syncro se rechaza`() {
        listOf("", "hola", "{}", """{"app":"otra"}""", "[1,2]").forEach { text ->
            assertThrows(InvalidBackupException::class.java) { codec.decode(text) }
        }
    }

    @Test
    fun `una copia danada se rechaza entera`() {
        val broken = """{"app":"syncro","movements":[{"id":"m1","type":"EXPENSE","amountCents":100,"category":"GROCERIES","date":"no-es-fecha"}]}"""

        assertThrows(InvalidBackupException::class.java) { codec.decode(broken) }
    }

    @Test
    fun `una categoria que ya no existe pasa a Otros y un presupuesto de ingresos se ignora`() {
        val text = """{"app":"syncro","version":1,
            "movements":[{"id":"m1","type":"EXPENSE","amountCents":100,"category":"RENOMBRADA","date":"2026-10-01","note":null,"repeatsMonthly":false}],
            "budgets":[{"category":"SALARY","limitCents":100},{"category":"LEISURE","limitCents":5000}]}"""

        val content = codec.decode(text)

        assertEquals(MovementCategory.OTHER_EXPENSE, content.movements.single().category)
        assertEquals(listOf(Budget(MovementCategory.LEISURE, 5000)), content.budgets)
        assertEquals(emptyList<Any>(), content.notes)
    }

    // region Cuentas de ahorro

    @Test
    fun `las cuentas y la cuenta de cada movimiento y presupuesto viajan en la copia`() {
        val content = BackupContent(
            notes = emptyList(),
            movements = listOf(aMovement(id = "m1", accountId = "conjunta")),
            budgets = listOf(Budget(MovementCategory.GROCERIES, 30_000, "conjunta")),
            accounts = listOf(
                SavingsAccount(MAIN_ACCOUNT_ID, "Principal", ArgbColor(0xFF10B981)),
                SavingsAccount("conjunta", "Conjunta", ArgbColor(0xFF0EA5E9))
            )
        )

        assertEquals(content, codec.decode(codec.encode(content)))
    }

    @Test
    fun `una copia de antes de las cuentas lo deja todo en la principal`() {
        val text = """{"app":"syncro","version":1,
            "movements":[{"id":"m1","type":"EXPENSE","amountCents":100,"category":"GROCERIES","date":"2026-10-01","note":null,"repeatsMonthly":false}],
            "budgets":[{"category":"LEISURE","limitCents":5000}]}"""

        val content = codec.decode(text)

        assertEquals(MAIN_ACCOUNT_ID, content.movements.single().accountId)
        assertEquals(MAIN_ACCOUNT_ID, content.budgets.single().accountId)
        assertEquals(emptyList<Any>(), content.accounts)
    }

    @Test
    fun `una copia de antes de Entrenos no trae rutinas ni entrenos`() {
        val content = codec.decode("""{"app":"syncro","version":3,"notes":[],"movements":[],"budgets":[]}""")

        assertEquals(emptyList<Any>(), content.routines)
        assertEquals(emptyList<Any>(), content.workouts)
    }

    @Test
    fun `un peso imposible en un entreno se pierde, no la copia entera`() {
        val text = """{"app":"syncro","version":4,"notes":[],"movements":[],"budgets":[],
            "workouts":[{"id":"s","name":"Empuje","routineId":null,"eventId":null,
            "startedAt":"2026-12-01T18:00","finishedAt":"2026-12-01T19:00",
            "exercises":[{"id":"e","name":"Press banca","restSeconds":90,"note":null,
            "sets":[{"weightGrams":99000000,"reps":8,"done":true}]}]}]}"""

        val set = codec.decode(text).workouts.single().exercises.single().sets.single()

        assertEquals(com.syncro.domain.model.WorkoutSet(null, 8, done = true), set)
    }

    @Test
    fun `un entreno que termina antes de empezar es una copia danada`() {
        val text = """{"app":"syncro","version":4,"workouts":[{"id":"s","name":"Empuje",
            "startedAt":"2026-12-01T18:00","finishedAt":"2026-12-01T17:00","exercises":[]}]}"""

        assertThrows(InvalidBackupException::class.java) { codec.decode(text) }
    }

    // endregion
}
