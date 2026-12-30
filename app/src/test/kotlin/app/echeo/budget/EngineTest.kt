package app.echeo.budget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class EngineTest {
    private val nov = YearMonth.of(2026, 11)
    private val dec = YearMonth.of(2026, 12)
    private val jan = YearMonth.of(2027, 1)
    private val feb = YearMonth.of(2027, 2)

    private val rent = Recurring("loyer", "Loyer", 65_000, Kind.CHARGE, "logement", 5, Frequency.MENSUELLE, nov)
    private val pay = Recurring("salaire", "Salaire", 185_000, Kind.REVENU, "salaire", 27, Frequency.MENSUELLE, nov)

    private fun budget() = emptyBudget(LocalDate.of(2026, 11, 1))
        .let { Engine.saveRecurring(it, rent) }
        .let { Engine.saveRecurring(it, pay) }
        .copy(balanceCents = 100_000)

    @Test fun forecastAddsPendingIncomeAndRemovesPendingCharges() {
        assertEquals(220_000L, Engine.forecast(budget(), nov, nov))
    }

    @Test fun pointedOperationIsAlreadyInTheBalance() {
        val b = budget()
        val op = Engine.operationsOf(b, nov).first { it.label == "Loyer" }
        val pointed = Engine.setPointed(b, op, true, nov)
        assertEquals(285_000L, Engine.forecast(pointed, nov, nov))
        val back = Engine.setPointed(pointed, Engine.operationsOf(pointed, nov).first { it.id == op.id }, false, nov)
        assertEquals(220_000L, Engine.forecast(back, nov, nov))
    }

    @Test fun newMonthCreatesFixedOperationsAndCarriesUnpointedOnesOnce() {
        val rolled = Engine.rollover(Engine.rollover(budget(), dec), dec)
        val visible = Engine.visible(rolled, dec, dec)
        assertEquals(4, visible.size)
        assertEquals(visible.size, visible.map { it.id }.toSet().size)
        assertEquals(2, visible.count { it.month == nov })
        assertEquals(340_000L, Engine.forecast(rolled, dec, dec))
    }

    @Test fun carriedOperationPointedLeavesTheNextMonth() {
        var b = Engine.rollover(budget(), dec)
        val old = Engine.visible(b, dec, dec).first { it.month == nov && it.label == "Loyer" }
        b = Engine.setPointed(b, old, true, dec)
        assertTrue(Engine.visible(b, dec, dec).any { it.id == old.id })
        b = Engine.rollover(b, jan)
        assertTrue(Engine.visible(b, jan, jan).none { it.id == old.id })
    }

    @Test fun futureMonthsChainFromThePreviousForecast() {
        assertEquals(340_000L, Engine.forecast(budget(), dec, nov))
        assertEquals(460_000L, Engine.forecast(budget(), jan, nov))
        assertEquals(340_000L, Engine.openingBalance(budget(), jan, nov))
        assertNull(Engine.forecast(budget(), nov, dec))
    }

    @Test fun amountChangedForOneMonthOnly() {
        var b = budget()
        val op = Engine.operationsOf(b, dec).first { it.label == "Loyer" }
        b = Engine.saveOperation(b, op.copy(amountCents = 70_000))
        assertEquals(70_000L, Engine.operationsOf(b, dec).first { it.label == "Loyer" }.amountCents)
        assertEquals(65_000L, Engine.operationsOf(b, jan).first { it.label == "Loyer" }.amountCents)
        val rolled = Engine.rollover(b, dec)
        assertEquals(1, Engine.operationsOf(rolled, dec).count { it.label == "Loyer" })
    }

    @Test fun quarterlyAndYearlyFollowTheirStartMonth() {
        val quarterly = rent.copy(frequency = Frequency.TRIMESTRIELLE)
        assertTrue(Engine.occursIn(quarterly, feb))
        assertTrue(!Engine.occursIn(quarterly, dec))
        assertTrue(Engine.occursIn(rent.copy(frequency = Frequency.ANNUELLE), nov.plusYears(1)))
    }

    @Test fun editingTheModelKeepsPastMonths() {
        var b = Engine.rollover(budget(), dec)
        b = Engine.saveRecurring(b, rent.copy(amountCents = 80_000))
        assertEquals(65_000L, Engine.operationsOf(b, nov).first { it.label == "Loyer" }.amountCents)
        assertEquals(80_000L, Engine.operationsOf(b, dec).first { it.label == "Loyer" }.amountCents)
    }

    @Test fun deletedOccurrenceDoesNotComeBack() {
        var b = budget()
        b = Engine.deleteOperation(b, Engine.operationsOf(b, dec).first { it.label == "Loyer" })
        b = Engine.rollover(b, dec)
        assertTrue(Engine.operationsOf(b, dec).none { it.label == "Loyer" })
    }

    @Test fun deletingACategoryMovesOperationsToOther() {
        val b = Engine.deleteCategory(budget(), "logement")
        assertEquals(OTHER_CHARGE, b.recurrings.first { it.id == "loyer" }.categoryId)
        assertTrue(b.operations.none { it.categoryId == "logement" })
    }

    @Test fun backupRoundTrip() {
        val b = Engine.rollover(budget(), dec).copy(balanceDate = LocalDate.of(2026, 12, 28))
        assertEquals(b, Codec.decode(Codec.encode(b)))
    }

    @Test fun oldDataReceivesTheNewCategoriesOnce() {
        val old = budget().let { b ->
            b.copy(
                categories = b.categories
                    .filterNot { it.id in setOf("frais_bancaires", "impots", "epargne") }
                    .map { if (it.id == "aides") it.copy(name = "Aides") else it },
            )
        }
        val json = org.json.JSONObject(Codec.encode(old)).also { it.remove("categoriesVersion") }.toString()
        val upgraded = Codec.decode(json)
        assertTrue(upgraded.categories.any { it.name == "Frais bancaires" })
        assertTrue(upgraded.categories.any { it.name == "Impôts" })
        assertTrue(upgraded.categories.any { it.name == "Épargne" })
        assertEquals("Participation", upgraded.categories.first { it.id == "aides" }.name)
        val deleted = Engine.deleteCategory(upgraded, "impots")
        assertTrue(Codec.decode(Codec.encode(deleted)).categories.none { it.id == "impots" })
    }

    @Test fun spreadChargeStopsAfterItsDuration() {
        val loan = Recurring("achat", "Achat", 10_000, Kind.CHARGE, "logement", 5, Frequency.MENSUELLE, nov, 3)
        val b = Engine.saveRecurring(budget(), loan)
        assertTrue(Engine.operationsOf(b, jan).first { it.recurringId == "achat" }.punctual)
        assertTrue(Engine.operationsOf(b, feb).none { it.recurringId == "achat" })
        assertEquals(b, Codec.decode(Codec.encode(b)))
    }

    @Test fun spreadChargeEnteredLateHasItsPastInstallments() {
        val start = Engine.rollover(budget(), jan)
        val loan = Recurring("achat", "Achat", 10_000, Kind.CHARGE, "logement", 5, Frequency.MENSUELLE, nov, 6)
        val b = Engine.saveRecurring(start, loan)
        assertEquals(3, Engine.visible(b, jan, jan).count { it.recurringId == "achat" })
    }

    @Test fun singleOperationCanBeSpreadAndStaysPointed() {
        val single = Operation("seul", null, nov, 5, "Achat", 10_000, Kind.CHARGE, "logement")
        var b = Engine.saveOperation(budget(), single)
        b = Engine.setPointed(b, single, true, nov)
        val loan = Recurring("achat", "Achat", 10_000, Kind.CHARGE, "logement", 5, Frequency.MENSUELLE, nov, 2)
        b = Engine.spread(b, Engine.operationsOf(b, nov).first { it.id == "seul" }, loan)
        assertTrue(Engine.operationsOf(b, nov).none { it.id == "seul" })
        assertTrue(Engine.operationsOf(b, nov).first { it.recurringId == "achat" }.pointed)
    }

    @Test fun datesAreTypedInFrenchFormat() {
        assertEquals(LocalDate.of(2027, 1, 5), parseDate("5/1/2027"))
        assertEquals(LocalDate.of(2027, 1, 5), parseDate("05012027"))
        assertNull(parseDate("31/02/2027"))
    }

    @Test fun foreignFileIsRejected() {
        assertThrows(Exception::class.java) { Codec.decode("{\"application\":\"autre\"}") }
    }

    @Test fun amountsAreParsedInFrenchFormat() {
        assertEquals(123_456L, Money.parse("1 234,56 €"))
        assertEquals(-2_000L, Money.parse("-20"))
        assertNull(Money.parse("12,345"))
        assertNull(Money.parse("abc"))
    }
}
