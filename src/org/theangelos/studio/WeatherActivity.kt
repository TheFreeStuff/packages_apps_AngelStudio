/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import org.theangelos.ui.components.AngelText
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelTypeface
import org.theangelos.ui.theme.AngelTheme
import org.theangelos.ui.theme.BigFigures

internal val Soft = Color.White.copy(alpha = 0.6f)
internal val Rain = Color(0xFF5AC8FA)
internal val Sun = Color(0xFFFFD52E)

/** The sky of the cities that were chosen, for the iOS UltraTheme. */
class WeatherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The sky is dark enough for white letters at any hour.
        enableEdgeToEdge(
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val almanac = Almanac.of(this)
        setContent {
            AngelTheme {
                var chosen by remember { mutableIntStateOf(0) }
                var lists by remember { mutableStateOf(almanac.cities.isEmpty()) }
                BackHandler(lists && almanac.cities.isNotEmpty()) { lists = false }
                AnimatedContent(
                    lists,
                    Modifier.fillMaxSize().background(Color.Black),
                    transitionSpec = {
                        val move = spring<Float>(1f, 420f)
                        (fadeIn(move) + scaleIn(move, 0.92f)).togetherWith(fadeOut(move) + scaleOut(move, 0.92f))
                    },
                    label = "weather",
                ) { list ->
                    if (list || almanac.cities.isEmpty()) {
                        Cities(almanac) {
                            chosen = it
                            lists = false
                        }
                    } else {
                        Pages(almanac, chosen, { chosen = it }) { lists = true }
                    }
                }
            }
        }
    }
}

// The cities

@Composable
private fun Cities(almanac: Almanac, onOpen: (Int) -> Unit) {
    var words by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<City>?>(null) }
    var wrong by remember { mutableStateOf(false) }
    var edits by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    LaunchedEffect(words) {
        found = null
        wrong = false
        if (words.trim().length < 2) return@LaunchedEffect
        // Not one question for each letter.
        delay(350)
        found = almanac.search(words.trim())
        wrong = found == null
    }
    LaunchedEffect(almanac.cities) { for (city in almanac.cities) almanac.look(city) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AngelText(
                    stringResource(R.string.weather),
                    Modifier.weight(1f),
                    Color.White,
                    34.sp,
                    FontWeight.Bold,
                )
                if (almanac.cities.isNotEmpty()) {
                    Box(
                        Modifier.nightGlass().clickable(role = Role.Button) { edits = !edits }.padding(horizontal = 18.dp),
                        Alignment.Center,
                    ) {
                        AngelText(
                            stringResource(if (edits) R.string.weather_done else R.string.weather_edit),
                            color = Color.White,
                            size = 17.sp,
                            weight = FontWeight.Medium,
                        )
                    }
                }
            }
            val results = found
            if (words.isNotBlank()) {
                if (wrong) Word(stringResource(R.string.weather_wrong))
                else if (results != null && results.isEmpty()) Word(stringResource(R.string.weather_nobody))
                for (city in results.orEmpty()) {
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable {
                                almanac.add(city)
                                words = ""
                                focus.clearFocus()
                                onOpen(almanac.cities.indexOfFirst { it.key == city.key })
                            }
                            .padding(vertical = 11.dp)
                    ) {
                        AngelText(city.name, color = Color.White, size = 17.sp, maxLines = 1)
                        if (city.region.isNotEmpty()) AngelText(city.region, color = Soft, size = 14.sp, maxLines = 1)
                    }
                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.18f)))
                }
            } else {
                if (almanac.cities.isEmpty()) Word(stringResource(R.string.weather_none))
                almanac.cities.forEachIndexed { i, city ->
                    Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (edits) {
                            val name = stringResource(R.string.weather_remove, city.name)
                            Box(
                                Modifier.padding(end = 12.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFF4245))
                                    .semantics { contentDescription = name }
                                    .clickable(role = Role.Button) { almanac.remove(city) },
                                Alignment.Center,
                            ) {
                                Box(Modifier.size(12.dp, 2.dp).background(Color.White))
                            }
                        }
                        CityCard(city, almanac.skies[city.key]) { onOpen(i) }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().nightGlass().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PageMark(PageSign.SEARCH, Soft)
            Box(Modifier.weight(1f).padding(horizontal = 10.dp), Alignment.CenterStart) {
                if (words.isEmpty()) AngelText(stringResource(R.string.weather_search), color = Soft, size = 17.sp)
                BasicTextField(
                    words,
                    { words = it },
                    Modifier.fillMaxWidth(),
                    textStyle = TextStyle(Color.White, 17.sp, fontFamily = AngelTheme.type.text),
                    singleLine = true,
                    cursorBrush = SolidColor(Color(0xFF0A84FF)),
                    keyboardOptions =
                        KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Search),
                )
            }
            if (words.isNotEmpty()) {
                val cancel = stringResource(R.string.weather_cancel)
                Box(
                    Modifier.semantics { contentDescription = cancel }.clickable(role = Role.Button) {
                        words = ""
                        focus.clearFocus()
                    }
                ) {
                    PageMark(PageSign.CROSS, Soft)
                }
            }
        }
    }
}

