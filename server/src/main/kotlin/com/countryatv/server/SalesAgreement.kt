package com.countryatv.server

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.ByteArrayOutputStream
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// The shop's Powersports Vehicle Sales Agreement (forms/sales-agreement.pdf), with the unit's
// details already filled in. Buyer, payment, trade-in and signatures stay blank for the counter,
// and every field stays fillable, so staff can finish it on a tablet or by hand after printing.
object SalesAgreement {
    private const val TEMPLATE = "/forms/sales-agreement.pdf"
    private val DATE = DateTimeFormatter.ofPattern("MM/dd/yyyy")

    // What goes into the form: field name to text, plus the checkboxes to tick.
    data class Fill(val text: Map<String, String>, val checked: Set<String>)

    fun fillFor(unit: UnitDto, salesperson: String, today: LocalDate): Fill {
        val text = linkedMapOf(
            "sale_date" to DATE.format(today),
            "salesperson" to salesperson,
            "vehicle_year" to (unit.year?.toString() ?: ""),
            "vehicle_make" to unit.make,
            "vehicle_model" to listOf(unit.model, unit.subModel).filter { it.isNotBlank() }.joinToString(" "),
            "vehicle_color" to unit.color,
            "vehicle_vin" to (unit.vin ?: ""),
            "unit_price" to if (unit.priceCents > 0) money(unit.priceCents) else ""
        )
        return Fill(text.filterValues { it.isNotBlank() }, setOfNotNull(typeBox(unit.unitType)))
    }

    // The form's vehicle-type box for a unit type. Unit types can be renamed or added by admins,
    // so this goes by the words in the name. Types the form has no box for (Snowmobile, Jet Ski,
    // Other) tick nothing.
    fun typeBox(unitType: String): String? {
        val t = unitType.lowercase(Locale.US)
        return when {
            "utv" in t || "side-by-side" in t || "side by side" in t -> "type_utv"
            "atv" in t -> "type_atv"
            "dirt" in t -> "type_dirtbike"
            "motorcycle" in t -> "type_motorcycle"
            "scooter" in t -> "type_scooter"
            "e-bike" in t || "ebike" in t -> "type_ebike"
            "kart" in t -> "type_gokart"
            "mini" in t && "bike" in t -> "type_minibike"
            else -> null
        }
    }

    // 849900 cents -> "8,499.00". The form prints the $ itself.
    fun money(cents: Long): String = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = 2; maximumFractionDigits = 2
    }.format(cents / 100.0)

    fun render(fill: Fill): ByteArray {
        val template = SalesAgreement::class.java.getResourceAsStream(TEMPLATE)?.use { it.readBytes() }
            ?: error("The sales agreement form is missing from the server package ($TEMPLATE).")
        Loader.loadPDF(template).use { doc ->
            val form = doc.documentCatalog.acroForm ?: error("The sales agreement form has no fillable fields.")
            for ((name, value) in fill.text) {
                (form.getField(name) as? PDTextField ?: error("The sales agreement form has no text field $name.")).value = value
            }
            for (name in fill.checked) {
                (form.getField(name) as? PDCheckBox ?: error("The sales agreement form has no checkbox $name.")).check()
            }
            return ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
    }
}
