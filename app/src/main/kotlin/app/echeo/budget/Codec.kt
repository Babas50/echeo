package app.echeo.budget

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** Format des données enregistrées et des sauvegardes. */
object Codec {
    private const val FORMAT = 1
    /** Version de la liste de catégories de départ. */
    private const val CATEGORIES_VERSION = 2
    private val ADDED_IN_2 = setOf("frais_bancaires", "impots", "transport", "epargne")
    private const val MAX_AMOUNT = 100_000_000_000L

    fun encode(b: Budget): String = JSONObject()
        .put("application", "echeo")
        .put("format", FORMAT)
        .put("categoriesVersion", CATEGORIES_VERSION)
        .put("balanceCents", b.balanceCents)
        .put("balanceDate", b.balanceDate?.toString())
        .put("generatedThrough", b.generatedThrough.toString())
        .put("categories", JSONArray(b.categories.map {
            JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind.name).put("color", it.color)
        }))
        .put("recurrings", JSONArray(b.recurrings.map {
            JSONObject().put("id", it.id).put("label", it.label).put("amountCents", it.amountCents)
                .put("kind", it.kind.name).put("categoryId", it.categoryId).put("day", it.day)
                .put("frequency", it.frequency.name).put("start", it.start.toString()).put("duration", it.duration)
        }))
        .put("operations", JSONArray(b.operations.map {
            JSONObject().put("id", it.id).put("recurringId", it.recurringId).put("month", it.month.toString())
                .put("day", it.day).put("label", it.label).put("amountCents", it.amountCents)
                .put("kind", it.kind.name).put("categoryId", it.categoryId)
                .put("pointedIn", it.pointedIn?.toString()).put("overridden", it.overridden)
                .put("skipped", it.skipped).put("punctual", it.punctual)
        }))
        .toString()

    /** Lève une exception si le contenu n'est pas une sauvegarde valide. */
    fun decode(text: String): Budget {
        val root = JSONObject(text)
        require(root.getString("application") == "echeo") { "Ce fichier n'est pas une sauvegarde Échéo." }
        require(root.getInt("format") == FORMAT) { "Sauvegarde créée par une version plus récente." }

        val saved = root.objects("categories").map {
            Category(it.getString("id"), it.getString("name"), Kind.valueOf(it.getString("kind")), it.getInt("color"))
        }
        // Appliquée une seule fois : une catégorie supprimée ensuite ne revient pas.
        val categories = if (root.optInt("categoriesVersion") >= CATEGORIES_VERSION) saved else upgrade(saved)
        val missing = defaultCategories().filter { d ->
            (d.id == OTHER_CHARGE || d.id == OTHER_INCOME) && categories.none { it.id == d.id }
        }
        val recurrings = root.objects("recurrings").map {
            Recurring(
                it.getString("id"), it.getString("label"), it.amount(), Kind.valueOf(it.getString("kind")),
                it.getString("categoryId"), it.day(), Frequency.valueOf(it.getString("frequency")),
                YearMonth.parse(it.getString("start")),
                if (it.isNull("duration")) null else it.getInt("duration").also { n ->
                    require(n in 1..120) { "Durée hors limites." }
                },
            )
        }
        val operations = root.objects("operations").map {
            Operation(
                it.getString("id"), it.text("recurringId"), YearMonth.parse(it.getString("month")), it.day(),
                it.getString("label"), it.amount(), Kind.valueOf(it.getString("kind")), it.getString("categoryId"),
                it.text("pointedIn")?.let(YearMonth::parse), it.getBoolean("overridden"), it.getBoolean("skipped"),
                it.optBoolean("punctual", it.text("recurringId") == null),
            )
        }
        require(operations.map { it.id }.toSet().size == operations.size) { "Sauvegarde incohérente (doublons)." }
        val balance = root.getLong("balanceCents")
        require(balance in -MAX_AMOUNT..MAX_AMOUNT) { "Solde hors limites." }
        return Budget(
            categories + missing, recurrings, operations,
            YearMonth.parse(root.getString("generatedThrough")), balance,
            root.text("balanceDate")?.let(LocalDate::parse),
        )
    }

    /** Apporte les nouvelles catégories aux données enregistrées par une version précédente. */
    private fun upgrade(list: List<Category>): List<Category> {
        val renamed = list.map { if (it.id == "aides" && it.name == "Aides") it.copy(name = "Participation") else it }
        val added = defaultCategories().filter { new ->
            new.id in ADDED_IN_2 && renamed.none {
                it.id == new.id || (it.kind == new.kind && it.name.equals(new.name, ignoreCase = true))
            }
        }
        // « Autre » reste en fin de liste.
        return (renamed + added).sortedBy { it.id == OTHER_CHARGE || it.id == OTHER_INCOME }
    }

    private fun JSONObject.objects(key: String): List<JSONObject> =
        getJSONArray(key).let { a -> List(a.length()) { a.getJSONObject(it) } }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key)

    private fun JSONObject.amount() = getLong("amountCents").also {
        require(it in 0..MAX_AMOUNT) { "Montant hors limites." }
    }

    private fun JSONObject.day() = getInt("day").also { require(it in 1..31) { "Jour hors limites." } }
}
