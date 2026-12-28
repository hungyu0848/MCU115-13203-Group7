package com.example.hw7bonus

import com.google.android.gms.maps.model.LatLng
import com.google.maps.DirectionsApi
import com.google.maps.GeoApiContext
import com.google.maps.android.PolyUtil
import com.google.maps.errors.ZeroResultsException
import com.google.maps.model.TravelMode

/** 向 Directions API 查詢路線。 */
class RouteService(private val geoApiContext: GeoApiContext) {

    /** 回傳路線上的座標；查無路線時回傳空的 List。這是網路呼叫，必須在背景執行緒執行。 */
    fun findRoute(origin: LatLng, destination: LatLng, mode: TravelMode): List<LatLng> {
        val request = DirectionsApi.newRequest(geoApiContext)
            .origin(com.google.maps.model.LatLng(origin.latitude, origin.longitude))
            .destination(com.google.maps.model.LatLng(destination.latitude, destination.longitude))
            .mode(mode)

        val result = try {
            request.await()
        } catch (e: ZeroResultsException) {
            return emptyList()
        }
        val route = result.routes.firstOrNull() ?: return emptyList()
        return PolyUtil.decode(route.overviewPolyline.encodedPath)
    }
}
