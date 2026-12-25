/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What a face of StandBy is, in the order in which the gallery shows them. */
internal enum class FaceKind(val title: Int, val says: Int) {
    WEATHER(R.string.standby_weather, R.string.standby_weather_says),
    PHOTOS(R.string.standby_photos, R.string.standby_photos_says),
    MODULAR(R.string.standby_modular, R.string.standby_modular_says),
    ANALOG(R.string.standby_analog, R.string.standby_analog_says),
    DIGITAL(R.string.standby_digital, R.string.standby_digital_says),
    CALENDAR(R.string.standby_calendar, R.string.standby_calendar_says),
}

/** What can be changed in a face. */
internal enum class FaceTab(val title: Int) {
    CONTENT(R.string.standby_tab_content),
    POSITION(R.string.standby_tab_position),
    STYLE(R.string.standby_tab_style),
    INFO(R.string.standby_tab_info),
    COLOR(R.string.standby_tab_color),
    NUMERALS(R.string.standby_tab_numerals),
    WIDGETS(R.string.standby_tab_widgets),
}

/** What each half of the dashboard can show. */
internal enum class HalfWidget(val title: Int) {
    DATE(R.string.standby_half_date),
    CLOCK(R.string.standby_half_clock),
    MONTH(R.string.standby_half_month),
    WEATHER(R.string.standby_half_weather),
    FORECAST(R.string.standby_half_forecast),
    DIGITS(R.string.standby_half_digits),
}

/** The small words beside a clock. */
internal enum class SmallWidget(val title: Int) {
    NONE(R.string.standby_small_none),
    DATE(R.string.standby_small_date),
    TIME(R.string.standby_small_time),
    WEATHER(R.string.standby_small_weather),
    BATTERY(R.string.standby_small_battery),
    ALARM(R.string.standby_small_alarm),
}

/** The figures of a clock. */
internal enum class Script(val title: Int, private val zero: Char) {
    WESTERN(R.string.standby_script_western, '0'),
    EASTERN(R.string.standby_script_eastern, '\u0660'),
    DEVANAGARI(R.string.standby_script_devanagari, '\u0966');

    fun write(text: String) =
        if (this == WESTERN) text
        else String(CharArray(text.length) { if (text[it] in '0'..'9') zero + (text[it] - '0') else text[it] })
}

/**
 * Colours that go together: the ground, what is written on it, the same more quietly and what
 * stands out. In the dark the ground is black, and [night] writes over it.
 */
internal class Hue(val ground: Int, val ink: Int, val soft: Int, val mark: Int, val night: Int)

internal val HUES =
    listOf(
        Hue(0xFF9D948C.toInt(), 0xFF16130F.toInt(), 0xFFFFFFFF.toInt(), 0xFF544D46.toInt(), 0xFFA09890.toInt()),
        Hue(0xFF8AA6A8.toInt(), 0xFF070B0B.toInt(), 0xFFDDEBEC.toInt(), 0xFF39494B.toInt(), 0xFF8AA6A8.toInt()),
        Hue(0xFFA39097.toInt(), 0xFF1A1014.toInt(), 0xFFF3E6EB.toInt(), 0xFF5A4750.toInt(), 0xFFA39097.toInt()),
        Hue(0xFF9A9B1E.toInt(), 0xFFF1EE86.toInt(), 0xFFF9F7C4.toInt(), 0xFFE0442E.toInt(), 0xFFC9CB3A.toInt()),
        Hue(0xFFFFA62E.toInt(), 0xFF4A2A05.toInt(), 0xFFFBE58B.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFA62E.toInt()),
        Hue(0xFFF7E27A.toInt(), 0xFF3B2E06.toInt(), 0xFFFFFBE0.toInt(), 0xFFE07B1F.toInt(), 0xFFF2DA3C.toInt()),
        Hue(0xFFE0604A.toInt(), 0xFF3A0D07.toInt(), 0xFFFFD6CE.toInt(), 0xFFFFE36B.toInt(), 0xFFE0604A.toInt()),
        Hue(0xFFFFC2D1.toInt(), 0xFF5A2233.toInt(), 0xFFFFFFFF.toInt(), 0xFFD9486B.toInt(), 0xFFFF9DB6.toInt()),
        Hue(0xFFCC3A68.toInt(), 0xFF2E0514.toInt(), 0xFFFFC7D8.toInt(), 0xFFFFE36B.toInt(), 0xFFE0527F.toInt()),
        Hue(0xFF6C65A2.toInt(), 0xFF17132F.toInt(), 0xFFC6C0EC.toInt(), 0xFFFFD66B.toInt(), 0xFF9A92DC.toInt()),
        Hue(0xFFA9BDE2.toInt(), 0xFF263A66.toInt(), 0xFFFFFFFF.toInt(), 0xFF3F63B4.toInt(), 0xFFA9BDE2.toInt()),
        Hue(0xFF4A70A6.toInt(), 0xFF1E2E48.toInt(), 0xFFA9C3EC.toInt(), 0xFFFFD60A.toInt(), 0xFF6F9BD8.toInt()),
        Hue(0xFF2178A8.toInt(), 0xFF4A1820.toInt(), 0xFFBFE4F7.toInt(), 0xFFF4DB4A.toInt(), 0xFF45A9DC.toInt()),
        Hue(0xFF378852.toInt(), 0xFF0B2A15.toInt(), 0xFFA9CDB4.toInt(), 0xFFF4DB4A.toInt(), 0xFF57B476.toInt()),
        Hue(0xFF8EA888.toInt(), 0xFF000000.toInt(), 0xFFE4EEDF.toInt(), 0xFFFFFFFF.toInt(), 0xFF9DBB96.toInt()),
        Hue(0xFFA86A1C.toInt(), 0xFFFFB300.toInt(), 0xFFFFE0A3.toInt(), 0xFF2F6E86.toInt(), 0xFFD68E33.toInt()),
        Hue(0xFFE6E6E6.toInt(), 0xFF0058E0.toInt(), 0xFFFF3B40.toInt(), 0xFFFF3B40.toInt(), 0xFFE6E6E6.toInt()),
    )

