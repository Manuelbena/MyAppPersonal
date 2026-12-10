package com.syncro.data.backup

import com.syncro.domain.model.ArgbColor
import com.syncro.domain.model.BackupContent
import com.syncro.domain.model.Budget
import com.syncro.domain.model.InvalidBackupException
import com.syncro.domain.model.Movement
import com.syncro.domain.model.MovementCategory
import com.syncro.domain.model.MovementType
import com.syncro.domain.model.MAIN_ACCOUNT_ID
import com.syncro.domain.model.SavingsAccount
import com.syncro.domain.model.SavingsTarget
import com.syncro.domain.model.DEFAULT_TARGET_EMOJI
import com.syncro.domain.model.SyncroItem
import com.syncro.domain.model.WorkoutExercise
import com.syncro.domain.model.WorkoutRoutine
import com.syncro.domain.model.WorkoutSession
import com.syncro.domain.model.WorkoutSet
import com.syncro.domain.model.DEFAULT_REST_SECONDS
import com.syncro.domain.model.MAX_REPS
import com.syncro.domain.model.MAX_CARDIO_SECONDS
import com.syncro.domain.model.MAX_METERS
import com.syncro.domain.model.MAX_WEIGHT_GRAMS
import com.syncro.domain.repository.BackupCodec
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * La copia de seguridad en JSON:
 * {"app":"syncro","version":4,"notes":[…],"accounts":[…],"movements":[…],"budgets":[…],"targets":[…],
 *  "routines":[…],"workouts":[…]}
 *
 * La versión 1 (antes de las cuentas de ahorro) no tiene "accounts" ni "accountId": todo va a la
 * cuenta principal. La versión 2 (antes de los objetivos de ahorro) no tiene "targets" ni "targetId", y
 * la 3 (antes de Entrenos) no tiene "routines" ni "workouts".
 *
 * Al leer se perdona lo que se pueda (una categoría que ya no existe va a "Otros", un presupuesto
 * de ingresos se ignora), pero un archivo que no es de Syncro se rechaza entero.
 */
class JsonBackupCodec @Inject constructor() : BackupCodec {

    override fun encode(content: BackupContent): String = JSONObject()
        .put("app", APP)
        .put("version", VERSION)
        .put("notes", JSONArray(content.notes.map { it.toJson() }))
        .put("accounts", JSONArray(content.accounts.map { it.toJson() }))
        .put("movements", JSONArray(content.movements.map { it.toJson() }))
        .put("budgets", JSONArray(content.budgets.map { it.toJson() }))
        .put("targets", JSONArray(content.targets.map { it.toJson() }))
        .put("routines", JSONArray(content.routines.map { it.toJson() }))
        .put("workouts", JSONArray(content.workouts.map { it.toJson() }))
        .toString(2)

    override fun decode(text: String): BackupContent = try {
        val root = JSONObject(text)
        if (root.optString("app") != APP) throw InvalidBackupException()
        BackupContent(
            notes = root.optJSONArray("notes").objects().map { it.toNote() },
            movements = root.optJSONArray("movements").objects().map { it.toMovement() },
            budgets = root.optJSONArray("budgets").objects().mapNotNull { it.toBudget() },
            accounts = root.optJSONArray("accounts").objects().map { it.toAccount() },
            targets = root.optJSONArray("targets").objects().map { it.toTarget() },
            routines = root.optJSONArray("routines").objects().map { it.toRoutine() },
            workouts = root.optJSONArray("workouts").objects().map { it.toWorkout() }
        )
    } catch (e: InvalidBackupException) {
        throw e
    } catch (e: JSONException) {
        throw InvalidBackupException()
    } catch (e: RuntimeException) {
        // Fechas, tipos o importes que no se pueden leer: el archivo está dañado
        throw InvalidBackupException()
    }

    private fun SyncroItem.Note.toJson() = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("content", content)
        .put("color", color.argb)
        .put("createdAt", createdAt.toString())

    private fun JSONObject.toNote() = SyncroItem.Note(
        id = getString("id").also { require(it.isNotBlank()) },
        title = getString("title"),
        content = getString("content"),
        color = ArgbColor(getInt("color")),
        createdAt = LocalDateTime.parse(getString("createdAt"))
    )

    private fun Movement.toJson() = JSONObject()
        .put("id", id)
        .put("type", type.name)
        .put("amountCents", amountCents)
        .put("category", category.name)
        .put("date", date.toString())
        .put("note", note ?: JSONObject.NULL)
        .put("repeatsMonthly", repeatsMonthly)
        .put("accountId", accountId)
        .put("targetId", targetId ?: JSONObject.NULL)

    private fun JSONObject.toMovement(): Movement {
        val type = MovementType.valueOf(getString("type"))
        return Movement(
            id = getString("id").also { require(it.isNotBlank()) },
            type = type,
            amountCents = getLong("amountCents").also { require(it > 0) },
            category = MovementCategory.entries.firstOrNull { it.name == optString("category") && it.type == type }
                ?: MovementCategory.other(type),
            date = LocalDate.parse(getString("date")),
            note = if (isNull("note")) null else optString("note").ifBlank { null },
            repeatsMonthly = optBoolean("repeatsMonthly"),
            accountId = optString("accountId").ifBlank { MAIN_ACCOUNT_ID },
            targetId = if (isNull("targetId")) null else optString("targetId").ifBlank { null }
        )
    }

