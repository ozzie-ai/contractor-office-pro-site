package com.derekflores.contractorofficepro

import com.derekflores.contractorofficepro.model.Client
import com.derekflores.contractorofficepro.model.Estimate
import com.derekflores.contractorofficepro.model.Job
import com.derekflores.contractorofficepro.model.LineItem
import com.derekflores.contractorofficepro.model.MaterialItem
import com.derekflores.contractorofficepro.model.Media
import com.derekflores.contractorofficepro.model.Organization
import com.derekflores.contractorofficepro.model.PriceBookItem
import com.derekflores.contractorofficepro.model.StockItem
import com.derekflores.contractorofficepro.model.Tool
import com.derekflores.contractorofficepro.util.AppJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every column the app pushes must exist in the Supabase migrations (regression: is_senior65_plus vs is_senior_65_plus
 * made every client upload fail). Device-only fields are stripped before pushing.
 */
class SchemaTests {
    private val sql = File("../../supabase/migrations").listFiles()!!.filter { it.extension == "sql" }.joinToString("\n") { it.readText() }
    private val deviceOnly = setOf("needs_sync", "local_file_name", "photo_file_name", "server_updated_at")

    private fun <T> check(table: String, serializer: KSerializer<T>, sample: T) {
        val columns = AppJson.encodeToJsonElement(serializer, sample).jsonObject.keys - deviceOnly
        val missing = columns.filter { col -> !Regex("""\b$col\b""").containsMatchIn(sql) }
        assertTrue("$table: columns not in migrations: $missing", missing.isEmpty())
    }

    @Test fun pushedColumnsExistOnTheServer() {
        val org = "o"
        check("organizations", Organization.serializer(), Organization(id = org, name = "x"))
        check("clients", Client.serializer(), Client(orgId = org, name = "x"))
        check("jobs", Job.serializer(), Job(orgId = org, title = "x"))
        check("estimates", Estimate.serializer(), Estimate(orgId = org, jobId = "j"))
        check("line_items", LineItem.serializer(), LineItem(orgId = org, estimateId = "e"))
        check("media", Media.serializer(), Media(orgId = org))
        check("price_book_items", PriceBookItem.serializer(), PriceBookItem(orgId = org, nameEn = "x"))
        check("material_items", MaterialItem.serializer(), MaterialItem(orgId = org, estimateId = "e", nameEn = "x"))
        check("stock_items", StockItem.serializer(), StockItem(orgId = org, nameEn = "x"))
        check("tools", Tool.serializer(), Tool(orgId = org, nameEn = "x"))
    }
}
