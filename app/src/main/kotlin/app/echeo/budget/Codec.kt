package app.echeo.budget

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** Format des données enregistrées et des sauvegardes. */
object Codec {
    private const val FORMAT = 1
    private const val MAX_AMOUNT = 100_000_000_000L

    fun encode(b: Budget): String = JSONObject()
        .put("application", "echeo")
        .put("format", FORMAT)
        .put("balanceCents", b.balanceCents)
        .put("balanceDate", b.balanceDate?.toString())
        .put("generatedThrough", b.generatedThrough.toString())
        .put("categories", JSONArray(b.categories.map {
            JSONObject().put("id", it.id).put("name", it.name).put("kind", it.kind.name).put("color", it.color)
        }))
        .put("recurrings", JSONArray(b.recurrings.map {
            JSONObject().put("id", it.id).put("label", it.label).put("amountCents", it.amountCents)
                .put("kind", it.kind.name).put("categoryId", it.categoryId).put("day", it.day)
                .put("frequency", it.frequency.name).put("start", it.start.toString())
        }))
        .put("operations", JSONArray(b.operations.map {
            JSONObject().put("id", it.id).put("recurringId", it.recurringId).put("month", it.month.toString())
                .put("day", it.day).put("label", it.label).put("amountCents", it.amountCents)
                .put("kind", it.kind.name).put("categoryId", it.categoryId)
                .put("pointedIn", it.pointedIn?.toString()).put("overridden", it.overridden)
                .put("skipped", it.skipped)
        }))
        .toString()

    /** Lève une exception si le contenu n'est pas une sauvegarde valide. */
    fun decode(text: String): Budget {
        val root = JSONObject(text)
        require(root.getString("application") == "echeo") { "Ce fichier n'est pas une sauvegarde Échéo." }
        require(root.getInt("format") == FORMAT) { "Sauvegarde créée par une version plus récente." }

        val categories = root.objects("categories").map {
            Category(it.getString("id"), it.getString("name"), Kind.valueOf(it.getString("kind")), it.getInt("color"))
        }
        val missing = defaultCategories().filter { d ->
            (d.id == OTHER_CHARGE || d.id == OTHER_INCOME) && categories.none { it.id == d.id }
        }
        val recurrings = root.objects("recurrings").map {
            Recurring(
                it.getString("id"), it.getString("label"), it.amount(), Kind.valueOf(it.getString("kind")),
                it.getString("categoryId"), it.day(), Frequency.valueOf(it.getString("frequency")),
                YearMonth.parse(it.getString("start")),
            )
        }
        val operations = root.objects("operations").map {
            Operation(
                it.getString("id"), it.text("recurringId"), YearMonth.parse(it.getString("month")), it.day(),
                it.getString("label"), it.amount(), Kind.valueOf(it.getString("kind")), it.getString("categoryId"),
                it.text("pointedIn")?.let(YearMonth::parse), it.getBoolean("overridden"), it.getBoolean("skipped"),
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

    private fun JSONObject.objects(key: String): List<JSONObject> =
        getJSONArray(key).let { a -> List(a.length()) { a.getJSONObject(it) } }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else getString(key)

    private fun JSONObject.amount() = getLong("amountCents").also {
        require(it in 0..MAX_AMOUNT) { "Montant hors limites." }
    }

    private fun JSONObject.day() = getInt("day").also { require(it in 1..31) { "Jour hors limites." } }
}
