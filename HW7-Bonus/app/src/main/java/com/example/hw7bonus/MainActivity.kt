package com.example.hw7bonus

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import com.google.maps.GeoApiContext
import com.google.maps.model.TravelMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity(), OnMapReadyCallback {

    private val taipei101 = LatLng(25.033611, 121.565000)
    private val taipeiMainStation = LatLng(25.047924, 121.517081)

    private var map: GoogleMap? = null
    private var geoApiContext: GeoApiContext? = null
    private var routeLine: Polyline? = null
    private var routeJob: Job? = null
    private var selectedMode = TravelMode.WALKING

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { showMyLocation() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        // 旋轉螢幕後保留使用者選的交通方式，預設為走路
        savedInstanceState?.getString(KEY_MODE)?.let { selectedMode = TravelMode.valueOf(it) }

        findViewById<Button>(R.id.btnDriving).setOnClickListener { drawRoute(TravelMode.DRIVING) }
        findViewById<Button>(R.id.btnWalking).setOnClickListener { drawRoute(TravelMode.WALKING) }
        findViewById<Button>(R.id.btnBicycling).setOnClickListener { drawRoute(TravelMode.BICYCLING) }

        val mapFragment = supportFragmentManager.findFragmentById(R.id.map) as SupportMapFragment
        mapFragment.getMapAsync(this)
    }

    override fun onMapReady(googleMap: GoogleMap) {
        map = googleMap
        // 地圖底部留白，避免按鈕蓋住 Google 標誌
        findViewById<View>(R.id.buttonBar).doOnLayout { googleMap.setPadding(0, 0, 0, it.height) }

        googleMap.addMarker(
            MarkerOptions().position(taipei101).title(getString(R.string.taipei_101))
        )
        googleMap.addMarker(
            MarkerOptions().position(taipeiMainStation).title(getString(R.string.taipei_main_station))
        )
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(25.04, 121.54), 13f))

        if (hasLocationPermission()) {
            showMyLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }

        drawRoute(selectedMode)
    }

    /** 依交通方式查詢路線，並取代地圖上原本的路線。 */
    private fun drawRoute(mode: TravelMode) {
        selectedMode = mode
        val googleMap = map ?: return // 地圖還沒準備好，onMapReady 會再畫一次

        // 取消上一次的查詢並清掉舊路線，避免連續點按時畫出錯的路線
        routeJob?.cancel()
        routeLine?.remove()
        routeLine = null

        val apiKey = readApiKey()
        if (apiKey.isNullOrEmpty()) {
            showToast(getString(R.string.missing_api_key))
            return
        }
        val context = geoApiContext
            ?: GeoApiContext.Builder().apiKey(apiKey).build().also { geoApiContext = it }

        routeJob = lifecycleScope.launch {
            try {
                val path = withContext(Dispatchers.IO) {
                    RouteService(context).findRoute(taipei101, taipeiMainStation, mode)
                }
                if (path.isEmpty()) {
                    showToast(getString(R.string.route_not_found, modeName(mode)))
                } else {
                    routeLine = googleMap.addPolyline(
                        PolylineOptions().addAll(path).color(Color.RED).width(15f)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Directions API 查詢失敗", e)
                showToast(getString(R.string.route_failed, modeName(mode), e.message))
            }
        }
    }

    private fun readApiKey(): String? =
        packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA)
            .metaData?.getString("com.google.android.geo.API_KEY")

    private fun modeName(mode: TravelMode): String = getString(
        when (mode) {
            TravelMode.DRIVING -> R.string.driving
            TravelMode.BICYCLING -> R.string.bicycling
            else -> R.string.walking
        }
    )

    private fun hasLocationPermission(): Boolean =
        listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ).any { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

    @SuppressLint("MissingPermission") // 已用 hasLocationPermission() 檢查
    private fun showMyLocation() {
        if (hasLocationPermission()) map?.isMyLocationEnabled = true
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_MODE, selectedMode.name)
    }

    override fun onDestroy() {
        geoApiContext?.shutdown()
        super.onDestroy()
    }

    private companion object {
        const val TAG = "HW7"
        const val KEY_MODE = "mode"
    }
}
