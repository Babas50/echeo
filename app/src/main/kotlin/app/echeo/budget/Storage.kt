package app.echeo.budget

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.time.LocalDate

/** Fichier de données dans l'espace privé de l'application. */
class Storage(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "budget.json"))
    private val directory = context.filesDir

    data class Loaded(val budget: Budget, val error: String? = null)

    fun load(): Loaded {
        if (!file.baseFile.exists()) return Loaded(emptyBudget(LocalDate.now()))
        return try {
            Loaded(Codec.decode(file.readFully().toString(Charsets.UTF_8)))
        } catch (e: Exception) {
            // Le fichier illisible est conservé à part avant tout nouvel enregistrement.
            file.baseFile.copyTo(File(directory, "budget-illisible-${System.currentTimeMillis()}.json"))
            Loaded(emptyBudget(LocalDate.now()), "Les données n'ont pas pu être lues. Importez une sauvegarde.")
        }
    }

    fun save(budget: Budget) {
        val stream = file.startWrite()
        try {
            stream.write(Codec.encode(budget).toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }
}
