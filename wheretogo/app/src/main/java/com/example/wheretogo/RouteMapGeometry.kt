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
        /** Kept free around the outermost points, for whole markers and the labels in the corners. */
        const val PADDING = 40.0

        /** Pushes markers apart until they are [gap] away from each other, as far as the map has room. */
        fun spread(points: List<MapPoint>, gap: Double, width: Double, height: Double): List<MapPoint> {
            val x = DoubleArray(points.size) { points[it].x }
            val y = DoubleArray(points.size) { points[it].y }
            fun move(index: Int, dx: Double, dy: Double) {
                x[index] = (x[index] + dx).coerceIn(PADDING, width - PADDING)
                y[index] = (y[index] + dy).coerceIn(PADDING, height - PADDING)
            }
            for (round in 0 until 200) {
                var moved = false
                for (a in x.indices) for (b in a + 1 until x.size) {
                    val dx = x[b] - x[a]
                    val dy = y[b] - y[a]
                    val distance = hypot(dx, dy)
                    if (distance >= gap - .1) continue
                    moved = true
                    val push = (gap - distance) / 2
                    // Points in the same spot have no direction of their own, so each gets a fixed one.
                    val ux = if (distance < .001) cos(b * 2.4) else dx / distance
                    val uy = if (distance < .001) sin(b * 2.4) else dy / distance
                    move(a, -ux * push, -uy * push)
                    move(b, ux * push, uy * push)
                }
                if (!moved) break
            }
            return points.indices.map { MapPoint(x[it], y[it]) }
        }

        fun normalized(location: Departure): MapPoint {
            val latitude = Math.toRadians(location.latitude.coerceIn(-85.05112878, 85.05112878))
            return MapPoint((location.longitude + 180) / 360,
                ((1 - ln(tan(latitude) + 1 / cos(latitude)) / Math.PI) / 2).coerceIn(0.0, 1.0))
        }

        /** Fits the stops, and zooms out only when the road line would otherwise leave the map. */
        fun fitRoad(stops: List<Departure>, road: List<Departure>, width: Double, height: Double): RouteMapGeometry {
            val map = fit(stops, width, height)
            val inside = road.all { map.point(it).run { x in 8.0..width - 8 && y in 8.0..height - 8 } }
            return if (inside) map else fit(stops + road, width, height)
        }

        fun fit(points: List<Departure>, width: Double, height: Double): RouteMapGeometry {
            require(points.isNotEmpty() && width >= 96 && height >= 96)
            val units = points.map { normalized(it) }
            val minX = units.minOf { it.x }; val maxX = units.maxOf { it.x }
            val minY = units.minOf { it.y }; val maxY = units.maxOf { it.y }
            val zoom = (16 downTo 0).firstOrNull { z ->
                val world = 256.0 * (1 shl z)
                (maxX - minX) * world <= width - 2 * PADDING && (maxY - minY) * world <= height - 2 * PADDING
            } ?: 0
            val world = 256.0 * (1 shl zoom)
            return RouteMapGeometry(zoom, (minX + maxX) / 2 * world - width / 2,
                (minY + maxY) / 2 * world - height / 2, width, height)
        }
    }
}
