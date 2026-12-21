package com.example.wheretogo

import android.view.LayoutInflater
import android.widget.LinearLayout
import com.google.android.material.button.MaterialButton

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
        val row = inflater.inflate(R.layout.item_saved_trip, this, false) as MaterialButton
        row.text = context.getString(R.string.travel_trip_card, title, date, trip.conditions.departure.name,
            trip.estimate.travelMinutes + trip.estimate.visitMinutes, trip.stops.size)
        row.isEnabled = enabled
        row.setOnClickListener { openTrip(record.id) }
        addView(row)
    }
}