@Composable
private fun Word(text: String) {
    AngelText(text, Modifier.fillMaxWidth().padding(vertical = 60.dp), Soft, 17.sp, align = TextAlign.Center)
}

@Composable
private fun RowScope.CityCard(city: City, sky: Sky?, onClick: () -> Unit) {
    Row(
        Modifier.weight(1f)
            .height(114.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(skyColors(sky)))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            AngelText(city.name, color = Color.White, size = 24.sp, weight = FontWeight.Bold, maxLines = 1)
            AngelText(
                if (sky == null) city.region else clock(sky.zone).format(Date()),
                color = Color.White,
                size = 15.sp,
                weight = FontWeight.Medium,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            if (sky != null) {
                AngelText(stringResource(skyName(sky.code, sky.day)), color = Color.White, size = 15.sp, maxLines = 1)
            }
        }
        if (sky != null) {
            Column(horizontalAlignment = Alignment.End) {
                AngelText(skyDegrees(sky.degrees), color = Color.White, size = 50.sp, weight = FontWeight.Light)
                Spacer(Modifier.weight(1f))
                AngelText(range(sky), color = Color.White, size = 15.sp, weight = FontWeight.Medium)
            }
        }
    }
}

// The sky of one

@Composable
private fun Pages(almanac: Almanac, first: Int, onPage: (Int) -> Unit, onList: () -> Unit) {
    val cities = almanac.cities
    val pages = rememberPagerState(first.coerceIn(0, cities.size - 1)) { cities.size }
    LaunchedEffect(pages.currentPage) { onPage(pages.currentPage) }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pages, Modifier.fillMaxSize(), key = { cities.getOrNull(it)?.key ?: it }) { i ->
            val city = cities.getOrNull(i) ?: return@HorizontalPager
            var wrong by remember { mutableStateOf(false) }
            LaunchedEffect(city.key) {
                while (true) {
                    wrong = !almanac.look(city)
                    delay(if (wrong) 20_000 else 15 * 60_000L)
                }
            }
            Heaven(city, almanac.skies[city.key], wrong)
        }
        Row(
            Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 2.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(44.dp))
            Box(Modifier.weight(1f), Alignment.Center) {
                if (cities.size > 1) Dots(cities.size, pages.currentPage)
            }
            val name = stringResource(R.string.weather_list)
            Box(
                Modifier.width(44.dp)
                    .nightGlass()
                    .semantics { contentDescription = name }
                    .clickable(role = Role.Button, onClick = onList),
                Alignment.Center,
            ) {
                PageMark(PageSign.LIST, Color.White)
            }
        }
    }
}

/** Seven at the most: the last ones shrink when there are more. */
@Composable
private fun Dots(count: Int, now: Int) {
    val room = minOf(count, 8)
    val first = (now - room / 2).coerceIn(0, count - room)
    Row(
        Modifier.nightGlass().padding(horizontal = 18.dp),
        Arrangement.spacedBy(8.5.dp),
        Alignment.CenterVertically,
    ) {
        for (i in first until first + room) {
            val cut = if (first > 0) i - first else 9
            val end = if (first + room < count) first + room - 1 - i else 9
            val side = when (minOf(cut, end)) { 0 -> 3.dp; 1 -> 5.5.dp; else -> 8.dp }
            Box(Modifier.size(8.dp), Alignment.Center) {
                Box(Modifier.size(side).clip(CircleShape).background(Color.White.copy(alpha = if (i == now) 1f else 0.4f)))
            }
        }
    }
}

/** How far the cards are from the top when nothing was moved, and how near the names let them get. */
private val Rest = 297.dp
private val Near = 86.dp

