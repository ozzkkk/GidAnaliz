package com.ozzkkk.gidanaliz.nutrition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PackageQuantityParserTest {
    @Test
    fun `parses metric mass and volume quantities into matching bases`() {
        assertEquals(PackageQuantity(200.0, "g"), PackageQuantityParser.parse("200 g"))
        assertEquals(PackageQuantity(1_500.0, "g"), PackageQuantityParser.parse("1,5 kg"))
        assertEquals(PackageQuantity(250.0, "g"), PackageQuantityParser.parse("0.250 kg"))
        assertEquals(PackageQuantity(1_000.0, "g"), PackageQuantityParser.parse("1.000 g"))
        assertEquals(PackageQuantity(660.0, "ml"), PackageQuantityParser.parse("2 x 330 ml"))
        assertEquals(PackageQuantity(1_000.0, "ml"), PackageQuantityParser.parse("1 L"))
    }

    @Test
    fun `rejects missing or unsupported package units`() {
        assertNull(PackageQuantityParser.parse("200"))
        assertNull(PackageQuantityParser.parse("one package"))
        assertNull(PackageQuantityParser.parse("16 oz"))
    }
}
