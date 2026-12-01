package app.fourburners.ui

import app.fourburners.format.Times
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class TimesTest {
    @Test fun `offset floors to minutes while totals round half up`() {
        assertEquals("0:38", Times.offset(2330))
        assertEquals("53 min", Times.total(3170))
        assertEquals("36 min", Times.total(2165))
        assertEquals("11 min", Times.total(675))
        assertEquals("42 min", Times.total(2490))
        assertEquals("20 s", Times.duration(20))
        assertEquals("08:03", Times.countdown(483))
        assertEquals("00:00", Times.countdown(-1))
    }
    @Test fun `remaining time and clock use explicit values`() {
        assertEquals("40" to "s left", Times.remaining(40))
        assertEquals("7" to "min left", Times.remaining(420))
        assertEquals("1" to "min over", Times.remaining(-61))
        assertEquals("00:00", Times.clock(0, ZoneId.of("UTC"), true))
        assertEquals("5:00 PM", Times.clock(0, ZoneId.of("America/Phoenix"), false))
    }
}