@Composable
private fun Heaven(city: City, sky: Sky?, wrong: Boolean) {
    val scroll = rememberScrollState()
    var view by rememberSaveable { mutableStateOf(Outlook.CONDITIONS) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(skyColors(sky))).statusBarsPadding()) {
        if (sky != null) {
            Column(
                Modifier.padding(top = Near)
                    .fillMaxSize()
                    .clipToBounds()
                    .verticalScroll(scroll)
                    .padding(horizontal = 19.5.dp),
                Arrangement.spacedBy(10.dp),
                Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(Rest - Near - 10.dp))
                Highlights(sky)
                Hourly(sky, view) { view = it }
                Daily(sky, view)
                Column { Tiles(sky) }
                AngelText(
                    stringResource(R.string.weather_source),
                    Modifier.padding(top = 12.dp, bottom = 100.dp),
                    Soft,
                    13.sp,
                )
            }
        }
        // The names go up with the cards until they are at the top, and what the cards reach goes out.
        fun Modifier.over(bottom: Dp) = graphicsLayer {
            translationY = -minOf(scroll.value.toFloat(), 47.dp.toPx())
            alpha = ((Rest.toPx() - scroll.value - bottom.toPx() - translationY) / 30.dp.toPx()).coerceIn(0f, 1f)
        }
        Box(Modifier.fillMaxWidth(), Alignment.TopCenter) {
            AngelText(
                city.name,
                Modifier.padding(horizontal = 20.dp).middle(70.dp).graphicsLayer {
                    translationY = -minOf(scroll.value.toFloat(), 47.dp.toPx())
                },
                Color.White,
                34.sp,
                align = TextAlign.Center,
                maxLines = 1,
            )
            if (sky == null) {
                if (wrong) {
                    AngelText(
                        stringResource(R.string.weather_wrong),
                        Modifier.middle(135.dp).padding(horizontal = 40.dp),
                        Soft,
                        17.sp,
                        align = TextAlign.Center,
                    )
                }
                return@Box
            }
            val name = stringResource(skyName(sky.code, sky.day))
            AngelText(
                skyDegrees(sky.degrees),
                // The sign of the degrees does not count for the middle.
                Modifier.middle(135.dp).padding(start = 32.dp).over(177.dp),
                Color.White,
                101.sp,
                FontWeight.ExtraLight,
                maxLines = 1,
                font = if (AngelTheme.style[AngelOptions.TextFont] == AngelTypeface.INTER) BigFigures else AngelTheme.type.text,
            )
            AngelText(name, Modifier.middle(204.dp).over(212.dp), Color.White, 20.sp, FontWeight.Medium)
            AngelText(range(sky), Modifier.middle(227.dp).over(236.dp), Color.White, 20.sp, FontWeight.Medium)
            AngelText(
                "${skyDegrees(sky.degrees)}  |  $name",
                Modifier.middle(52.dp).graphicsLayer {
                    alpha = ((scroll.value - 150.dp.toPx()) / 40.dp.toPx()).coerceIn(0f, 1f)
                },
                Color.White,
                20.sp,
                FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

/** Puts the middle of it at [y], whatever its height. */
private fun Modifier.middle(y: Dp) =
    layout { measurable, constraints ->
        val what = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        layout(what.width, 0) { what.place(0, y.roundToPx() - what.height / 2) }
    }

@Composable
private fun Card(
    title: String,
    modifier: Modifier = Modifier,
    mark: WeatherMark? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0x33102A50))
            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (mark != null) {
                Canvas(Modifier.padding(end = 5.dp).size(15.dp)) { paintMark(mark, Soft) }
            }
            AngelText(title.uppercase(Locale.getDefault()), color = Soft, size = 13.sp, weight = FontWeight.Medium, maxLines = 1)
        }
        content()
    }
}

