package app.echeo.budget

import java.time.LocalDate
import java.time.YearMonth

enum class Kind { CHARGE, REVENU }

enum class Frequency(val months: Int, val label: String) {
    MENSUELLE(1, "Mensuelle"),
    TRIMESTRIELLE(3, "Trimestrielle"),
    ANNUELLE(12, "Annuelle"),
}

data class Category(val id: String, val name: String, val kind: Kind, val color: Int)

data class Recurring(
    val id: String,
    val label: String,
    val amountCents: Long,
    val kind: Kind,
    val categoryId: String,
    val day: Int,
    val frequency: Frequency,
    val start: YearMonth,
    /** Nombre de mois d'une opération ponctuelle étalée ; null pour une opération fixe. */
    val duration: Int? = null,
)

data class Operation(
    val id: String,
    val recurringId: String?,
    val month: YearMonth,
    val day: Int,
    val label: String,
    val amountCents: Long,
    val kind: Kind,
    val categoryId: String,
    /** Mois pendant lequel l'opération a été pointée ; null si non pointée. */
    val pointedIn: YearMonth? = null,
    val overridden: Boolean = false,
    val skipped: Boolean = false,
    val punctual: Boolean = recurringId == null,
) {
    val pointed get() = pointedIn != null
    val date: LocalDate get() = month.atDay(day.coerceIn(1, month.lengthOfMonth()))
    val signedCents get() = if (kind == Kind.REVENU) amountCents else -amountCents
}

data class Budget(
    val categories: List<Category>,
    val recurrings: List<Recurring>,
    val operations: List<Operation>,
    /** Dernier mois dont les opérations fixes ont été recopiées. */
    val generatedThrough: YearMonth,
    val balanceCents: Long = 0,
    val balanceDate: LocalDate? = null,
)

const val OTHER_CHARGE = "autre_charge"
const val OTHER_INCOME = "autre_revenu"

fun otherId(kind: Kind) = if (kind == Kind.CHARGE) OTHER_CHARGE else OTHER_INCOME

fun defaultCategories(): List<Category> = listOf(
    Category("logement", "Logement", Kind.CHARGE, 0),
    Category("energie", "Énergie", Kind.CHARGE, 2),
    Category("assurance", "Assurance", Kind.CHARGE, 1),
    Category("abonnements", "Abonnements", Kind.CHARGE, 3),
    Category("sante", "Santé", Kind.CHARGE, 4),
    Category("transport", "Transport", Kind.CHARGE, 5),
    Category("frais_bancaires", "Frais bancaires", Kind.CHARGE, 6),
    Category("impots", "Impôts", Kind.CHARGE, 2),
    Category("epargne", "Épargne", Kind.CHARGE, 4),
    Category(OTHER_CHARGE, "Autre", Kind.CHARGE, 7),
    Category("salaire", "Salaire", Kind.REVENU, 4),
    Category("aides", "Participation", Kind.REVENU, 1),
    Category("remboursements", "Remboursements", Kind.REVENU, 5),
    Category(OTHER_INCOME, "Autre", Kind.REVENU, 7),
)

fun emptyBudget(today: LocalDate) =
    Budget(defaultCategories(), emptyList(), emptyList(), YearMonth.from(today))
