/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Somewhere to look at the sky of. */
internal data class City(val name: String, val region: String, val latitude: Double, val longitude: Double) {
    val key
        get() = "$latitude,$longitude"
}

/** The sky at an hour. [at] is in milliseconds. */
internal data class Hour(
    val at: Long,
    val degrees: Double,
    val code: Int,
    val day: Boolean,
    val rain: Int,
    /** In millimetres. */
    val water: Double,
    val wind: Double,
    val gusts: Double,
)

internal data class Day(
    val at: Long,
    val code: Int,
    val low: Double,
    val high: Double,
    val rain: Int,
    val sunrise: Long,
    val sunset: Long,
    val uv: Double,
    val water: Double,
)

internal data class Sky(
    val zone: TimeZone,
    val degrees: Double,
    val feels: Double,
    val humidity: Int,
    val dew: Double,
    val day: Boolean,
    val code: Int,
    val wind: Double,
    val gusts: Double,
    val from: Int,
    val pressure: Double,
    val sight: Double,
    val hours: List<Hour>,
    val days: List<Day>,
    val latitude: Double,
    val longitude: Double,
    /** The index of the air now and the one of yesterday at this time, if it is known. */
    val air: Pair<Int, Int?>? = null,
    /** What the highest of a day like today uses to be, by the last years. */
    val usual: Double? = null,
)

/**
 * The cities that were chosen and what the sky does there. Nothing asks for the place of the phone:
 * only the coordinates of those cities leave it, towards Open-Meteo.
 */
internal class Almanac private constructor(private val context: Context) {
    private val file = AtomicFile(File(context.filesDir, "weather.json"))
    private val read = HashMap<String, Long>()

    var cities by mutableStateOf(emptyList<City>())
        private set

    var skies by mutableStateOf(emptyMap<String, Sky>())
        private set

    init {
        try {
            val whole = JSONObject(String(file.readFully()))
            val list = whole.getJSONArray("cities")
            cities = List(list.length()) {
                val one = list.getJSONObject(it)
                City(
                    one.getString("name"),
                    one.optString("region"),
                    one.getDouble("latitude"),
                    one.getDouble("longitude"),
                )
            }
        } catch (e: IOException) {
            // There is none yet.
        } catch (e: JSONException) {
            cities = emptyList()
        }
    }

    private fun write() {
        val list = JSONArray()
        for (city in cities) {
            list.put(
                JSONObject()
                    .put("name", city.name)
                    .put("region", city.region)
                    .put("latitude", city.latitude)
                    .put("longitude", city.longitude)
            )
        }
        val stream = file.startWrite()
        try {
            stream.write(JSONObject().put("cities", list).toString().toByteArray())
            file.finishWrite(stream)
        } catch (e: IOException) {
            file.failWrite(stream)
        }
    }

    fun add(city: City) {
        if (cities.any { it.key == city.key }) return
        cities = cities + city
        write()
        if (cities.size == 1) WeatherWidget.refresh(context)
    }

    fun remove(city: City) {
        cities = cities - city
        skies = skies - city.key
        write()
        WeatherWidget.refresh(context)
    }

    /** Looks again at the sky of [city], unless it has just been done. False if it could not. */
    suspend fun look(city: City): Boolean {
        val now = System.currentTimeMillis()
        if (city.key in skies && now - (read[city.key] ?: 0) < FRESH) return true
        val sky =
            try {
                withContext(Dispatchers.IO) {
                    val whole = JSONObject(get(FORECAST.format(Locale.ROOT, city.latitude, city.longitude)))
                    parse(whole, city).copy(air = skies[city.key]?.air, usual = skies[city.key]?.usual)
                }
            } catch (e: IOException) {
                return false
            } catch (e: JSONException) {
                return false
            }
        read[city.key] = now
        skies = skies + (city.key to sky)
        if (city == cities.firstOrNull()) WeatherWidget.refresh(context)
        // What comes from other places does not hold the rest back.
        val air = air(city)
        val usual = sky.usual ?: usual(city, sky.zone)
        skies[city.key]?.let { skies = skies + (city.key to it.copy(air = air ?: it.air, usual = usual)) }
        return true
    }

    private suspend fun air(city: City): Pair<Int, Int?>? =
        try {
            withContext(Dispatchers.IO) {
                val hours = JSONObject(get(AIR.format(Locale.ROOT, city.latitude, city.longitude))).getJSONObject("hourly")
                val times = hours.getJSONArray("time")
                val values = hours.getJSONArray("us_aqi")
                val now = System.currentTimeMillis() / 1000
                val at = (0 until times.length()).lastOrNull { times.getLong(it) <= now && !values.isNull(it) }
                at?.let { values.getInt(it) to if (it >= 24 && !values.isNull(it - 24)) values.getInt(it - 24) else null }
            }
        } catch (e: IOException) {
            null
        } catch (e: JSONException) {
            null
        }