/** One of the faces that the phone keeps. The numbers are places in the lists above. */
internal data class StandFace(
    val kind: FaceKind,
    val style: Int = 0,
    /** -1 is the one that each kind has of its own. */
    val hue: Int = -1,
    /** 0 as the phone is, 1 dark and 2 light. */
    val shade: Int = 0,
    val script: Int = 0,
    val first: Int = 0,
    val second: Int = 0,
    val info: Int = 0,
) {
    val tabs
        get() =
            when (kind) {
                FaceKind.MODULAR -> listOf(FaceTab.WIDGETS, FaceTab.COLOR)
                FaceKind.WEATHER -> listOf(FaceTab.STYLE, FaceTab.INFO)
                FaceKind.PHOTOS -> listOf(FaceTab.CONTENT, FaceTab.POSITION, FaceTab.COLOR, FaceTab.NUMERALS)
                FaceKind.CALENDAR -> listOf(FaceTab.STYLE, FaceTab.COLOR, FaceTab.NUMERALS)
                else -> listOf(FaceTab.STYLE, FaceTab.COLOR, FaceTab.NUMERALS, FaceTab.WIDGETS)
            }

    fun write(): JSONObject =
        JSONObject()
            .put("kind", kind.name)
            .put("style", style)
            .put("hue", hue)
            .put("shade", shade)
            .put("script", script)
            .put("first", first)
            .put("second", second)
            .put("info", info)

    companion object {
        /** How many styles each kind has. */
        fun styles(kind: FaceKind) =
            when (kind) {
                FaceKind.ANALOG -> 3
                FaceKind.DIGITAL -> 5
                FaceKind.WEATHER -> 2
                FaceKind.CALENDAR -> 3
                FaceKind.PHOTOS -> 4
                FaceKind.MODULAR -> 1
            }

        private val DATE = SmallWidget.DATE.ordinal
        private val TIME = SmallWidget.TIME.ordinal

        fun analog(style: Int, hue: Int, shade: Int = 2) =
            StandFace(FaceKind.ANALOG, style, hue, shade, first = TIME, second = DATE)

        fun digital(style: Int, hue: Int, shade: Int = 2) =
            StandFace(FaceKind.DIGITAL, style, hue, shade, first = DATE, second = SmallWidget.WEATHER.ordinal)

        fun modular(first: HalfWidget, second: HalfWidget, hue: Int, shade: Int = 2) =
            StandFace(FaceKind.MODULAR, hue = hue, shade = shade, first = first.ordinal, second = second.ordinal)

        fun calendar(style: Int, hue: Int) = StandFace(FaceKind.CALENDAR, style, hue, 2)

        /** Those that a phone starts with. */
        fun few(hasPhotos: Boolean) =
            listOfNotNull(
                modular(HalfWidget.DATE, HalfWidget.CLOCK, -1, 1),
                StandFace(FaceKind.PHOTOS, 1).takeIf { hasPhotos },
                analog(2, 0, 1),
                digital(0, 11),
                StandFace(FaceKind.WEATHER),
                calendar(2, 16),
            )

        /** What the gallery offers of each kind. */
        fun offers(kind: FaceKind) =
            when (kind) {
                FaceKind.WEATHER ->
                    listOf(
                        StandFace(kind, info = 2),
                        StandFace(kind, info = 0),
                        StandFace(kind, info = 1),
                        StandFace(kind, 1),
                    )
                FaceKind.PHOTOS -> List(4) { StandFace(kind, (it + 3) % 4) }
                FaceKind.MODULAR ->
                    listOf(
                        modular(HalfWidget.DATE, HalfWidget.CLOCK, 5),
                        modular(HalfWidget.MONTH, HalfWidget.WEATHER, 7),
                        modular(HalfWidget.CLOCK, HalfWidget.FORECAST, 10),
                        modular(HalfWidget.DIGITS, HalfWidget.MONTH, 14),
                    )
                FaceKind.ANALOG ->
                    listOf(
                        analog(0, 10), analog(1, 1), analog(2, 0), analog(0, 13), analog(1, 8),
                        analog(2, 9), analog(0, 3), analog(1, 12), analog(2, 15),
                    )
                FaceKind.DIGITAL ->
                    listOf(digital(0, 11), digital(1, 14), digital(2, 7), digital(3, 4), digital(4, 9))
                FaceKind.CALENDAR ->
                    listOf(
                        calendar(0, 4), calendar(1, 13), calendar(0, 9), calendar(2, 16), calendar(2, 7),
                        calendar(2, 10),
                    )
            }

        fun read(memory: SharedPreferences): List<StandFace>? {
            val text = memory.getString(FACES, null) ?: return null
            return try {
                val all = JSONArray(text)
                List(all.length()) { i ->
                    val one = all.getJSONObject(i)
                    StandFace(
                        FaceKind.valueOf(one.getString("kind")),
                        one.optInt("style"),
                        one.optInt("hue", -1),
                        one.optInt("shade"),
                        one.optInt("script"),
                        one.optInt("first"),
                        one.optInt("second"),
                        one.optInt("info"),
                    )
                }.takeIf { it.isNotEmpty() }
            } catch (_: JSONException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        fun write(memory: SharedPreferences, faces: List<StandFace>) {
            val all = JSONArray()
            for (face in faces) all.put(face.write())
            memory.edit().putString(FACES, all.toString()).apply()
        }

        private const val FACES = "faces"
    }
}
