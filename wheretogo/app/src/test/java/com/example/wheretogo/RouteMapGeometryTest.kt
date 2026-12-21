package com.example.wheretogo

import org.junit.Assert.*
import org.junit.Test

class RouteMapGeometryTest {
    @Test fun mercatorOriginAndPolesRemainFinite() {
        val origin = RouteMapGeometry.normalized(Departure("zero", 0.0, 0.0))
        assertEquals(0.5, origin.x, 0.000001)
        assertEquals(0.5, origin.y, 0.000001)
        listOf(-90.0, 90.0).forEach {
            assertTrue(RouteMapGeometry.normalized(Departure("pole", it, 180.0)).y in 0.0..1.0)
        }
    }

    @Test fun viewportContainsEveryStopWithMarkerPaddingAndLoadsOnlyVisibleTiles() {
        val points = PlanningCatalog.departures
        val geometry = RouteMapGeometry.fit(points, 400.0, 280.0)
        points.forEach {
            val p = geometry.point(it)
            assertTrue(p.x in 39.9..360.1)
            assertTrue(p.y in 39.9..240.1)
        }
        assertTrue(geometry.tiles().size in 1..9)
        assertTrue(geometry.tiles().all { it.x in 0 until (1 shl geometry.zoom) && it.y in 0 until (1 shl geometry.zoom) })
    }

    @Test fun coincidentPointsAndDatelineDoNotProduceInvalidTiles() {
        val point = Departure("point", 25.0, 121.0)
        val geometry = RouteMapGeometry.fit(listOf(point, point), 360.0, 280.0)
        assertEquals(180.0, geometry.point(point).x, 0.000001)
        val edge = RouteMapGeometry.fit(listOf(Departure("edge", 0.0, -180.0)), 360.0, 280.0)
        assertTrue(edge.tiles().all { it.x >= 0 })
        assertThrows(IllegalArgumentException::class.java) { RouteMapGeometry.fit(emptyList(), 360.0, 280.0) }
    }
}