@Composable
private fun Tiles(sky: Sky) {
    val today = sky.days.first()
    val clock = clock(sky.zone)
    val rises = System.currentTimeMillis() !in today.sunrise..today.sunset
    sky.air?.let { Air(it.first, it.second) }
    Card(stringResource(R.string.weather_wind), Modifier.padding(top = 10.dp).fillMaxWidth(), WeatherMark.WIND) {
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 16.dp)) {
                Fact(stringResource(R.string.weather_wind), speed(sky.wind))
                Line()
                Fact(stringResource(R.string.weather_gusts), speed(sky.gusts))
                Line()
                Fact(stringResource(R.string.weather_from), "${sky.from}° ${rose(sky.from)}")
            }
            Box(Modifier.size(108.dp), Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) { compass(sky.from) }
                val (number, unit) = speed(sky.wind).split(' ').let { it.first() to it.drop(1).joinToString(" ") }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AngelText(number, color = Color.White, size = 20.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    AngelText(unit, color = Color.White, size = 11.sp, maxLines = 1)
                }
            }
        }
    }
    MoonCard(sky, clock)
    Pair2(
        {
            Tile(
                if (rises) WeatherMark.SUNRISE else WeatherMark.SUNSET,
                stringResource(if (rises) R.string.weather_sunrise else R.string.weather_sunset),
                clock.format(Date(if (rises) nextRise(sky) else today.sunset)),
            ) {
                Canvas(Modifier.weight(1f).fillMaxWidth().padding(vertical = 4.dp)) { arc(today) }
                Foot(
                    stringResource(if (rises) R.string.weather_sunset else R.string.weather_sunrise) +
                        ": " +
                        clock.format(Date(if (rises) today.sunset else nextRise(sky))),
                    low = false,
                )
            }
        },
        {
            Tile(WeatherMark.UV, stringResource(R.string.weather_uv), today.uv.roundToInt().toString()) {
                AngelText(
                    stringResource(
                        when {
                            today.uv < 2.5 -> R.string.weather_uv_low
                            today.uv < 5.5 -> R.string.weather_uv_middle
                            today.uv < 7.5 -> R.string.weather_uv_high
                            today.uv < 10.5 -> R.string.weather_uv_very
                            else -> R.string.weather_uv_most
                        }
                    ),
                    color = Color.White,
                    size = 20.sp,
                    weight = FontWeight.Medium,
                )
                Spacer(Modifier.weight(1f))
                Canvas(Modifier.fillMaxWidth().padding(bottom = 6.dp).height(5.dp)) {
                    drawRoundRect(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF34C759), Color(0xFFFFCC00), Color(0xFFFF8D28), Color(0xFFFF383C), Color(0xFFCB30E0))
                        ),
                        cornerRadius = CornerRadius(size.height / 2),
                    )
                    val at = (today.uv / 11).toFloat().coerceIn(0.02f, 0.98f) * size.width
                    drawCircle(Color(0x66102A50), size.height * 0.95f, Offset(at, size.height / 2))
                    drawCircle(Color.White, size.height * 0.6f, Offset(at, size.height / 2))
                }
            }
        },
    )
    Pair2(
        {
            Tile(WeatherMark.FEELS, stringResource(R.string.weather_feels), skyDegrees(sky.feels)) {
                val more = sky.feels - sky.degrees
                Foot(
                    stringResource(
                        if (more < -1.5) R.string.weather_feels_cold
                        else if (more > 1.5) R.string.weather_feels_warm
                        else R.string.weather_feels_same
                    )
                )
            }
        },
        {
            val usual = sky.usual
            if (usual == null) {
                Tile(WeatherMark.USUAL, stringResource(R.string.weather_usual), "--") {}
            } else {
                val more = ((today.high - usual) * if (isAmerican) 1.8 else 1.0).roundToInt()
                Tile(
                    WeatherMark.USUAL,
                    stringResource(R.string.weather_usual),
                    if (more > 0) "+$more°" else "$more°".replace('-', '−'),
                ) {
                    AngelText(
                        stringResource(R.string.weather_usual_high),
                        color = Color.White,
                        size = 15.sp,
                        weight = FontWeight.Medium,
                        maxLines = 3,
                    )
                    Spacer(Modifier.weight(1f))
                    Usual(stringResource(R.string.weather_today), today.high)
                    Usual(stringResource(R.string.weather_usual_mean), usual)
                }
            }
        },
    )
    Pair2(
        {
            Tile(WeatherMark.RAIN, stringResource(R.string.weather_rain), water(today.water)) {
                AngelText(
                    stringResource(R.string.weather_rain_today),
                    color = Color.White,
                    size = 17.sp,
                    weight = FontWeight.Medium,
                )
                if (today.rain > 0) Foot(percent(today.rain))
            }
        },
        {
            Tile(WeatherMark.SIGHT, stringResource(R.string.weather_sight), sight(sky.sight)) {
                Foot(
                    stringResource(
                        if (sky.sight > 9000) R.string.weather_sight_good else R.string.weather_sight_bad
                    )
                )
            }
        },
    )
    Pair2(
        {
            Tile(WeatherMark.HUMIDITY, stringResource(R.string.weather_humidity), percent(sky.humidity)) {
                Foot(stringResource(R.string.weather_dew, skyDegrees(sky.dew)))
            }
        },
        {
            Card(
                stringResource(R.string.weather_pressure),
                Modifier.fillMaxWidth().height(172.dp),
                WeatherMark.PRESSURE,
            ) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Canvas(Modifier.size(116.dp)) { gauge(sky.pressure) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AngelText(
                            NumberFormat.getIntegerInstance().format(sky.pressure.roundToInt()),
                            color = Color.White,
                            size = 21.sp,
                            weight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        AngelText("hPa", color = Color.White, size = 14.sp, maxLines = 1)
                    }
                    Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp)) {
                        AngelText(stringResource(R.string.weather_pressure_low), Modifier.weight(1f), Color.White, 13.sp)
                        AngelText(stringResource(R.string.weather_pressure_high), color = Color.White, size = 13.sp)
                    }
                }
            }
        },
    )
}

