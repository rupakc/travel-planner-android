package io.github.rupakc.travelplanner.feature.search.booking

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookingPriceTest {
    @Test
    fun `a price shows in its own currency`() {
        assertEquals("£412.50", formatBookingPrice(412.5, "GBP", Locale.UK))
    }

    @Test
    fun `no amount shows nothing and an unknown currency shows the bare number`() {
        assertNull(formatBookingPrice(null, "GBP", Locale.UK))
        assertEquals("99", formatBookingPrice(99.0, null, Locale.UK))
        assertEquals("99", formatBookingPrice(99.0, "??", Locale.UK))
    }
}
