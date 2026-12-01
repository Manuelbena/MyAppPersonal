package com.syncro.domain.usecase

import com.syncro.domain.model.InvalidSavingsTargetException
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.SavingsTarget
import com.syncro.domain.model.targetProgress
import com.syncro.testutil.DAY
import com.syncro.testutil.FakeMovementRepository
import com.syncro.testutil.FakeSavingsTargetRepository
import com.syncro.testutil.aMovement
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.ZoneOffset

/**
 * Objetivos de ahorro: lo apartado para cada uno y cómo se crean y borran.
 * Riesgos: sumar aportaciones que aún no han llegado, contar una mensual una sola vez, contar
 * gastos que no son ahorro, y que borrar un objetivo se lleve por delante el dinero apuntado.
 */
class SavingsTargetUseCasesTest {

    private val movements = FakeMovementRepository()
    private val targets = FakeSavingsTargetRepository()
    private val clock = Clock.fixed(DAY.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC)
    private val pc = SavingsTarget("pc", "PC nuevo", 120_000, "💻")

    @Test
    fun `lo apartado suma las aportaciones al objetivo hasta hoy, cada mes la mensual`() {
        val contributions = listOf(
            aMovement(id = "a", amountCents = 20_000, category = MovementCategory.SAVINGS, date = DAY.minusMonths(1)).copy(targetId = "pc"),
            // Mensual desde hace dos meses: este mes, el pasado y el anterior = 3 × 50 €
            aMovement(id = "b", amountCents = 5_000, category = MovementCategory.SAVINGS, date = DAY.minusMonths(2), repeatsMonthly = true).copy(targetId = "pc"),
            // Aún no ha llegado
            aMovement(id = "c", amountCents = 99_000, category = MovementCategory.SAVINGS, date = DAY.plusDays(3)).copy(targetId = "pc"),
            // Sin objetivo: es ahorro, pero no de este
            aMovement(id = "d", amountCents = 10_000, category = MovementCategory.SAVINGS, date = DAY)
        )

        val progress = targetProgress(listOf(pc), contributions, DAY).single()

        assertEquals(35_000L, progress.savedCents)
        assertEquals(85_000L, progress.remainingCents)
        assertEquals(29, progress.percent)
        assertEquals(false, progress.reached)
    }

    @Test
    fun `pasarse de la meta lo da por conseguido sin pasar del 100 por cien`() {
        val contributions = listOf(aMovement(amountCents = 130_000, category = MovementCategory.SAVINGS, date = DAY).copy(targetId = "pc"))

        val progress = targetProgress(listOf(pc), contributions, DAY).single()

        assertTrue(progress.reached)
        assertEquals(100, progress.percent)
        assertEquals(0L, progress.remainingCents)
    }

    @Test
    fun `se observa con lo apartado y un gasto que no es ahorro no se guarda con objetivo`() = runTest {
        targets.saveTarget(pc)
        val save = SaveMovementUseCase(movements)
        save(com.syncro.domain.model.MovementType.EXPENSE, 30_000, MovementCategory.SAVINGS, DAY, "Fondo", false, targetId = "pc")
        save(com.syncro.domain.model.MovementType.EXPENSE, 4_000, MovementCategory.GROCERIES, DAY, "Súper", false, targetId = "pc")

        val progress = ObserveSavingsTargetsUseCase(targets, movements, clock)().first().single()

        assertEquals(30_000L, progress.savedCents)
        assertNull(movements.movements.value.values.single { it.category == MovementCategory.GROCERIES }.targetId)
    }

    @Test
    fun `un objetivo necesita nombre y una meta mayor que 0`() = runTest {
        val save = SaveSavingsTargetUseCase(targets)

        assertTrue(save("  ", 10_000, "💻").exceptionOrNull() is InvalidSavingsTargetException)
        assertTrue(save("PC", 0, "💻").exceptionOrNull() is InvalidSavingsTargetException)
        assertTrue(targets.targets.value.isEmpty())

        val created = save("pc nuevo", 120_000, "💻").getOrThrow()
        assertEquals("Pc nuevo", created.name)
        assertEquals(listOf(created), targets.getAllTargets())
    }

    @Test
    fun `borrar un objetivo no borra lo apartado, sigue siendo ahorro sin objetivo`() = runTest {
        targets.saveTarget(pc)
        movements.insertMovement(aMovement(id = "fondo", category = MovementCategory.SAVINGS).copy(targetId = "pc"))

        DeleteSavingsTargetUseCase(targets, movements)("pc")

        assertTrue(targets.targets.value.isEmpty())
        val kept = movements.movements.value.getValue("fondo")
        assertEquals(MovementCategory.SAVINGS, kept.category)
        assertNull(kept.targetId)
    }
}
