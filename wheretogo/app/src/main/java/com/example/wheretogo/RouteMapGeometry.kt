package com.example.wheretogo

import kotlin.math.*

data class MapPoint(val x: Double, val y: Double)
data class MapTile(val zoom: Int, val x: Int, val y: Int, val left: Double, val top: Double)

/** Web Mercator in logical pixels; geographic markers, not a road route. */
data class RouteMapGeometry(val zoom: Int, val left: Double, val top: Double, val width: Double, val height: Double) {
    private val worldSize get() = 256.0 * (1 shl zoom)
    fun point(location: Departure): MapPoint {
        val unit = normalized(location)
        return MapPoint(unit.x * worldSize - left, unit.y * worldSize - top)
    }

    fun tiles(): List<MapTile> {
        val count = 1 shl zoom
        val rows = floor(top / 256).toInt()..floor((top + height - 1) / 256).toInt()
        val columns = floor(left / 256).toInt()..floor((left + width - 1) / 256).toInt()
        return rows.filter { it in 0 until count }.flatMap { row ->
            columns.map { column ->
                MapTile(zoom, Math.floorMod(column, count), row, column * 256.0 - left, row * 256.0 - top)
            }
        }
    }

    companion object {
        fun normalized(location: Departure): MapPoint {
            val latitude = Math.toRadians(location.latitude.coerceIn(-85.05112878, 85.05112878))
            return MapPoint((location.longitude + 180) / 360,
                ((1 - ln(tan(latitude) + 1 / cos(latitude)) / Math.PI) / 2).coerceIn(0.0, 1.0))
        }

        fun fit(points: List<Departure>, width: Double, height: Double): RouteMapGeometry {
            require(points.isNotEmpty() && width >= 96 && height >= 96)
            val units = points.map { normalized(it) }
            val minX = units.minOf { it.x }; val maxX = units.maxOf { it.x }
            val minY = units.minOf { it.y }; val maxY = units.maxOf { it.y }
            val zoom = (16 downTo 0).firstOrNull { z ->
                val world = 256.0 * (1 shl z)
                (maxX - minX) * world <= width - 80 && (maxY - minY) * world <= height - 80
            } ?: 0
            val world = 256.0 * (1 shl zoom)
            return RouteMapGeometry(zoom, (minX + maxX) / 2 * world - width / 2,
                (minY + maxY) / 2 * world - height / 2, width, height)
        }
    }
}
