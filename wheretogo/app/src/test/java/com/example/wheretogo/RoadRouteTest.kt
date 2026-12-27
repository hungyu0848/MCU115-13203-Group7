package com.example.wheretogo

import java.io.IOException
import java.net.ServerSocket
import java.util.Collections
import java.util.Locale
import kotlin.concurrent.thread
import org.junit.Assert.*
import org.junit.Test

class RoadRouteTest {
    private val start = Departure("起點", 24.99368, 121.30096)
    private val stop = Departure("景點", 24.88, 121.28)

    private fun answer(code: String = "Ok", distance: Double = 20.0, waypoints: Int = 2) =
        """{"code":"$code","routes":[{"geometry":{"type":"LineString","coordinates":""" +
            """[[121.301,24.9937],[121.31,24.95],[121.2801,24.8801]]},"distance":15000.1}],"waypoints":[""" +
            List(waypoints) { """{"location":[121.301,24.9937],"distance":$distance,"name":""}""" }.joinToString(",") + "]}"

    /** Answers each connection on this machine and records when it came and what it asked for. */
    private fun server(status: String, body: String, delayMs: Long = 0, block: (String, List<Pair<Long, String>>) -> Unit) {
        val seen = Collections.synchronizedList(mutableListOf<Pair<Long, String>>())
        ServerSocket(0).use { socket ->
            thread(isDaemon = true) {
                try {
                    while (true) socket.accept().use { client ->
                        val lines = client.getInputStream().bufferedReader()
                        val request = generateSequence { lines.readLine()?.takeIf { it.isNotEmpty() } }.joinToString("\n")
                        seen.add(System.nanoTime() to request)
                        Thread.sleep(delayMs)
                        client.getOutputStream().write(("HTTP/1.1 $status\r\nContent-Length: ${body.length}\r\n" +
                            "Connection: close\r\n\r\n$body").toByteArray())
                    }
                } catch (_: IOException) { }
            }
            block("http://127.0.0.1:${socket.localPort}/route/v1/driving/", seen)
        }
    }

    @Test fun queryPutsLongitudeFirstAndIgnoresThePhoneLanguage() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertTrue(RoadRoutes.query(listOf(start, stop)).startsWith("121.30096,24.99368;121.28000,24.88000?"))
        } finally { Locale.setDefault(before) }
    }

    @Test fun parseReadsTheBendsAndTheRoadPlaces() {
        val road = RoadRoutes.parse(answer(), 2)
        assertEquals(3, road.line.size)
        assertEquals(24.95, road.line[1].latitude, 1e-9)
        assertEquals(121.31, road.line[1].longitude, 1e-9)
        assertEquals(2, road.snapped.size)
    }

    @Test fun unusableAnswersAreRejected() {
        listOf(answer(code = "NoRoute"), answer(distance = 9000.0), answer(waypoints = 1), "", "<html>", "[]",
            "{}", """{"code":"Ok","routes":[],"waypoints":[]}""").forEach { json ->
            assertThrows(json, Exception::class.java) { RoadRoutes.parse(json, 2) }
        }
    }

    @Test fun loadIdentifiesTheAppAndAsksOnlyOnceForTheSameTrip() = server("200 OK", answer()) { url, seen ->
        val trip = listOf(start, stop)
        assertNull(RoadRoutes.cached(trip))
        val road = RoadRoutes.load(trip, url)
        assertEquals(road, RoadRoutes.load(trip, url))
        assertEquals(road, RoadRoutes.cached(trip))
        assertEquals(1, seen.size)
        assertTrue(seen.single().second.contains("User-Agent: WhereToGo"))
    }

    @Test fun requestsStayAtLeastOneSecondApart() = server("200 OK", answer()) { url, seen ->
        listOf(24.1, 24.2, 24.3).map { latitude ->
            thread { RoadRoutes.load(listOf(start, stop.copy(latitude = latitude)), url) }
        }.forEach { it.join() }
        val times = seen.map { it.first }.sorted()
        assertEquals(3, times.size)
        times.zipWithNext().forEach { (a, b) -> assertTrue(b - a >= 1_000_000_000L) }
    }

    @Test fun refusedAndSilentServersEndInAnExceptionAndAreNotRemembered() {
        val trip = listOf(start, stop.copy(latitude = 24.4))
        server("429 Too Many Requests", "") { url, _ ->
            assertThrows(IOException::class.java) { RoadRoutes.load(trip, url) }
        }
        server("200 OK", answer(), delayMs = 8000) { url, _ ->
            val began = System.nanoTime()
            assertThrows(IOException::class.java) { RoadRoutes.load(trip, url) }
            assertTrue(System.nanoTime() - began < 10_000_000_000L)
        }
        assertNull(RoadRoutes.cached(trip))
    }

    @Test fun mapZoomsOutOnlyWhenTheRoadLeavesIt() {
        val stops = listOf(start, stop)
        val plain = RouteMapGeometry.fit(stops, 360.0, 280.0)
        assertEquals(plain, RouteMapGeometry.fitRoad(stops, emptyList(), 360.0, 280.0))
        assertEquals(plain, RouteMapGeometry.fitRoad(stops, listOf(Departure("road", 24.95, 121.29)), 360.0, 280.0))
        val detour = Departure("road", 24.9, 121.6)
        val wide = RouteMapGeometry.fitRoad(stops, listOf(detour), 360.0, 280.0)
        assertTrue(wide.zoom < plain.zoom)
        (stops + detour).forEach { assertTrue(wide.point(it).x in 0.0..360.0 && wide.point(it).y in 0.0..280.0) }
    }
}