@Composable
private fun Usual(name: String, degrees: Double) {
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        AngelText(name, Modifier.weight(1f), Soft, 15.sp, maxLines = 1)
        AngelText(
            stringResource(R.string.weather_highest, skyDegrees(degrees)),
            color = Color.White,
            size = 15.sp,
            weight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** The air, by the scale that goes to 500. */
@Composable
private fun Air(now: Int, before: Int?) {
    Card(stringResource(R.string.weather_air), Modifier.padding(top = 10.dp).fillMaxWidth(), WeatherMark.AIR) {
        AngelText(now.toString(), Modifier.padding(top = 2.dp), Color.White, 28.sp, maxLines = 1)
        AngelText(
            stringResource(
                when {
                    now <= 50 -> R.string.weather_air_good
                    now <= 100 -> R.string.weather_air_middle
                    now <= 150 -> R.string.weather_air_some
                    now <= 200 -> R.string.weather_air_bad
                    now <= 300 -> R.string.weather_air_very
                    else -> R.string.weather_air_most
                }
            ),
            color = Color.White,
            size = 20.sp,
            weight = FontWeight.Medium,
            maxLines = 1,
        )
        Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(5.dp)) {
            drawRoundRect(
                Brush.horizontalGradient(
                    0f to Color(0xFF34C759),
                    0.18f to Color(0xFFFFCC00),
                    0.30f to Color(0xFFFF8D28),
                    0.42f to Color(0xFFFF383C),
                    0.65f to Color(0xFF9B3BC9),
                    1f to Color(0xFF7A1631),
                ),
                cornerRadius = CornerRadius(size.height / 2),
            )
            val at = (now / 500f).coerceIn(0.01f, 0.99f) * size.width
            drawCircle(Color(0x66102A50), size.height * 0.95f, Offset(at, size.height / 2))
            drawCircle(Color.White, size.height * 0.6f, Offset(at, size.height / 2))
        }
        val text =
            when {
                before == null -> stringResource(R.string.weather_air_only, now)
                now - before > 10 -> stringResource(R.string.weather_air_higher, now)
                before - now > 10 -> stringResource(R.string.weather_air_lower, now)
                else -> stringResource(R.string.weather_air_same, now)
            }
        AngelText(text, Modifier.padding(top = 12.dp), Color.White, 15.sp, maxLines = 3)
    }
}

@Composable
private fun MoonCard(sky: Sky, clock: SimpleDateFormat) {
    val now = System.currentTimeMillis()
    val day = 86_400_000L
    val midnight =
        remember(sky) {
            java.time.LocalDate.now(sky.zone.toZoneId()).atStartOfDay(sky.zone.toZoneId()).toInstant().toEpochMilli()
        }
    val rise =
        remember(sky) {
            (0..2).firstNotNullOfOrNull { Moon.turns(midnight + it * day, sky.latitude, sky.longitude).first?.takeIf { at -> at > now } }
        }
    val full = remember(sky) { (0..30).firstOrNull { Moon.name(midnight + it * day) == R.string.moon_full } ?: 0 }
    Card(stringResource(Moon.name(midnight)), Modifier.padding(top = 10.dp).fillMaxWidth(), WeatherMark.MOON) {
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                Fact(stringResource(R.string.moon_illumination), percent((Moon.phase(now).lit * 100).roundToInt()))
                Line()
                Fact(stringResource(R.string.weather_moon_rise), rise?.let { clock.format(Date(it)) } ?: "--")
                Line()
                Fact(
                    stringResource(R.string.weather_moon_full),
                    if (full == 0) stringResource(R.string.weather_today)
                    else LocalContext.current.resources.getQuantityString(R.plurals.weather_days, full, full),
                )
            }
            Canvas(Modifier.size(104.dp)) {
                Moon.paint(drawContext.canvas.nativeCanvas, now, center.x, center.y, size.width * 0.47f, sky.latitude < 0)
            }
        }
    }
}

