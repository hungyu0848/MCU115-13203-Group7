package com.example.wheretogo

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object TripClock {
    private val zone = TimeZone.getTimeZone("Asia/Taipei")

    private fun formatter() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply {
        timeZone = zone
        isLenient = false
    }

    fun format(epochSeconds: Long): String = formatter().format(Date(epochSeconds * 1000))

    /** "16:21", or "12-23 08:10" when the time falls on another day than [reference]. */
    fun clock(epochSeconds: Long, reference: Long): String {
        val full = format(epochSeconds)
        return if (full.take(10) == format(reference).take(10)) full.drop(11) else full.drop(5)
    }

    fun parse(value: String): Long? {
        if (!value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}"))) return null
        val position = ParsePosition(0)
        val parsed = formatter().parse(value, position) ?: return null
        return (parsed.time / 1000).takeIf { position.index == value.length && it in 0L..253402271999L }
    }

    // Taiwan keeps UTC+8 all year, so plain arithmetic replaces a Calendar per check.
    private const val UTC_OFFSET = 8 * 3600L
    fun minuteOfDay(epochSeconds: Long) = (Math.floorMod(epochSeconds + UTC_OFFSET, 86_400L) / 60).toInt()
    /** Monday is 0; 1970-01-01 was a Thursday. */
    private fun weekday(epochSeconds: Long) = Math.floorMod(Math.floorDiv(epochSeconds + UTC_OFFSET, 86_400L) + 3, 7L).toInt()

    sealed class Visit {
        object Closed : Visit()
        data class OpensLater(val minute: Int) : Visit()
        data class ClosesEarly(val minute: Int) : Visit()
    }

    /** What is wrong with arriving at [arrival], or null when it fits or the hours are unknown. */
    fun visit(spot: LocalAttraction, arrival: Long?): Visit? {
        val open = isOpen(spot, arrival) ?: return null
        requireNotNull(arrival)
        val today = 1 shl weekday(arrival)
        val minute = minuteOfDay(arrival)
        if (!open) return spot.openingWindows.filter { it.days and today != 0 && it.start > minute }
            .minOfOrNull { it.start }?.let(Visit::OpensLater) ?: Visit.Closed
        // A meal may be eaten next door, so only the visit itself has to fit the hours.
        val minutes = spot.visitMinutes - (spot.details?.mealMinutes ?: 0)
        val leaving = arrival + minutes * 60L
        if (minutes <= 0 || isOpen(spot, leaving - 60) != false) return null
        return spot.openingWindows.filter { it.start <= it.end && it.days and today != 0 && minute in it.start until it.end }
            .maxOfOrNull { it.end }?.let(Visit::ClosesEarly)
    }

    /** False only when the known hours leave no open moment between [from] and [to]. */
    fun opensDuring(spot: LocalAttraction, from: Long, to: Long): Boolean =
        (from..maxOf(from, to) step 15 * 60L).any { suits(spot, it) }

    /** Open, or not known to be closed; without published hours a night market only suits the evening and a museum the day. */
    fun suits(spot: LocalAttraction, arrival: Long?): Boolean = isWithin(spot.sensibleWindows, arrival) != false

    /** Opening times on the day of [arrival], or null when unknown. A whole day gives an empty list. */
    fun hoursOn(spot: LocalAttraction, arrival: Long): List<String>? {
        val today = spot.openingWindows.filter { it.days and (1 shl weekday(arrival)) != 0 }
        if (today.isEmpty()) return null
        if (today.any { it.start == 0 && it.end == 1440 }) return emptyList()
        fun clock(minute: Int) = "%02d:%02d".format(Locale.ROOT, minute / 60, minute % 60)
        return today.sortedBy { it.start }.map { clock(it.start) + "–" + clock(it.end) }
    }

    fun isOpen(spot: LocalAttraction, epochSeconds: Long?): Boolean? = isWithin(spot.openingWindows, epochSeconds)

    private fun isWithin(windows: List<OpeningWindow>, epochSeconds: Long?): Boolean? {
        if (windows.isEmpty() || epochSeconds == null) return null
        val day = weekday(epochSeconds)
        val minute = minuteOfDay(epochSeconds)
        val today = 1 shl day
        val yesterday = 1 shl ((day + 6) % 7)
        return windows.any { window ->
            if (window.start <= window.end) window.days and today != 0 && minute in window.start until window.end
            else (window.days and today != 0 && minute >= window.start) ||
                (window.days and yesterday != 0 && minute < window.end)
        }
    }
}
