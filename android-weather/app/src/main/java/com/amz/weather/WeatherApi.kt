package com.amz.weather

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Place(val name: String, val country: String, val latitude: Double, val longitude: Double)
data class HourForecast(val time: String, val temperature: Int, val code: Int)
data class DayForecast(val day: String, val low: Int, val high: Int, val code: Int)
data class Weather(
    val place: String,
    val temperature: Int,
    val feelsLike: Int,
    val code: Int,
    val humidity: Int,
    val wind: Int,
    val uv: Double,
    val sunrise: String,
    val sunset: String,
    val hours: List<HourForecast>,
    val days: List<DayForecast>
)

object WeatherApi {
    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12_000
        connection.readTimeout = 12_000
        connection.requestMethod = "GET"
        return try {
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader().use { it.readText() }
            if (connection.responseCode !in 200..299) error("Weather service returned ${connection.responseCode}")
            body
        } finally {
            connection.disconnect()
        }
    }

    fun searchCity(query: String): List<Place> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val json = JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=7&language=en&format=json"))
        val results = json.optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).map { i ->
            val item = results.getJSONObject(i)
            Place(
                item.optString("name"),
                item.optString("country"),
                item.getDouble("latitude"),
                item.getDouble("longitude")
            )
        }
    }

    fun forecast(place: Place): Weather {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${place.latitude}&longitude=${place.longitude}" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,weather_code,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max" +
            "&forecast_days=7&timezone=auto"
        val root = JSONObject(get(url))
        val current = root.getJSONObject("current")
        val hourly = root.getJSONObject("hourly")
        val daily = root.getJSONObject("daily")
        val hourTimes = hourly.getJSONArray("time")
        val hourTemps = hourly.getJSONArray("temperature_2m")
        val hourCodes = hourly.getJSONArray("weather_code")
        val hours = (0 until minOf(24, hourTimes.length())).map { i ->
            HourForecast(hourTimes.getString(i).substringAfter("T"), hourTemps.getDouble(i).toInt(), hourCodes.getInt(i))
        }
        val dayTimes = daily.getJSONArray("time")
        val highs = daily.getJSONArray("temperature_2m_max")
        val lows = daily.getJSONArray("temperature_2m_min")
        val codes = daily.getJSONArray("weather_code")
        val days = (0 until dayTimes.length()).map { i ->
            val day = java.time.LocalDate.parse(dayTimes.getString(i))
                .dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())
            DayForecast(day, lows.getDouble(i).toInt(), highs.getDouble(i).toInt(), codes.getInt(i))
        }
        return Weather(
            place = place.name,
            temperature = current.getDouble("temperature_2m").toInt(),
            feelsLike = current.getDouble("apparent_temperature").toInt(),
            code = current.getInt("weather_code"),
            humidity = current.getInt("relative_humidity_2m"),
            wind = current.getDouble("wind_speed_10m").toInt(),
            uv = daily.getJSONArray("uv_index_max").optDouble(0, 0.0),
            sunrise = daily.getJSONArray("sunrise").optString(0).substringAfter("T"),
            sunset = daily.getJSONArray("sunset").optString(0).substringAfter("T"),
            hours = hours,
            days = days
        )
    }
}
