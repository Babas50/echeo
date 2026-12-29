package app.echeo.budget

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

class AppModel(app: Application) : AndroidViewModel(app) {
    private val storage = Storage(app)
    val settings = Settings(app)

    var message by mutableStateOf<String?>(null)
    var current by mutableStateOf(YearMonth.now())
        private set
    var month by mutableStateOf(current)
    var budget by mutableStateOf(emptyBudget(LocalDate.now()))
        private set
    var theme by mutableStateOf(settings.theme)
        private set
    var accent by mutableStateOf(settings.accent)
        private set
    var locked by mutableStateOf(settings.hasPin)
    /** Un sélecteur de fichier est ouvert : on laisse le temps de choisir avant de reverrouiller. */
    var pickingFile = false

    init {
        val loaded = storage.load()
        budget = loaded.budget
        message = loaded.error
        refresh()
    }

    /** Appelé à chaque retour dans l'application : passage éventuel au mois suivant. */
    fun refresh() {
        val now = YearMonth.now()
        if (now != current) {
            current = now
            month = now
        }
        val rolled = Engine.rollover(budget, now)
        if (rolled != budget) update(rolled)
    }

    fun update(next: Budget) {
        budget = next
        try {
            storage.save(next)
        } catch (e: Exception) {
            message = "Enregistrement impossible : ${e.message}"
        }
    }

    fun setBalance(cents: Long) = update(budget.copy(balanceCents = cents, balanceDate = LocalDate.now()))

    fun toggle(op: Operation) = update(Engine.setPointed(budget, op, !op.pointed, current))

    fun replaceAll(next: Budget) {
        update(Engine.rollover(next, current))
        month = current
    }

    fun eraseAll() = replaceAll(emptyBudget(LocalDate.now()))

    fun chooseTheme(mode: ThemeMode) {
        settings.theme = mode
        theme = mode
    }

    fun chooseAccent(index: Int) {
        settings.accent = index
        accent = index
    }

    fun newId(): String = UUID.randomUUID().toString()

    /** Données fictives pour essayer l'application. */
    fun loadSample() {
        fun fixed(label: String, cents: Long, kind: Kind, category: String, day: Int, frequency: Frequency) =
            Recurring(newId(), label, cents, kind, category, day, frequency, current)

        var next = emptyBudget(LocalDate.now()).copy(balanceCents = 124_000, balanceDate = LocalDate.now())
        listOf(
            fixed("Salaire", 185_000, Kind.REVENU, "salaire", 27, Frequency.MENSUELLE),
            fixed("Loyer", 65_000, Kind.CHARGE, "logement", 5, Frequency.MENSUELLE),
            fixed("Électricité", 7_400, Kind.CHARGE, "energie", 12, Frequency.MENSUELLE),
            fixed("Forfait mobile", 1_599, Kind.CHARGE, "abonnements", 18, Frequency.MENSUELLE),
            fixed("Assurance habitation", 9_600, Kind.CHARGE, "assurance", 28, Frequency.TRIMESTRIELLE),
        ).forEach { next = Engine.saveRecurring(next, it) }
        next = Engine.saveOperation(
            next,
            Operation(newId(), null, current, 20, "Remboursement santé", 18_000, Kind.REVENU, "remboursements"),
        )
        update(next)
    }
}