    private fun Budget.toJson() = JSONObject()
        .put("category", category.name)
        .put("limitCents", limitCents)
        .put("accountId", accountId)

    private fun JSONObject.toBudget(): Budget? {
        val category = MovementCategory.entries
            .firstOrNull { it.name == optString("category") && it.type == MovementType.EXPENSE } ?: return null
        val limit = getLong("limitCents").takeIf { it > 0 } ?: return null
        return Budget(category, limit, optString("accountId").ifBlank { MAIN_ACCOUNT_ID })
    }

    private fun SavingsAccount.toJson() = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("color", color.argb)

    private fun JSONObject.toAccount() = SavingsAccount(
        id = getString("id").also { require(it.isNotBlank()) },
        name = getString("name").also { require(it.isNotBlank()) },
        color = ArgbColor(getInt("color"))
    )

    private fun SavingsTarget.toJson() = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("targetCents", targetCents)
        .put("emoji", emoji)
        .put("position", position)

    private fun JSONObject.toTarget() = SavingsTarget(
        id = getString("id").also { require(it.isNotBlank()) },
        name = getString("name").also { require(it.isNotBlank()) },
        targetCents = getLong("targetCents").also { require(it > 0) },
        emoji = optString("emoji").ifBlank { DEFAULT_TARGET_EMOJI },
        position = optInt("position")
    )

    private fun WorkoutRoutine.toJson() = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("position", position)
        .put("exercises", JSONArray(exercises.map { it.toJson() }))

    private fun JSONObject.toRoutine() = WorkoutRoutine(
        id = getString("id").also { require(it.isNotBlank()) },
        name = getString("name").also { require(it.isNotBlank()) },
        position = optInt("position"),
        exercises = optJSONArray("exercises").objects().map { it.toExercise() }
    )

    private fun WorkoutSession.toJson() = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("routineId", routineId ?: JSONObject.NULL)
        .put("eventId", eventId ?: JSONObject.NULL)
        .put("startedAt", startedAt.toString())
        .put("finishedAt", finishedAt?.toString() ?: JSONObject.NULL)
        .put("exercises", JSONArray(exercises.map { it.toJson() }))

    /** Solo entrenos terminados: uno sin fin sería un "en curso" fantasma en otro móvil. */
    private fun JSONObject.toWorkout(): WorkoutSession {
        val startedAt = LocalDateTime.parse(getString("startedAt"))
        return WorkoutSession(
            id = getString("id").also { require(it.isNotBlank()) },
            name = getString("name").also { require(it.isNotBlank()) },
            routineId = optNullableString("routineId"),
            eventId = optNullableString("eventId"),
            startedAt = startedAt,
            finishedAt = LocalDateTime.parse(getString("finishedAt")).also { require(!it.isBefore(startedAt)) },
            exercises = optJSONArray("exercises").objects().map { it.toExercise() }
        )
    }

    private fun WorkoutExercise.toJson() = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("restSeconds", restSeconds)
        .put("note", note ?: JSONObject.NULL)
        .put("sets", JSONArray(sets.map { set ->
            JSONObject()
                .put("weightGrams", set.weightGrams ?: JSONObject.NULL)
                .put("reps", set.reps ?: JSONObject.NULL)
                .put("seconds", set.seconds ?: JSONObject.NULL)
                .put("meters", set.meters ?: JSONObject.NULL)
                .put("done", set.done)
        }))

    private fun JSONObject.toExercise() = WorkoutExercise(
        id = getString("id").also { require(it.isNotBlank()) },
        name = getString("name").also { require(it.isNotBlank()) },
        restSeconds = optInt("restSeconds", DEFAULT_REST_SECONDS).coerceAtLeast(0),
        note = optNullableString("note"),
        sets = optJSONArray("sets").objects().map { set ->
            WorkoutSet(
                // Un número imposible se pierde (la serie queda vacía), no la copia entera
                weightGrams = if (set.isNull("weightGrams")) null else set.optInt("weightGrams", -1).takeIf { it in 0..MAX_WEIGHT_GRAMS },
                reps = if (set.isNull("reps")) null else set.optInt("reps", -1).takeIf { it in 0..MAX_REPS },
                done = set.optBoolean("done"),
                // Copias anteriores al cardio no los traen: quedan vacíos
                seconds = if (!set.has("seconds") || set.isNull("seconds")) null else set.optInt("seconds", -1).takeIf { it in 0..MAX_CARDIO_SECONDS },
                meters = if (!set.has("meters") || set.isNull("meters")) null else set.optInt("meters", -1).takeIf { it in 0..MAX_METERS }
            )
        }
    )

    private fun JSONObject.optNullableString(key: String): String? = if (isNull(key)) null else optString(key).ifBlank { null }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    private companion object {
        const val APP = "syncro"
        const val VERSION = 4
    }
}
