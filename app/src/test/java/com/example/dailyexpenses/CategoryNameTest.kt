package com.example.dailyexpenses

import com.example.dailyexpenses.viewmodel.allMonthsRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryNameTest {
    @Test fun tidiesAndRejectsBlankOrDuplicate() {
        assertEquals("Pet Food", cleanCategoryName("  Pet \n  Food ", CATEGORIES))
        assertNull(cleanCategoryName("   ", CATEGORIES))
        assertNull(cleanCategoryName("petrol", CATEGORIES))  // already exists, case ignored
        assertEquals("PETROL", cleanCategoryName("PETROL", CATEGORIES - "Petrol"))  // renaming may change just the case
        assertNull(cleanCategoryName("Phone", CATEGORIES - "Petrol"))  // can't rename onto another category
        assertEquals(MAX_CATEGORY_LEN, cleanCategoryName("x".repeat(50), CATEGORIES)!!.length)
    }

    @Test fun customCategoryGetsItsOwnExportColumn() {
        val cats = CATEGORIES + "Pet Food"
        val (rows, _) = allMonthsRows(listOf(Expense(date = "2026-01-02", category = "Pet Food", amount = 300.0)), cats)
        assertEquals("Pet Food", rows[0][cats.size])           // header, after "Date"
        assertEquals(300.0, rows[2][cats.size])                // 2 Jan row
        assertEquals(300.0, rows[32][cats.size])               // January total row
    }
}
