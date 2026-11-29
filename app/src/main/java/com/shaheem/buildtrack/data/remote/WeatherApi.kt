package com.shaheem.buildtrack.data.remote

import com.shaheem.buildtrack.data.local.CacheDao
import com.shaheem.buildtrack.data.local.WeatherCacheEntity
import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit

data class WeatherResponse(val current: CurrentWeather)

data class CurrentWeather(
    @param:Json(name = "temperature_2m") val temperature: Double,
    @param:Json(name = "relative_humidity_2m") val humidity: Double,
    val precipitation: Double,
    @param:Json(name = "weather_code") val weatherCode: Int
)

fun weatherDescription(code: Int): String = when (code) {
    0 -> "Clear sky"
    1 -> "Mainly clear"
    2 -> "Partly cloudy"
    3 -> "Overcast"
    45, 48 -> "Foggy conditions"
    51, 53, 55 -> "Light drizzle"
    56, 57 -> "Freezing drizzle"
    61 -> "Slight rain"
    63 -> "Moderate rain"
    65 -> "Heavy rain"
    66, 67 -> "Freezing rain"
    71, 73, 75 -> "Snowfall"
    77 -> "Snow grains"
    80, 81, 82 -> "Rain showers"
    85, 86 -> "Snow showers"
    95, 96, 99 -> "Thunderstorm alert"
    else -> "Weather code $code"
}

fun constructionAdvisory(temperature: Double, humidity: Double, precipitation: Double, weatherCode: Int): String {
    return when {
        weatherCode in listOf(95, 96, 99) -> "Severe Thunderstorm in forecast. Consult the site safety plan and responsible supervisor."
        precipitation > 2.0 -> "Heavy Rain in this weather sample. Site work decisions require an on-site assessment."
        precipitation > 0.1 -> "Drizzle / Light Rain: Exercise caution on slippery steelwork and damp scaffolding."
        humidity > 85.0 -> "High Humidity in this weather sample. Check material specifications and site conditions."
        temperature > 34.0 -> "High Heat Warning: Ensure adequate hydration for site labour and cure concrete with damp burlap."
        else -> "Favourable Site Conditions in this weather sample only. This is not authorization to work or a safety assessment."
    }
}

interface WeatherApi {
    @GET("v1/forecast")
    suspend fun current(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") fields: String = "temperature_2m,relative_humidity_2m,precipitation,weather_code"
    ): WeatherResponse

    companion object {
        val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

        fun create(baseUrl: String = "https://api.open-meteo.com/"): WeatherApi = Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build())
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(WeatherApi::class.java)
    }
}

data class WeatherResult(
    val data: WeatherCacheEntity?,
    val cached: Boolean,
    val advisory: String = "",
    val message: String = ""
)

class WeatherRepository(private val dao: CacheDao, private val api: WeatherApi = WeatherApi.create()) {
    suspend fun fetch(lat: Double, lng: Double): WeatherResult {
        val key = String.format(Locale.US, "%.3f,%.3f", lat, lng)
        return try {
            val current = api.current(lat, lng).current
            require(current.temperature.isFinite() && current.humidity in 0.0..100.0 && current.precipitation >= 0)
            val cache = WeatherCacheEntity(
                locationKey = key,
                temperature = current.temperature,
                humidity = current.humidity,
                precipitation = current.precipitation,
                weatherCode = current.weatherCode,
                fetchedAt = System.currentTimeMillis()
            )
            dao.putWeather(cache)
            val advisory = constructionAdvisory(current.temperature, current.humidity, current.precipitation, current.weatherCode)
            WeatherResult(cache, cached = false, advisory = advisory)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            val cached = dao.weather(key)
            val advisory = cached?.let { constructionAdvisory(it.temperature, it.humidity, it.precipitation, it.weatherCode) } ?: ""
            WeatherResult(cached, cached = true, advisory = advisory, message = "Live site weather unavailable. Defect reporting still active.")
        }
    }
}

