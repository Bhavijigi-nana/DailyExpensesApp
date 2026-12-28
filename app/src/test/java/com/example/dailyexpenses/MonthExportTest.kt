package com.example.dailyexpenses

import com.example.dailyexpenses.viewmodel.allMonthsRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipInputStream

class MonthExportTest {
    // Jan and Mar 2026 have spending, Feb has none (so it's skipped). Given out of order on purpose.
    private val all = listOf(
        Expense(date = "2026-03-10", category = "Fruits", amount = 60.0),
        Expense(date = "2026-01-03", category = "Grocery", amount = 450.0),
        Expense(date = "2026-01-03", category = "Petrol", amount = 12.5, remark = "bike <full> & \"tank\""),
        Expense(date = "2026-01-20", category = "Grocery", amount = 0.1),
        Expense(date = "2026-01-20", category = "Grocery", amount = 0.2),
    )

    @Test fun allMonthsStackedOldestFirst() {
        val (rows, bold) = allMonthsRows(all, CATEGORIES)
        // header, Jan's 31 days, Jan total, blank, Mar's 31 days, Mar total
        assertEquals(1 + 31 + 1 + 1 + 31 + 1, rows.size)
        assertEquals(setOf(0, 32, 65), bold)

        assertEquals(listOf("Date") + CATEGORIES + listOf("Total", "Remarks"), rows[0])
        assertEquals(listOf<Any?>(LocalDate.of(2026, 1, 1)) + List(CATEGORIES.size + 2) { null }, rows[1])
        val jan3 = CATEGORIES.map { mapOf("Grocery" to 450.0, "Petrol" to 12.5)[it] }
        assertEquals(listOf<Any?>(LocalDate.of(2026, 1, 3)) + jan3 + listOf(462.5, "bike <full> & \"tank\""), rows[3])
        assertEquals(0.3, rows[20][1])  // 0.1 + 0.2 rounded, not 0.30000000000000004

        assertEquals("Total January 2026", rows[32][0])
        assertEquals(462.8, rows[32][CATEGORIES.size + 1])
        assertEquals(emptyList<Any?>(), rows[33])
        assertEquals(LocalDate.of(2026, 3, 1), rows[34][0])
        assertEquals("Total March 2026", rows[65][0])
        assertEquals(60.0, rows[65][CATEGORIES.size + 1])
    }

    @Test fun writesValidXlsxPackage() {
        val (rows, bold) = allMonthsRows(all, CATEGORIES)
        val bytes = ByteArrayOutputStream().also { writeXlsx(it, "Expenses", rows, bold) }.toByteArray()
        File("build/test-xlsx").mkdirs(); File("build/test-xlsx/Expenses.xlsx").writeBytes(bytes)  // for manual checks

        val files = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            generateSequence { z.nextEntry }.forEach { files[it.name] = z.readBytes().decodeToString() }
        }
        assertEquals(
            setOf("[Content_Types].xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels", "xl/styles.xml", "xl/worksheets/sheet1.xml"),
            files.keys
        )
        val sheet = files.getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("""<c r="B4"><v>450.0</v></c>"""))
        assertTrue(sheet.contains("""<c r="A4" s="2"><v>46025</v></c>"""))  // Excel's serial for 3 Jan 2026, shown "3 Jan 2026"
        assertTrue(sheet.contains("bike &lt;full&gt; &amp; &quot;tank&quot;"))
        assertTrue(sheet.contains("""<c r="A1" s="1" t="inlineStr">"""))   // bold header
        assertTrue(sheet.contains("""<c r="A33" s="1" t="inlineStr">"""))  // bold month total
        assertTrue(files.getValue("xl/styles.xml").contains("""formatCode="d mmm yyyy""""))
    }
}
