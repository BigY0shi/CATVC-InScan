package com.countryatv.server

import com.countryatv.core.ItemId
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox
import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SalesAgreementTest {

    private val dbFile = File.createTempFile("inscan-test", ".db").also { it.delete(); it.deleteOnExit() }
    private val db = Database(dbFile.path)
    private val auth = Auth(db)

    private fun ApplicationTestBuilder.client(): HttpClient {
        application { inscanServer(db) }
        return createClient { install(ContentNegotiation) { json() } }
    }

    private suspend fun HttpClient.signIn(name: String, pin: String): String {
        val device = post("/auth/enroll") {
            contentType(ContentType.Application.Json); setBody(EnrollRequest(auth.newSetupCode("test"), "Phone"))
        }.body<EnrollResponse>().deviceToken
        return post("/auth/login") {
            header(DEVICE_HEADER, device); contentType(ContentType.Application.Json); setBody(LoginRequest(name, pin))
        }.body<LoginResponse>().sessionToken
    }

    private fun unit(type: String = "ATV", year: Int? = 2026, sub: String = "XT", vin: String? = "1M8GDM9AXKP042788", price: Long = 1_099_900) = UnitDto(
        id = "u1", vin = vin, vinCheck = "ok", vinFrameVerifiedBy = null, year = year, make = "Polaris",
        model = "Sportsman 570", subModel = sub, color = "Sage Green", unitType = type, priceCents = price,
        status = "IN_STOCK", notes = "", version = 1, createdAt = "x", createdBy = "x", updatedAt = "x",
        updatedBy = "x", checkedInAt = "x"
    )

    private fun fields(pdf: ByteArray): Map<String, String> = Loader.loadPDF(pdf).use { doc ->
        doc.documentCatalog.acroForm.fieldTree.associate { f ->
            f.fullyQualifiedName to if (f is PDCheckBox) (if (f.isChecked) "checked" else "") else f.valueAsString
        }
    }

    @Test
    fun `the unit's details land in the right boxes`() {
        val pdf = SalesAgreement.render(SalesAgreement.fillFor(unit(), "Sam", LocalDate.of(2026, 12, 16)))
        System.getProperty("salesAgreementSample")?.let { File(it).writeBytes(pdf) }
        val got = fields(pdf)
        assertEquals("12/16/2026", got["sale_date"])
        assertEquals("Sam", got["salesperson"])
        assertEquals("2026", got["vehicle_year"])
        assertEquals("Polaris", got["vehicle_make"])
        assertEquals("Sportsman 570 XT", got["vehicle_model"])
        assertEquals("Sage Green", got["vehicle_color"])
        assertEquals("1M8GDM9AXKP042788", got["vehicle_vin"])
        assertEquals("10,999.00", got["unit_price"])
        assertEquals("checked", got["type_atv"])
        // Counter fields stay blank.
        listOf("buyer_name", "purchase_total", "sale_invoice_no", "odometer_miles").forEach { assertEquals("", got[it], it) }
        listOf("type_utv", "condition_new", "condition_used", "warranty_used_as_is").forEach { assertEquals("", got[it], it) }
    }

    @Test
    fun `missing details leave their boxes blank`() {
        val got = fields(SalesAgreement.render(SalesAgreement.fillFor(unit(type = "Snowmobile", year = null, sub = "", vin = null, price = 0), "Sam", LocalDate.of(2026, 1, 2))))
        assertEquals("", got["vehicle_year"])
        assertEquals("", got["vehicle_vin"])
        assertEquals("", got["unit_price"])
        assertEquals("Sportsman 570", got["vehicle_model"])
        assertTrue(got.filterKeys { it.startsWith("type_") }.values.all { it.isEmpty() })
    }

    @Test
    fun `unit types pick the form's type box`() {
        assertEquals("type_atv", SalesAgreement.typeBox("ATV"))
        assertEquals("type_utv", SalesAgreement.typeBox("Side-by-Side (UTV)"))
        assertEquals("type_dirtbike", SalesAgreement.typeBox("Dirt Bike"))
        assertEquals("type_motorcycle", SalesAgreement.typeBox("Motorcycle"))
        assertEquals("type_ebike", SalesAgreement.typeBox("E-Bike"))
        assertEquals("type_gokart", SalesAgreement.typeBox("Go-Kart"))
        assertEquals("type_minibike", SalesAgreement.typeBox("Mini Bike"))
        assertNull(SalesAgreement.typeBox("Jet Ski"))
        assertNull(SalesAgreement.typeBox("Other"))
    }

    @Test
    fun `the endpoint serves the filled form and records it`() = testApplication {
        auth.createEmployee("Sam", "employee", "1234")
        val client = client()
        val session = client.signIn("Sam", "1234")
        val id = ItemId.new()
        client.post("/units") {
            header("Authorization", "Bearer $session"); contentType(ContentType.Application.Json)
            setBody(NewUnit(id = id, make = "Honda", model = "CRF450R", year = 2025, color = "Red", unitType = "Dirt Bike",
                vin = "1M8GDM9AXKP042788", priceCents = 849_900))
        }
        val res = client.get("/units/$id/sales-agreement") { header("Authorization", "Bearer $session") }
        assertEquals(HttpStatusCode.OK, res.status)
        assertEquals(ContentType.Application.Pdf, res.contentType())
        assertTrue(res.headers[HttpHeaders.ContentDisposition]!!.contains("sales-agreement-2025-Honda-CRF450R.pdf"))
        val got = fields(res.readRawBytes())
        assertEquals("Honda", got["vehicle_make"])
        assertEquals("8,499.00", got["unit_price"])
        assertEquals("checked", got["type_dirtbike"])
        assertEquals("Sam", got["salesperson"])
        val recorded = db.read { c ->
            c.prepareStatement("SELECT COUNT(*) FROM audit_log WHERE action = 'unit.sales_agreement' AND entity_id = ?").use {
                it.setString(1, id); it.executeQuery().use { rs -> rs.next(); rs.getInt(1) }
            }
        }
        assertEquals(1, recorded)
    }

    @Test
    fun `signed-out phones and unknown units are refused`() = testApplication {
        val client = client()
        auth.createEmployee("Sam", "employee", "1234")
        assertEquals(HttpStatusCode.Unauthorized, client.get("/units/nope/sales-agreement").status)
        val session = client.signIn("Sam", "1234")
        assertEquals(HttpStatusCode.NotFound, client.get("/units/nope/sales-agreement") { header("Authorization", "Bearer $session") }.status)
    }
}