@Composable
private fun Pair2(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f)) { first() }
        Box(Modifier.weight(1f)) { second() }
    }
}

@Composable
private fun Tile(mark: WeatherMark, title: String, value: String, content: @Composable ColumnScope.() -> Unit) {
    Card(title, Modifier.fillMaxWidth().height(172.dp), mark) {
        AngelText(value, Modifier.padding(top = 2.dp), Color.White, 32.sp, maxLines = 1)
        content()
    }
}

@Composable
private fun ColumnScope.Foot(text: String, low: Boolean = true) {
    if (low) Spacer(Modifier.weight(1f))
    AngelText(text, Modifier.padding(top = 6.dp), Color.White, 15.sp, maxLines = 4)
}

@Composable
private fun Fact(name: String, value: String) {
    Row(Modifier.height(42.dp), verticalAlignment = Alignment.CenterVertically) {
        // Some languages need more letters for the same.
        val size = if (name.length > 17) 14.sp else if (name.length > 15) 15.sp else 17.sp
        AngelText(name, Modifier.weight(1f), Color.White, size, maxLines = 1)
        AngelText(value, Modifier.padding(start = 6.dp), Soft, if (name.length > 17) 15.sp else 17.sp, maxLines = 1)
    }
}

@Composable
internal fun Line(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(0.5.dp).background(Color.White.copy(alpha = 0.2f)))
}

@Composable
private fun Modifier.nightGlass() =
    height(44.dp)
        .clip(CircleShape)
        .background(Color(0xE62C3448))
        .border(0.7.dp, Color.White.copy(alpha = 0.24f), CircleShape)

// What it says

internal fun isWet(code: Int) = code >= 51

internal fun skyName(code: Int, day: Boolean) =
    when (code) {
        0 -> if (day) R.string.sky_sunny else R.string.sky_clear
        1 -> if (day) R.string.sky_mostly_sunny else R.string.sky_mostly_clear
        2 -> R.string.sky_partly
        3 -> R.string.sky_cloudy
        45, 48 -> R.string.sky_fog
        51, 53, 55 -> R.string.sky_drizzle
        56, 57, 66, 67 -> R.string.sky_sleet
        61, 63 -> R.string.sky_rain
        65 -> R.string.sky_heavy
        71, 73, 75, 77, 85, 86 -> R.string.sky_snow
        80, 81, 82 -> R.string.sky_showers
        else -> R.string.sky_storm
    }

internal fun percent(value: Int): String = NumberFormat.getPercentInstance().format(value / 100.0)

private val isAmerican
    get() = Locale.getDefault().country == "US"

internal fun skyDegrees(celsius: Double): String {
    val shown = (if (isAmerican) celsius * 9 / 5 + 32 else celsius).roundToInt()
    return "$shown°"
}

internal fun speed(kilometres: Double) =
    if (isAmerican) "${(kilometres * 0.6214).roundToInt()} mph" else "${kilometres.roundToInt()} km/h"

private fun sight(metres: Double) =
    if (isAmerican) "${(metres / 1609).roundToInt()} mi" else "${(metres / 1000).roundToInt()} km"

private fun water(millimetres: Double) =
    if (isAmerican) String.format(Locale.getDefault(), "%.1f″", millimetres / 25.4) else "${millimetres.roundToInt()} mm"

private fun rose(degrees: Int): String {
    val west = if (Locale.getDefault().language == "es") "O" else "W"
    val east = "E"
    val names =
        listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
    return names[(degrees / 22.5).roundToInt().mod(16)].replace("W", west).replace("E", east)
}

@Composable
private fun range(sky: Sky): String {
    val today = sky.days.first()
    return stringResource(R.string.weather_range, skyDegrees(today.high), skyDegrees(today.low))
}

@Composable
internal fun clock(zone: TimeZone): SimpleDateFormat {
    val hours = DateFormat.is24HourFormat(LocalContext.current)
    return remember(zone, hours) {
        SimpleDateFormat(if (hours) "HH:mm" else "h:mm a", Locale.getDefault()).apply { timeZone = zone }
    }
}

private fun nextRise(sky: Sky): Long {
    val now = System.currentTimeMillis()
    return sky.days.firstOrNull { it.sunrise > now }?.sunrise ?: sky.days.first().sunrise
}

