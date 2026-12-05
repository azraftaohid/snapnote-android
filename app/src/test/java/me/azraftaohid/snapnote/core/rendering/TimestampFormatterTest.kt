package me.azraftaohid.snapnote.core.rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TimestampFormatterTest {
    // Fixed historical instant: 2025-03-14T14:35:00Z (2:35 PM UTC)
    private val fixedCreatedAtMillis: Long = Instant.parse("2025-03-14T14:35:00Z").toEpochMilli()
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun format_enUs12h_uses12HourClockWithAmPmOverCreatedAtMillis() {
        val formatter =
            TimestampFormatter(
                locale = Locale.US,
                is24HourFormat = false,
                timeZone = utc,
            )

        val formatted = formatter.format(fixedCreatedAtMillis)

        assertTrue("Expected 2025 in '$formatted'", formatted.contains("2025"))
        assertTrue("Expected Mar in '$formatted'", formatted.contains("Mar"))
        assertTrue("Expected 14 in '$formatted'", formatted.contains("14"))
        assertTrue("Expected 2:35 in '$formatted'", formatted.contains("2:35"))
        assertTrue(
            "Expected PM marker in 12h en_US format: '$formatted'",
            formatted.contains("PM", ignoreCase = true),
        )
        assertFalse("Did not expect 14:35 in 12h format: '$formatted'", formatted.contains("14:35"))
    }

    @Test
    fun format_deDe24h_uses24HourClockAndGermanLocaleOverCreatedAtMillis() {
        val formatter =
            TimestampFormatter(
                locale = Locale.GERMANY,
                is24HourFormat = true,
                timeZone = utc,
            )

        val formatted = formatter.format(fixedCreatedAtMillis)

        assertTrue("Expected 2025 in '$formatted'", formatted.contains("2025"))
        assertTrue("Expected 14:35 in 24h de_DE format: '$formatted'", formatted.contains("14:35"))
        assertFalse(
            "Did not expect AM/PM marker in 24h format: '$formatted'",
            formatted.contains("PM", ignoreCase = true) || formatted.contains("AM", ignoreCase = true),
        )
        assertTrue(
            "Expected German month abbreviation in '$formatted'",
            formatted.contains("März", ignoreCase = true) || formatted.contains("Mär", ignoreCase = true),
        )
    }

    @Test
    fun format_isDeterministicForHistoricalCreatedAtMillis_neverUsesCurrentWallClock() {
        val formatter =
            TimestampFormatter(
                locale = Locale.US,
                is24HourFormat = true,
                timeZone = utc,
            )

        val historicMillis = Instant.parse("2021-11-02T09:05:00Z").toEpochMilli()
        val first = formatter.format(historicMillis)
        val second = formatter.format(historicMillis)

        assertEquals(first, second)
        assertTrue("Expected 2021 in '$first'", first.contains("2021"))
        assertTrue("Expected 09:05 or 9:05 in '$first'", first.contains("09:05") || first.contains("9:05"))
    }
}
