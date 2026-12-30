package app.echeo.budget

import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Règles de calcul, sans dépendance Android.
 *
 * Jusqu'à [Budget.generatedThrough] les opérations fixes sont enregistrées. Au-delà elles sont
 * déduites du modèle, sauf celles que l'utilisateur a modifiées. Leur identifiant « modèle@mois »
 * rend les doublons impossibles. Un report n'est pas une copie : c'est l'opération d'origine,
 * toujours non pointée, affichée dans le mois en cours.
 */
object Engine {

    fun occursIn(r: Recurring, month: YearMonth): Boolean {
        if (month < r.start) return false
        val elapsed = ChronoUnit.MONTHS.between(r.start, month)
        return elapsed % r.frequency.months == 0L && (r.duration == null || elapsed < r.duration)
    }

    /** Rang de l'échéance dans la durée d'une opération étalée, à partir de 1. */
    fun installment(r: Recurring, month: YearMonth): Int = ChronoUnit.MONTHS.between(r.start, month).toInt() + 1

    private fun instance(r: Recurring, month: YearMonth) = Operation(
        id = "${r.id}@$month",
        recurringId = r.id,
        month = month,
        day = r.day,
        label = r.label,
        amountCents = r.amountCents,
        kind = r.kind,
        categoryId = r.categoryId,
        punctual = r.duration != null,
    )

    /** Toutes les opérations du mois, y compris celles marquées comme supprimées. */
    private fun allOf(b: Budget, month: YearMonth): List<Operation> {
        val stored = b.operations.filter { it.month == month }
        if (month <= b.generatedThrough) return stored
        val known = stored.mapTo(HashSet()) { it.id }
        return stored + b.recurrings.filter { occursIn(it, month) }
            .map { instance(it, month) }
            .filter { it.id !in known }
    }

    fun operationsOf(b: Budget, month: YearMonth): List<Operation> =
        allOf(b, month).filterNot { it.skipped }

    /** Recopie les opérations fixes, non pointées, jusqu'au mois en cours. */
    fun rollover(b: Budget, current: YearMonth): Budget {
        var result = b
        while (result.generatedThrough < current) {
            val next = result.generatedThrough.plusMonths(1)
            val added = allOf(result, next).filter { op -> result.operations.none { it.id == op.id } }
            result = result.copy(operations = result.operations + added, generatedThrough = next)
        }
        return result
    }

    /** Opérations affichées pour un mois : les siennes, plus les reports dans le mois en cours. */
    fun visible(b: Budget, month: YearMonth, current: YearMonth): List<Operation> {
        val own = operationsOf(b, month)
        val carried = if (month != current) emptyList() else b.operations.filter {
            !it.skipped && it.month < month && (it.pointedIn == null || it.pointedIn == month)
        }
        return (carried + own).sortedWith(compareBy({ it.month }, { it.day }, { it.label }))
    }

    private fun pendingNet(ops: List<Operation>) = ops.filterNot { it.pointed }.sumOf { it.signedCents }

    /** Solde prévisionnel à la fin du mois ; null pour un mois passé. */
    fun forecast(b: Budget, month: YearMonth, current: YearMonth): Long? {
        if (month < current) return null
        var total = b.balanceCents + pendingNet(visible(b, current, current))
        var m = current
        while (m < month) {
            m = m.plusMonths(1)
            total += pendingNet(operationsOf(b, m))
        }
        return total
    }

    /** Solde attendu avant les opérations d'un mois à venir. */
    fun openingBalance(b: Budget, month: YearMonth, current: YearMonth): Long =
        if (month > current) forecast(b, month.minusMonths(1), current)!! else b.balanceCents

    private fun store(b: Budget, op: Operation): Budget {
        val exists = b.operations.any { it.id == op.id }
        val ops = if (exists) b.operations.map { if (it.id == op.id) op else it } else b.operations + op
        return b.copy(operations = ops)
    }

    fun setPointed(b: Budget, op: Operation, pointed: Boolean, current: YearMonth): Budget =
        store(b, op.copy(pointedIn = if (pointed) current else null))

