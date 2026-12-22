package com.example.wheretogo

import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView

internal fun LinearLayout.showTripCards(
    records: List<SavedTripRecord>, enabled: Boolean, openTrip: (Long) -> Unit
) {
    removeAllViews()
    val inflater = LayoutInflater.from(context)
    for (record in records) {
        val trip = record.snapshot
        val title = trip.title.ifBlank { context.getString(R.string.v2_name_default) }
        val date = trip.conditions.departureEpochSeconds?.let(TripClock::format)
            ?: context.getString(R.string.travel_date_missing)
        val total = context.duration(trip.estimate.travelMinutes + trip.estimate.visitMinutes +
            // Older trips already count the way back.
            if (trip.outboundOnly) TravelEstimate.returnMinutes(trip.conditions.departure, trip.stops) else 0)
        val row = inflater.inflate(R.layout.item_saved_trip, this, false)
        row.findViewById<TextView>(R.id.trip_card_title).text = title
        row.findViewById<TextView>(R.id.trip_card_place).text =
            context.getString(R.string.trip_card_place, trip.conditions.departure.name, date)
        row.findViewById<TextView>(R.id.trip_card_count).text =
            context.getString(R.string.trip_card_count, trip.stops.size, total)
        row.contentDescription = context.getString(R.string.travel_trip_card, title, date, trip.conditions.departure.name,
            total, trip.stops.size)
        row.isEnabled = enabled
        row.setOnClickListener { openTrip(record.id) }
        addView(row)
    }
}
