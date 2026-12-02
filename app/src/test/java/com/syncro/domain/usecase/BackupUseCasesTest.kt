package com.syncro.domain.usecase

import com.syncro.data.backup.JsonBackupCodec
import com.syncro.domain.model.Budget
import com.syncro.domain.model.InvalidBackupException
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.SavingsTarget
import com.syncro.domain.model.RestoreSummary
import com.syncro.testutil.FakeBudgetRepository
import com.syncro.testutil.FakeSavingsAccountRepository
import com.syncro.testutil.FakeSavingsTargetRepository
import com.syncro.testutil.FakeWorkoutRepository
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertNull
import com.syncro.testutil.FakeMovementRepository
import com.syncro.testutil.FakeNoteRepository
import com.syncro.testutil.aMovement
import com.syncro.testutil.aNote
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Plan: hacer una copia y restaurarla en otro móvil, y exportar el CSV. Riesgos: que restaurar
 * borre lo que ya hay, que duplique lo que ya está, y que un archivo malo deje datos a medias.
 */
@RunWith(RobolectricTestRunner::class) // El formato real de la copia usa org.json
class BackupUseCasesTest {

    private val codec = JsonBackupCodec()

    private class Phone {
        val notes = FakeNoteRepository()
        val movements = FakeMovementRepository()
        val budgets = FakeBudgetRepository()
        val accounts = FakeSavingsAccountRepository(movements, budgets)
        val targets = FakeSavingsTargetRepository()
        val workouts = FakeWorkoutRepository()
    }

    private fun backupOf(phone: Phone) = CreateBackupUseCase(phone.notes, phone.movements, phone.budgets, phone.accounts, phone.targets, phone.workouts, JsonBackupCodec())
    private fun restoreOn(phone: Phone) = RestoreBackupUseCase(phone.notes, phone.movements, phone.budgets, phone.accounts, phone.targets, phone.workouts, codec)

    @Test
    fun `una copia hecha en un movil se recupera entera en otro`() = runTest {
        val old = Phone().apply {
            notes.insertNote(aNote(id = "n1"))
            movements.insertMovement(aMovement(id = "m1"))
            movements.insertMovement(aMovement(id = "m2"))
            budgets.saveBudget(Budget(MovementCategory.GROCERIES, 30_000))
        }
        val new = Phone()

        val result = restoreOn(new)(backupOf(old)())

        assertEquals(RestoreSummary(notes = 1, movements = 2, budgets = 1), result.getOrThrow())
        assertEquals(old.movements.movements.value, new.movements.movements.value)
        assertEquals(old.notes.notes.value, new.notes.notes.value)
        assertEquals(old.budgets.budgets.value, new.budgets.budgets.value)
    }

    @Test
    fun `los objetivos de ahorro y lo apartado para ellos viajan en la copia`() = runTest {
        val old = Phone().apply {
            targets.saveTarget(SavingsTarget("pc", "PC nuevo", 120_000, "💻"))
            movements.insertMovement(aMovement(id = "fondo", category = MovementCategory.SAVINGS).copy(targetId = "pc"))
        }
        val new = Phone()

        restoreOn(new)(backupOf(old)())

        assertEquals(listOf("PC nuevo"), new.targets.getAllTargets().map { it.name })
        assertEquals("pc", new.movements.movements.value.getValue("fondo").targetId)
    }

    @Test
    fun `lo apartado para un objetivo que no viene en la copia queda como ahorro sin objetivo`() = runTest {
        val text = backupOf(Phone().apply {
            movements.insertMovement(aMovement(id = "fondo", category = MovementCategory.SAVINGS).copy(targetId = "no-existe"))
        })()
        val new = Phone()

        restoreOn(new)(text)

        assertEquals(null, new.movements.movements.value.getValue("fondo").targetId)
    }

    @Test
    fun `las rutinas y los entrenos terminados viajan en la copia, el que esta en curso no`() = runTest {
        val started = LocalDateTime.of(2026, 12, 1, 18, 0)
        val bench = WorkoutExercise("e1", "Press banca", listOf(WorkoutSet(62_500, 8, done = true), WorkoutSet(null, 10)), restSeconds = 120, note = "Agarre cerrado")
        val routine = WorkoutRoutine("r", "Empuje", listOf(bench.copy(sets = listOf(WorkoutSet(reps = 8)))))
        val done = WorkoutSession("s1", "Empuje", "r", "ev", started, started.plusHours(1), listOf(bench))
        val running = WorkoutSession("s2", "Pierna", null, null, started.plusDays(1), null, listOf(bench.copy(id = "e2")))
        val old = Phone().apply {
            workouts.saveRoutine(routine)
            workouts.saveSession(done)
            workouts.saveSession(running)
        }
        val new = Phone()

        val summary = restoreOn(new)(backupOf(old)()).getOrThrow()

        assertEquals(1, summary.routines)
        assertEquals(1, summary.workouts)
        assertEquals(listOf(routine), new.workouts.observeRoutines().first())
        assertEquals(listOf(done), new.workouts.observeHistory().first())
        assertNull(new.workouts.observeActiveSession().first())
    }

    @Test
    fun `restaurar no pisa el entreno en curso aunque coincida el id`() = runTest {
        val started = LocalDateTime.of(2026, 12, 1, 18, 0)
        val finished = WorkoutSession("s", "Empuje", null, null, started, started.plusHours(1), emptyList())
        val old = Phone().apply { workouts.saveSession(finished) }
        val new = Phone().apply { workouts.saveSession(finished.copy(finishedAt = null, name = "En curso")) }

        val summary = restoreOn(new)(backupOf(old)()).getOrThrow()

        assertEquals(0, summary.workouts)
        assertEquals("En curso", new.workouts.observeActiveSession().first()?.name)
    }

    @Test
    fun `restaurar no borra lo que ya hay ni duplica lo que coincide`() = runTest {
        val old = Phone().apply { movements.insertMovement(aMovement(id = "m1", amountCents = 1_000)) }
        val phone = Phone().apply {
            movements.insertMovement(aMovement(id = "m1", amountCents = 999))
            movements.insertMovement(aMovement(id = "solo-aqui"))
        }

        restoreOn(phone)(backupOf(old)())

        assertEquals(setOf("m1", "solo-aqui"), phone.movements.movements.value.keys)
        // Lo que coincide se actualiza con lo de la copia
        assertEquals(1_000L, phone.movements.movements.value.getValue("m1").amountCents)
    }

    @Test
    fun `un archivo que no es una copia no toca nada`() = runTest {
        val phone = Phone().apply { movements.insertMovement(aMovement(id = "m1")) }

        val result = restoreOn(phone)("esto no es una copia")

        assertTrue(result.exceptionOrNull() is InvalidBackupException)
        assertEquals(setOf("m1"), phone.movements.movements.value.keys)
    }

    @Test
    fun `el CSV lleva todos los movimientos`() = runTest {
        val phone = Phone().apply {
            movements.insertMovement(aMovement(id = "m1"))
            movements.insertMovement(aMovement(id = "m2"))
        }

        val lines = ExportMovementsCsvUseCase(phone.movements, phone.accounts)().lines().filter { it.isNotBlank() }

        assertEquals(3, lines.size) // Cabecera + 2
    }
}
