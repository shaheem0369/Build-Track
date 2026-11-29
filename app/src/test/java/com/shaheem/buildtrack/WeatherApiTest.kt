package com.shaheem.buildtrack

import com.shaheem.buildtrack.data.remote.WeatherApi
import com.shaheem.buildtrack.data.remote.WeatherResponse
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class WeatherApiTest {
    private val json = """{"current":{"temperature_2m":31.2,"relative_humidity_2m":82,"precipitation":1.5,"weather_code":63}}"""

    @Test
    fun parsesTypedJson() {
        val parsed = WeatherApi.moshi.adapter(WeatherResponse::class.java).fromJson(json)!!
        assertEquals(31.2, parsed.current.temperature, 0.001)
        assertEquals(82.0, parsed.current.humidity, 0.001)
        assertEquals(1.5, parsed.current.precipitation, 0.001)
        assertEquals(63, parsed.current.weatherCode)
    }

    @Test
    fun missingRequiredJsonIsRejected() {
        assertThrows(Exception::class.java) {
            WeatherApi.moshi.adapter(WeatherResponse::class.java).fromJson("{\"current\":{}}")
        }
    }

    @Test
    fun retrofitSendsCoordinatesAndFields() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody(json).setHeader("Content-Type", "application/json"))
            val result = WeatherApi.create(server.url("/").toString()).current(6.9271, 79.8612)
            assertEquals(82.0, result.current.humidity, 0.01)
            val req = server.takeRequest()
            assertEquals("6.9271", req.requestUrl!!.queryParameter("latitude"))
            assertEquals("79.8612", req.requestUrl!!.queryParameter("longitude"))
            assertTrue(req.requestUrl!!.queryParameter("current")!!.contains("precipitation"))
        }
    }

    @Test
    fun httpErrorPropagatesForCacheFallback() = runTest {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(503))
            try {
                WeatherApi.create(server.url("/").toString()).current(6.9271, 79.8612)
                fail("Expected HTTP 503 failure")
            } catch (e: retrofit2.HttpException) {
                assertEquals(503, e.code())
            }
        }
    }
}
