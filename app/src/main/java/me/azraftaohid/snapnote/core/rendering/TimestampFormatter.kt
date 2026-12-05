package me.azraftaohid.snapnote.core.rendering

import android.content.Context
import android.text.format.DateFormat
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Formats immutable snap/draft creation timestamps using platform locale and 12h/24h preferences.
 */
@Singleton
class TimestampFormatter internal constructor(
    private val localeProvider: () -> Locale,
    private val is24HourProvider: () -> Boolean,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.getDefault() },
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : this(
        localeProvider = { Locale.getDefault() },
        is24HourProvider = { DateFormat.is24HourFormat(context) },
    )

    constructor(
        locale: Locale,
        is24HourFormat: Boolean,
        timeZone: TimeZone = TimeZone.getDefault(),
    ) : this(
        localeProvider = { locale },
        is24HourProvider = { is24HourFormat },
        timeZoneProvider = { timeZone },
    )

    fun format(createdAtMillis: Long): String {
        val locale = localeProvider()
        val is24Hour = is24HourProvider()
        val skeleton = if (is24Hour) SKELETON_24H else SKELETON_12H
        val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
        val formatter =
            SimpleDateFormat(pattern, locale).apply {
                timeZone = timeZoneProvider()
            }
        return formatter.format(Date(createdAtMillis))
    }

    private companion object {
        const val SKELETON_24H = "yMMMdHm"
        const val SKELETON_12H = "yMMMdhm"
    }
}
