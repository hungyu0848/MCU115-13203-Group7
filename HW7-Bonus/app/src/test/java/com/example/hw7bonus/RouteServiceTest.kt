package com.example.hw7bonus

import com.google.android.gms.maps.model.LatLng
import com.google.maps.GeoApiContext
import com.google.maps.errors.RequestDeniedException
import com.google.maps.model.TravelMode
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 用本機假伺服器代替 Google，檢查送出的請求與回應的處理。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RouteServiceTest {
    private val server = MockWebServer()
    private lateinit var context: GeoApiContext
    private val origin = LatLng(25.033611, 121.565)
    private val destination = LatLng(25.047924, 121.517081)

    @Before
    fun setUp() {
        server.start()
        context = GeoApiContext.Builder()
            .apiKey("AIzaTestKey")
            .baseUrlOverride(server.url("/").toString().removeSuffix("/"))
            .build()
    }

    @After
    fun tearDown() {
        context.shutdown()
        server.shutdown()
    }

    private fun reply(json: String) = server.enqueue(MockResponse().setBody(json))

    @Test
    fun eachModeIsSentToDirectionsApi() {
        for ((mode, expected) in listOf(
            TravelMode.DRIVING to "driving",
            TravelMode.WALKING to "walking",
            TravelMode.BICYCLING to "bicycling"
        )) {
            reply("""{"status":"OK","routes":[]}""")
            RouteService(context).findRoute(origin, destination, mode)

            val url = server.takeRequest().requestUrl!!
            assertEquals("/maps/api/directions/json", url.encodedPath)
            assertEquals(expected, url.queryParameter("mode"))
            assertEquals("25.03361100,121.56500000", url.queryParameter("origin"))
            assertEquals("25.04792400,121.51708100", url.queryParameter("destination"))
        }
    }

    @Test
    fun overviewPolylineIsDecoded() {
        // Google 文件的範例編碼
        reply("""{"status":"OK","routes":[{"overview_polyline":{"points":"_p~iF~ps|U_ulLnnqC_mqNvxq`@"}}]}""")
        val path = RouteService(context).findRoute(origin, destination, TravelMode.WALKING)

        assertEquals(3, path.size)
        assertEquals(38.5, path[0].latitude, 1e-5)
        assertEquals(-120.2, path[0].longitude, 1e-5)
        assertEquals(43.252, path[2].latitude, 1e-5)
        assertEquals(-126.453, path[2].longitude, 1e-5)
    }

    @Test
    fun zeroResultsReturnsEmptyPath() {
        reply("""{"status":"ZERO_RESULTS","routes":[]}""")
        assertTrue(RouteService(context).findRoute(origin, destination, TravelMode.BICYCLING).isEmpty())
    }

    @Test
    fun deniedKeyThrows() {
        reply("""{"status":"REQUEST_DENIED","error_message":"bad key","routes":[]}""")
        assertThrows(RequestDeniedException::class.java) {
            RouteService(context).findRoute(origin, destination, TravelMode.WALKING)
        }
    }
}
