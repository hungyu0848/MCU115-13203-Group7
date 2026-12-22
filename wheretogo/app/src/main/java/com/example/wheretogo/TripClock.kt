package com.example.wheretogo

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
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

    /** Reviewed windows when the catalogue has them, otherwise what the official text clearly says. */
    private fun windows(spot: LocalAttraction): List<OpeningWindow> =
        spot.details?.let { it.windows.ifEmpty { OpeningHours.parse(it.hours) } }.orEmpty()

    sealed class Visit {
        object Closed : Visit()
        data class OpensLater(val minute: Int) : Visit()
        data class ClosesEarly(val minute: Int) : Visit()
    }

    /** What is wrong with arriving at [arrival], or null when it fits or the hours are unknown. */
    fun visit(spot: LocalAttraction, arrival: Long?): Visit? {
        val open = isOpen(spot, arrival) ?: return null
        requireNotNull(arrival)
        val date = Calendar.getInstance(zone).apply { timeInMillis = arrival * 1000 }
        val today = 1 shl (date.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val minute = date.get(Calendar.HOUR_OF_DAY) * 60 + date.get(Calendar.MINUTE)
        if (!open) return windows(spot).filter { it.days and today != 0 && it.start > minute }
            .minOfOrNull { it.start }?.let(Visit::OpensLater) ?: Visit.Closed
        val leaving = arrival + spot.visitMinutes * 60L
        if (spot.visitMinutes == 0 || isOpen(spot, leaving - 60) != false) return null
        return windows(spot).filter { it.start <= it.end && it.days and today != 0 && minute in it.start until it.end }
            .maxOfOrNull { it.end }?.let(Visit::ClosesEarly)
    }

    /** False only when the known hours leave no open moment between [from] and [to]. */
    fun opensDuring(spot: LocalAttraction, from: Long, to: Long): Boolean =
        windows(spot).isEmpty() || (from..maxOf(from, to) step 15 * 60L).any { isOpen(spot, it) == true }

    fun isOpen(spot: LocalAttraction, epochSeconds: Long?): Boolean? {
        val windows = windows(spot)
        if (windows.isEmpty() || epochSeconds == null) return null
        val date = Calendar.getInstance(zone).apply { timeInMillis = epochSeconds * 1000 }
        val day = (date.get(Calendar.DAY_OF_WEEK) + 5) % 7
        val minute = date.get(Calendar.HOUR_OF_DAY) * 60 + date.get(Calendar.MINUTE)
        val today = 1 shl day
        val yesterday = 1 shl ((day + 6) % 7)
        return windows.any { window ->
            if (window.start <= window.end) window.days and today != 0 && minute in window.start until window.end
            else (window.days and today != 0 && minute >= window.start) ||
                (window.days and yesterday != 0 && minute < window.end)
        }
    }
}