internal fun warmth(celsius: Double): Color {
    val steps =
        listOf(
            -10.0 to Color(0xFF6E8DFF),
            0.0 to Color(0xFF5AC8FA),
            10.0 to Color(0xFF66D9C4),
            16.0 to Color(0xFFA8DB57),
            22.0 to Color(0xFFFFD52E),
            28.0 to Color(0xFFFF9F2E),
            35.0 to Color(0xFFFF453A),
        )
    if (celsius <= steps.first().first) return steps.first().second
    for (i in 1 until steps.size) {
        val (from, cold) = steps[i - 1]
        val (to, warm) = steps[i]
        if (celsius <= to) {
            return androidx.compose.ui.graphics.lerp(cold, warm, ((celsius - from) / (to - from)).toFloat())
        }
    }
    return steps.last().second
}

internal fun skyColors(sky: Sky?): List<Color> =
    when {
        sky == null -> listOf(Color(0xFF2A3A55), Color(0xFF4A6285))
        sky.code >= 95 -> listOf(Color(0xFF1B2230), Color(0xFF414B5E))
        isWet(sky.code) && !sky.day -> listOf(Color(0xFF0E1522), Color(0xFF2B3850))
        isWet(sky.code) -> listOf(Color(0xFF45566E), Color(0xFF7B8CA3))
        sky.code >= 3 && !sky.day -> listOf(Color(0xFF131B2C), Color(0xFF33425C))
        sky.code >= 3 -> listOf(Color(0xFF52708F), Color(0xFF8CA5BC))
        !sky.day -> listOf(Color(0xFF070B1E), Color(0xFF28345F))
        else -> listOf(Color(0xFF2470C4), Color(0xFF6DB3E8))
    }

// The pictures

internal fun DrawScope.paintSky(code: Int, day: Boolean) {
    val u = size.width / 28
    when (code) {
        0 -> if (day) sun(14 * u, 14 * u, 1f) else moon(14 * u, 14 * u, 1f)
        1, 2 -> {
            if (day) sun(19 * u, 9.5f * u, 0.68f) else moon(19 * u, 9 * u, 0.62f)
            cloud(-1 * u, 3 * u, 0.88f)
        }
        3 -> cloud(0f, 0f, 1f)
        45, 48 -> {
            cloud(0f, -4 * u, 0.98f)
            for (i in 0..1) {
                val y = (21.5f + 3.6f * i) * u
                drawLine(Color.White.copy(alpha = 0.75f), Offset((6 + 2 * i) * u, y), Offset((22 - 2 * i) * u, y), 1.7f * u, StrokeCap.Round)
            }
        }
        71, 73, 75, 77, 85, 86 -> {
            cloud(0f, -4 * u, 0.98f)
            for (i in 0..2) drawCircle(Color.White, 1.35f * u, Offset((8.5f + 5.5f * i) * u, (if (i == 1) 25 else 22) * u))
        }
        95, 96, 99 -> {
            cloud(0f, -4 * u, 0.98f)
            val bolt =
                Path().apply {
                    moveTo(15.4f * u, 16 * u)
                    lineTo(10.6f * u, 22.4f * u)
                    lineTo(13.8f * u, 22.4f * u)
                    lineTo(12.4f * u, 27.4f * u)
                    lineTo(17.6f * u, 20.6f * u)
                    lineTo(14.4f * u, 20.6f * u)
                    close()
                }
            drawPath(bolt, Sun)
        }
        else -> {
            cloud(0f, -4 * u, 0.98f)
            for (i in 0..2) {
                val x = (9.6f + 5.4f * i) * u
                drawLine(Rain, Offset(x, 21 * u), Offset(x - 2 * u, 25.6f * u), 1.8f * u, StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.sun(x: Float, y: Float, scale: Float) {
    val u = size.width / 28 * scale
    drawCircle(Sun, 5.8f * u, Offset(x, y))
    for (i in 0 until 8) {
        val way = Math.PI * i / 4
        val to = Offset(cos(way).toFloat(), sin(way).toFloat())
        drawLine(Sun, Offset(x, y) + to * (8.8f * u), Offset(x, y) + to * (11.6f * u), 1.9f * u, StrokeCap.Round)
    }
}

private fun DrawScope.moon(x: Float, y: Float, scale: Float) {
    val r = size.width / 28 * 9 * scale
    val whole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(x, y), r)) }
    val bite =
        Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(x + r * 0.55f, y - r * 0.38f), r * 0.86f)) }
    drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, whole, bite), Color.White)
}

