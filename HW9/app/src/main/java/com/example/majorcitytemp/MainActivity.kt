package com.example.majorcitytemp

import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.gson.Gson
import com.google.gson.JsonParseException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

class MainActivity : AppCompatActivity() {

    // JSON 結構：{ "main": { "temp": 30.5, "humidity": 70, ... }, ... }
    data class WeatherResponse(val main: MainData?)
    data class MainData(val temp: Double, val humidity: Int)

    private val client = OkHttpClient()
    private lateinit var spinnerCity: Spinner
    private lateinit var btnGetWeather: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        spinnerCity = findViewById(R.id.spinnerCity)
        btnGetWeather = findViewById(R.id.btnGetWeather)

        // 把城市清單放進下拉選單
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, TAIWAN_CITIES)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCity.adapter = adapter

        btnGetWeather.setOnClickListener {
            fetchWeather(TAIWAN_CITIES[spinnerCity.selectedItemPosition])
        }
    }

    private fun fetchWeather(city: City) {
        // API Key 寫在 local.properties，編譯時放進 BuildConfig
        val apiKey = BuildConfig.OPENWEATHER_API_KEY
        if (apiKey.isBlank()) {
            showAlertDialog("Error", "Please set OPENWEATHER_API_KEY in local.properties")
            return
        }

        btnGetWeather.isEnabled = false // 查詢期間避免重複點擊
        // lifecycleScope 會在畫面關閉時自動取消，不會對已關閉的畫面跳出對話框
        lifecycleScope.launch {
            try {
                // 網路連線必須在背景執行緒執行
                val (title, message) = withContext(Dispatchers.IO) { requestWeather(city, apiKey) }
                showAlertDialog(title, message)
            } finally {
                btnGetWeather.isEnabled = true
            }
        }
    }

    /** 呼叫 OpenWeatherMap，回傳對話框的標題與內容。 */
    private fun requestWeather(city: City, apiKey: String): Pair<String, String> {
        val url = "https://api.openweathermap.org/data/2.5/weather" +
                "?lat=${city.lat}&lon=${city.lon}&units=metric&appid=$apiKey"
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return "Error" to "Failed to get data. Code: ${response.code}"
                }
                val weather: WeatherResponse? =
                    Gson().fromJson(response.body?.string(), WeatherResponse::class.java)
                val main = weather?.main ?: return "Error" to "No weather data"
                "Current Weather" to "City: ${city.name}\n" +
                        "Temperature: ${main.temp}°C\n" +
                        "Humidity: ${main.humidity}%"
            }
        } catch (e: IOException) {
            "Error" to "Network error: ${e.message}"
        } catch (e: JsonParseException) {
            "Error" to "Unexpected data: ${e.message}"
        }
    }

    private fun showAlertDialog(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }
}