    /** Enregistre une opération ponctuelle, ou la version d'un seul mois d'une opération fixe. */
    fun saveOperation(b: Budget, op: Operation): Budget =
        store(b, if (op.recurringId != null) op.copy(overridden = true) else op)

    fun deleteOperation(b: Budget, op: Operation): Budget =
        if (op.recurringId != null) store(b, op.copy(skipped = true))
        else b.copy(operations = b.operations.filterNot { it.id == op.id })

    /**
     * Crée ou modifie une opération fixe. Les mois passés et les opérations pointées ne changent
     * pas ; un montant modifié pour un seul mois est conservé.
     */
    fun saveRecurring(b: Budget, r: Recurring): Budget {
        val current = b.generatedThrough
        val isNew = b.recurrings.none { it.id == r.id }
        val recurrings = if (isNew) b.recurrings + r else b.recurrings.map { if (it.id == r.id) r else it }

        val operations = b.operations.mapNotNull { op ->
            when {
                op.recurringId != r.id || op.month < current || op.pointed -> op
                !occursIn(r, op.month) -> null
                else -> op.copy(
                    label = r.label,
                    categoryId = r.categoryId,
                    kind = r.kind,
                    day = r.day,
                    amountCents = if (op.overridden) op.amountCents else r.amountCents,
                )
            }
        }.toMutableList()

        // Une opération étalée saisie avec une date passée a déjà des échéances dues.
        if (isNew && r.duration != null) {
            var month = r.start
            while (month < current) {
                if (occursIn(r, month)) operations += instance(r, month)
                month = month.plusMonths(1)
            }
        }
        if (occursIn(r, current) && operations.none { it.id == "${r.id}@$current" }) {
            operations += instance(r, current)
        }
        return b.copy(recurrings = recurrings, operations = operations)
    }

    /** Transforme une opération ponctuelle simple en opération étalée sur plusieurs mois. */
    fun spread(b: Budget, op: Operation, r: Recurring): Budget {
        val saved = saveRecurring(deleteOperation(b, op), r)
        if (op.pointedIn == null) return saved
        val first = operationsOf(saved, r.start).firstOrNull { it.recurringId == r.id } ?: return saved
        return store(saved, first.copy(pointedIn = op.pointedIn))
    }

    /** Supprime le modèle et ses échéances non pointées à partir du mois en cours. */
    fun deleteRecurring(b: Budget, id: String): Budget = b.copy(
        recurrings = b.recurrings.filterNot { it.id == id },
        operations = b.operations.filterNot {
            it.recurringId == id && !it.pointed && it.month >= b.generatedThrough
        },
    )

    fun deleteCategory(b: Budget, id: String): Budget {
        if (id == OTHER_CHARGE || id == OTHER_INCOME) return b
        val cat = b.categories.firstOrNull { it.id == id } ?: return b
        val other = otherId(cat.kind)
        return b.copy(
            categories = b.categories.filterNot { it.id == id },
            recurrings = b.recurrings.map { if (it.categoryId == id) it.copy(categoryId = other) else it },
            operations = b.operations.map { if (it.categoryId == id) it.copy(categoryId = other) else it },
        )
    }

    data class Slice(val name: String, val color: Int?, val cents: Long)

    /** Répartition par catégorie ; au-delà de [max] parts, les plus petites sont regroupées. */
    fun breakdown(b: Budget, ops: List<Operation>, kind: Kind, max: Int = 6): List<Slice> {
        val byId = b.categories.associateBy { it.id }
        val slices = ops.filter { it.kind == kind && it.amountCents > 0 }
            .groupBy { it.categoryId }
            .map { (id, list) -> Slice(byId[id]?.name ?: "Autre", byId[id]?.color, list.sumOf { it.amountCents }) }
            .sortedByDescending { it.cents }
        if (slices.size <= max) return slices
        val kept = slices.take(max - 1)
        return kept + Slice("Autres", null, slices.drop(max - 1).sumOf { it.cents })
    }
}
