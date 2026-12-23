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

    @Test fun markersThatWouldCoverEachOtherMoveApartInsideTheMap() {
        val far = MapPoint(250.0, 150.0)
        val crowded = listOf(MapPoint(40.0, 40.0), MapPoint(46.0, 43.0), MapPoint(46.0, 43.0), MapPoint(60.0, 41.0), far)
        val spread = RouteMapGeometry.spread(crowded, 36.0, 320.0, 220.0)
        for (a in spread.indices) for (b in a + 1 until spread.size) {
            assertTrue("$a-$b", Math.hypot(spread[a].x - spread[b].x, spread[a].y - spread[b].y) >= 35.8)
        }
        assertTrue(spread.all { it.x in 40.0..280.0 && it.y in 40.0..180.0 })
        assertEquals(far, spread.last())
        assertEquals(listOf(far), RouteMapGeometry.spread(listOf(far), 36.0, 320.0, 220.0))
        assertTrue(RouteMapGeometry.spread(emptyList(), 36.0, 320.0, 220.0).isEmpty())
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
