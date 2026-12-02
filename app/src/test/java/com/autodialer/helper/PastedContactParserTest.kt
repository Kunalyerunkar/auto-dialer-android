package com.autodialer.helper

import org.junit.Assert.assertEquals
import org.junit.Test

class PastedContactParserTest {
    @Test fun parsesExcelTabSeparatedRowsAndSkipsHeader() {
        val result = PastedContactParser.parse(
            "Name\tMobile Number\nRahul Sharma\t9876543210\nPriya Patil\t+91 98765 43211"
        )
        assertEquals(2, result.size)
        assertEquals("Rahul Sharma", result[0].name)
        assertEquals("9876543210", result[0].phone)
    }

    @Test fun pairsWhatsAppNameAndNumberLines() {
        val result = PastedContactParser.parse(
            "Rahul Sharma\n+91 98765 43210\nPriya Patil\n9876543211"
        )
        assertEquals(2, result.size)
        assertEquals("Rahul Sharma", result[0].name)
        assertEquals("Priya Patil", result[1].name)
    }

    @Test fun acceptsNumberOnlyRowsWithoutNames() {
        val result = PastedContactParser.parse("9876543210\n+91 98765 43211")
        assertEquals(2, result.size)
        assertEquals("Unknown", result[0].name)
        assertEquals("9876543210", result[0].phone)
    }

    @Test fun removesDuplicateNumbersFromPreview() {
        val result = PastedContactParser.parse(
            "Rahul, 9876543210\nPriya, 9876543210"
        )
        assertEquals(1, result.size)
    }
}