private fun DrawScope.cloud(x: Float, y: Float, scale: Float) {
    val u = size.width / 28 * scale
    val shape =
        Path().apply {
            fun ball(cx: Float, cy: Float, r: Float) =
                addOval(androidx.compose.ui.geometry.Rect(Offset(x + cx * u, y + cy * u), r * u))
            ball(8.4f, 17f, 5.2f)
            ball(14f, 12.6f, 6.8f)
            ball(20.6f, 17.4f, 4.8f)
            addRect(androidx.compose.ui.geometry.Rect(x + 8.4f * u, y + 14 * u, x + 20.6f * u, y + 22.2f * u))
        }
    drawPath(shape, Color.White)
}

internal fun DrawScope.horizon(rises: Boolean) {
    val u = size.width / 28
    drawArc(Sun, 180f, 180f, true, Offset(8 * u, 13 * u), Size(12 * u, 12 * u))
    drawLine(Color.White, Offset(3 * u, 21.4f * u), Offset(25 * u, 21.4f * u), 1.8f * u, StrokeCap.Round)
    val tip = if (rises) 3f else 9.5f
    val tail = if (rises) 6.2f else 6.3f
    drawLine(Sun, Offset(14 * u, 3 * u), Offset(14 * u, 9.5f * u), 1.8f * u, StrokeCap.Round)
    for (side in listOf(-3f, 3f)) {
        drawLine(Sun, Offset(14 * u, tip * u), Offset((14 + side) * u, tail * u), 1.8f * u, StrokeCap.Round)
    }
}

/** The way of the sun over the day and where it is. */
private fun DrawScope.arc(day: Day) {
    val line = size.height * 0.62f
    val rise = 0.2f
    fun at(part: Float): Offset {
        // Over the line while it is day, and under it the rest.
        val high = sin(Math.PI * (part - rise) / (1 - 2 * rise)).toFloat()
        return Offset(part * size.width, line - high * line * 0.85f)
    }
    val way =
        Path().apply {
            for (i in 0..48) {
                val point = at(i / 48f)
                if (i == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
        }
    drawPath(way, Color.White.copy(alpha = 0.35f), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    drawLine(Color.White.copy(alpha = 0.6f), Offset(0f, line), Offset(size.width, line), 1.dp.toPx())
    val lit = (day.sunset - day.sunrise).coerceAtLeast(1)
    val part = rise + (1 - 2 * rise) * (System.currentTimeMillis() - day.sunrise).toFloat() / lit
    val place = at(part.coerceIn(0.03f, 0.97f))
    drawCircle(Color.White.copy(alpha = 0.3f), 7.dp.toPx(), place)
    drawCircle(Color.White, 4.dp.toPx(), place)
}

private fun DrawScope.compass(from: Int) {
    val middle = center
    val r = size.width / 2
    for (i in 0 until 72) {
        val way = Math.PI * i / 36
        val to = Offset(sin(way).toFloat(), -cos(way).toFloat())
        val strong = i % 18 == 0
        drawLine(
            Color.White.copy(alpha = if (strong) 0.9f else 0.35f),
            middle + to * (r * 0.86f),
            middle + to * (r * 0.97f),
            1.2.dp.toPx(),
        )
    }
    // It points to where the wind goes.
    val way = Math.toRadians(from + 180.0)
    val to = Offset(sin(way).toFloat(), -cos(way).toFloat())
    val side = Offset(-to.y, to.x)
    val tail = middle - to * (r * 0.78f)
    val tip = middle + to * (r * 0.82f)
    // The number is in the middle.
    drawLine(Color.White, tail, middle - to * (r * 0.46f), 2.5.dp.toPx(), StrokeCap.Round)
    drawLine(Color.White, middle + to * (r * 0.46f), tip - to * (r * 0.14f), 2.5.dp.toPx(), StrokeCap.Round)
    drawCircle(Color.White, r * 0.07f, tail, style = Stroke(2.dp.toPx()))
    val head =
        Path().apply {
            moveTo(tip.x, tip.y)
            val back = tip - to * (r * 0.24f)
            lineTo((back + side * (r * 0.12f)).x, (back + side * (r * 0.12f)).y)
            lineTo((back - side * (r * 0.12f)).x, (back - side * (r * 0.12f)).y)
            close()
        }
    drawPath(head, Color.White)
}
