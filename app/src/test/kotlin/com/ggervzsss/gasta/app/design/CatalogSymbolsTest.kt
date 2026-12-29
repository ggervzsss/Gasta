package com.ggervzsss.gasta.app.design

import com.ggervzsss.gasta.app.R
import com.ggervzsss.gasta.app.activity.activityArt
import com.ggervzsss.gasta.app.payments.art
import com.ggervzsss.gasta.app.presets.categoryIconSuggestion
import com.ggervzsss.gasta.app.presets.presetIconSuggestion
import com.ggervzsss.gasta.ledger.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CatalogSymbolsTest {
    @Test fun allPickerChoicesHaveDistinctKeysLabelsAndArtwork() {
        assertEquals(42, catalogSymbols.size)
        assertEquals(42, catalogArt.size)
        assertEquals(42, catalogSymbols.map { it.label }.distinct().size)
        assertEquals(42, catalogArt.values.distinct().size)
        for (starter in StarterCatalog.entries) for (category in starter.categories) {
            assertTrue(category.icon, category.icon in catalogArt)
        }
        assertEquals(R.drawable.art_bike, catalogArt["bike"])
        assertEquals(R.drawable.art_water, catalogArt["water"])
        assertEquals(R.drawable.art_cart, catalogArt["shopping"])
        assertEquals(R.drawable.art_transfer, catalogArt["transfer"])
    }

    @Test fun choicesAreExplicitForGasAndSpecificForFares() {
        assertNull(categoryIconSuggestion("Gas"))
        assertEquals("fuel", categoryIconSuggestion(" Fuel "))
        assertEquals("store", categoryIconSuggestion("Shopping"))
        assertEquals("bill", categoryIconSuggestion("Bills"))
        val transport = Catalog().category("transport")
        assertEquals("tricycle", presetIconSuggestion("Tric · A → B", "", transport))
        assertEquals("jeepney", presetIconSuggestion("Ride", "Jeep - A to B", transport))
        assertEquals("transport", presetIconSuggestion("Ride", "", transport))
        assertEquals(R.drawable.art_repair, purposeArt("Phone repairs"))
        assertEquals(R.drawable.art_repair, purposeArt("Laptop repair"))
        assertEquals(R.drawable.art_laptop, purposeArt("New laptop"))
        assertEquals(R.drawable.art_receipt, purposeArt("Parent support"))
        assertEquals(R.drawable.art_bill, billArt("Parent support"))
        assertEquals(R.drawable.art_bolt, billArt("Electricity"))
        assertEquals(R.drawable.art_tap, billArt("Water bill"))
    }

    @Test fun receiptIconWinsOverNewCategoryAndPresetArt() {
        val catalog = Catalog(presets = listOf(Preset("p", "Trip", 500, icon = "jeepney")))
        val position = Position(catalog = catalog)
        fun art(id: String?, saved: Category? = null): Int {
            val buy = Purchase(500, category = id, categorySnapshot = saved, preset = "p")
            return Posted(Entry(buy, 0, "UTC"), 0, Effect()).activityArt(position)
        }
        assertEquals(R.drawable.art_tricycle, art("transport", Category("transport", "Fares", "tricycle")))
        assertEquals(R.drawable.art_bus, art("transport"))
        assertEquals(R.drawable.art_bus, art("transport", Category("transport", "Fares", "missing")))
        assertEquals(R.drawable.art_jeepney, art(null))
    }

    @Test fun paymentAndWidgetRespectTheChosenBillCategory() {
        val date = LocalDate.of(2027, 1, 1)
        val payment = PaymentItem("bill", "Water bill", PaymentKind.Monthly, date, 5000)
        val bill = Bill("bill", payment.name, date.toString(), 5000, true, "subscriptions", "", false, 1)
        assertEquals(R.drawable.art_subscription, payment.art(Position(bills = mapOf(bill.id to bill))))
        assertEquals(R.drawable.art_tap, payment.art(Position()))
    }
}
