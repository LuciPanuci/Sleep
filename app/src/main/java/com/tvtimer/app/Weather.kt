package com.tvtimer.app

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class WeatherResult(
    val temperatureC: Double?,
    val description: String?,
    val location: String?
)

object WeatherService {
    private val executor = Executors.newSingleThreadExecutor()

    fun fetchCurrent(context: Context, callback: (WeatherResult?) -> Unit) {
        fetchCurrent(context, null, callback)
    }

    fun fetchCurrent(context: Context, customLocation: String?, callback: (WeatherResult?) -> Unit) {
        executor.execute {
            try {
                val (lat, lon) = if (customLocation.isNullOrEmpty()) {
                    // Use default location instead of device location for Chinese ROMs
                    getCoordinatesForLocation("Corfu, Greece") ?: (44.4268 to 26.1025)
                } else {
                    getCoordinatesForLocation(customLocation) ?: (44.4268 to 26.1025)
                }
                
                val url = URL("http://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&timezone=auto")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                conn.inputStream.use { stream ->
                    val body = stream.reader().readText()
                    Log.d("SleepTimer", "Weather API response: $body")
                    val json = JSONObject(body)
                    val current = json.optJSONObject("current")
                    val temp = current?.optDouble("temperature_2m")
                    val code = current?.optInt("weather_code")
                    val desc = codeToDescription(code)
                    val locationName = customLocation ?: "Current Location"
                    Log.d("SleepTimer", "Weather parsed - Temp: $temp°C, Code: $code, Desc: $desc, Location: $locationName")
                    callback(WeatherResult(temp, desc, locationName))
                }
            } catch (e: Exception) {
                Log.e("SleepTimer", "Weather fetch failed", e)
                callback(null)
            }
        }
    }

    private fun getLatLon(context: Context): Pair<Double, Double>? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = lm.getProviders(true)
            var best: Location? = null
            for (p in providers) {
                val l = lm.getLastKnownLocation(p) ?: continue
                if (best == null || l.accuracy < best!!.accuracy) best = l
            }
            best?.let { it.latitude to it.longitude }
        } catch (_: SecurityException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun getCoordinatesForLocation(location: String): Pair<Double, Double>? {
        return try {
            // Simple geocoding using Open-Meteo's geocoding API
            val encodedLocation = java.net.URLEncoder.encode(location, "UTF-8")
            val url = URL("http://geocoding-api.open-meteo.com/v1/search?name=$encodedLocation&count=1&language=en&format=json")
            Log.d("SleepTimer", "Geocoding URL: $url")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
            }
            conn.inputStream.use { stream ->
                val body = stream.reader().readText()
                Log.d("SleepTimer", "Geocoding response: $body")
                val json = JSONObject(body)
                val results = json.optJSONArray("results")
                if (results != null && results.length() > 0) {
                    val first = results.getJSONObject(0)
                    val lat = first.getDouble("latitude")
                    val lon = first.getDouble("longitude")
                    Log.d("SleepTimer", "Geocoding success - Lat: $lat, Lon: $lon for $location")
                    lat to lon
                } else {
                    Log.w("SleepTimer", "No geocoding results found for: $location")
                    null
                }
            }
        } catch (e: Exception) {
            Log.e("SleepTimer", "Geocoding failed for: $location", e)
            null
        }
    }

    private fun codeToDescription(code: Int?): String? {
        return when (code) {
            0 -> "Clear"
            1, 2, 3 -> "Cloudy"
            45, 48 -> "Fog"
            51, 53, 55 -> "Drizzle"
            61, 63, 65 -> "Rain"
            71, 73, 75 -> "Snow"
            80, 81, 82 -> "Showers"
            95 -> "Thunder"
            96, 99 -> "Storm"
            else -> null
        }
    }
}