    /** The week around this day, in each one of the last ten years. */
    private suspend fun usual(city: City, zone: TimeZone): Double? =
        try {
            withContext(Dispatchers.IO) {
                val today = LocalDate.now(zone.toZoneId())
                val days =
                    JSONObject(
                            get(
                                PAST.format(
                                    Locale.ROOT,
                                    city.latitude,
                                    city.longitude,
                                    today.minusYears(10).minusDays(3),
                                    today.minusYears(1).plusDays(3),
                                )
                            )
                        )
                        .getJSONObject("daily")
                val times = days.getJSONArray("time")
                val highs = days.getJSONArray("temperature_2m_max")
                val near =
                    (0 until times.length()).filter {
                        val far = LocalDate.parse(times.getString(it)).dayOfYear - today.dayOfYear
                        !highs.isNull(it) && (abs(far) <= 3 || abs(far) >= 362)
                    }
                if (near.isEmpty()) null else near.sumOf { highs.getDouble(it) } / near.size
            }
        } catch (e: IOException) {
            null
        } catch (e: JSONException) {
            null
        }

    /** The cities whose name begins so, or null if nobody answers. */
    suspend fun search(name: String): List<City>? =
        try {
            withContext(Dispatchers.IO) {
                val found =
                    JSONObject(get(SEARCH.format(URLEncoder.encode(name, "UTF-8"), Locale.getDefault().language)))
                        .optJSONArray("results") ?: JSONArray()
                List(found.length()) {
                    val one = found.getJSONObject(it)
                    City(
                        one.getString("name"),
                        listOf(one.optString("admin1"), one.optString("country"))
                            .filter(String::isNotEmpty)
                            .distinct()
                            .joinToString(", "),
                        one.getDouble("latitude"),
                        one.getDouble("longitude"),
                    )
                }
            }
        } catch (e: IOException) {
            null
        } catch (e: JSONException) {
            null
        }

    private fun get(address: String): String {
        val line = URL(address).openConnection() as HttpURLConnection
        line.connectTimeout = PATIENCE
        line.readTimeout = PATIENCE
        try {
            if (line.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${line.responseCode}")
            return line.inputStream.bufferedReader().use { it.readText() }
        } finally {
            line.disconnect()
        }
    }

    private fun parse(whole: JSONObject, city: City): Sky {
        val now = whole.getJSONObject("current")
        val hours = whole.getJSONObject("hourly")
        val days = whole.getJSONObject("daily")
        fun JSONObject.number(name: String, i: Int) = optJSONArray(name)?.optDouble(i, 0.0) ?: 0.0
        return Sky(
            latitude = city.latitude,
            longitude = city.longitude,
            zone = TimeZone.getTimeZone(whole.getString("timezone")),
            degrees = now.getDouble("temperature_2m"),
            feels = now.optDouble("apparent_temperature", 0.0),
            humidity = now.optInt("relative_humidity_2m"),
            dew = now.optDouble("dew_point_2m", 0.0),
            day = now.optInt("is_day") == 1,
            code = now.optInt("weather_code"),
            wind = now.optDouble("wind_speed_10m", 0.0),
            gusts = now.optDouble("wind_gusts_10m", 0.0),
            from = now.optInt("wind_direction_10m"),
            pressure = now.optDouble("pressure_msl", 0.0),
            sight = now.optDouble("visibility", 0.0),
            hours =
                List(hours.getJSONArray("time").length()) {
                    Hour(
                        hours.getJSONArray("time").getLong(it) * 1000,
                        hours.number("temperature_2m", it),
                        hours.number("weather_code", it).toInt(),
                        hours.number("is_day", it) == 1.0,
                        hours.number("precipitation_probability", it).toInt(),
                        hours.number("precipitation", it),
                        hours.number("wind_speed_10m", it),
                        hours.number("wind_gusts_10m", it),
                    )
                },
            days =
                List(days.getJSONArray("time").length()) {
                    Day(
                        days.getJSONArray("time").getLong(it) * 1000,
                        days.number("weather_code", it).toInt(),
                        days.number("temperature_2m_min", it),
                        days.number("temperature_2m_max", it),
                        days.number("precipitation_probability_max", it).toInt(),
                        days.number("sunrise", it).toLong() * 1000,
                        days.number("sunset", it).toLong() * 1000,
                        days.number("uv_index_max", it),
                        days.number("precipitation_sum", it),
                    )
                },
        )
    }

    companion object {
        private const val PATIENCE = 12_000
        private const val FRESH = 15 * 60_000L
        private const val SEARCH = "https://geocoding-api.open-meteo.com/v1/search?name=%s&count=12&language=%s"
        private const val AIR =
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f" +
                "&hourly=us_aqi&past_days=1&forecast_days=2&timeformat=unixtime"
        private const val PAST =
            "https://archive-api.open-meteo.com/v1/archive?latitude=%.4f&longitude=%.4f" +
                "&start_date=%s&end_date=%s&daily=temperature_2m_max&timezone=auto"
        private const val FORECAST =
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,apparent_temperature,relative_humidity_2m,is_day,weather_code," +
                "wind_speed_10m,wind_gusts_10m,wind_direction_10m,pressure_msl,dew_point_2m,visibility" +
                "&hourly=temperature_2m,weather_code,is_day,precipitation_probability,precipitation,wind_speed_10m,wind_gusts_10m" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max," +
                "precipitation_sum,precipitation_probability_max" +
                "&timezone=auto&timeformat=unixtime&forecast_days=10"

        private var only: Almanac? = null

        fun of(context: Context) = only ?: Almanac(context.applicationContext).also { only = it }
    }
}
