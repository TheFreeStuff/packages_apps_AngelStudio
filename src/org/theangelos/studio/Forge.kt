/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package org.theangelos.studio

import android.app.ActivityManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.om.FabricatedOverlay
import android.content.om.OverlayIdentifier
import android.content.om.OverlayManager
import android.content.om.OverlayManagerTransaction
import android.content.pm.PackageManager
import android.graphics.Path
import android.graphics.PathIterator
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.widget.TimePicker
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale
import org.json.JSONException
import org.json.JSONObject
import org.theangelos.ui.settings.AngelOption
import org.theangelos.ui.settings.AngelOptions
import org.theangelos.ui.settings.AngelStyle
import org.theangelos.ui.settings.IconMask
import org.theangelos.ui.settings.LockInk
import org.theangelos.ui.settings.Pigment
import org.theangelos.ui.settings.SwitchForm
import org.theangelos.ui.settings.TileShape
import org.theangelos.ui.shape.toShape
import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelSignals
import org.theangelos.ui.theme.accentColor
import org.theangelos.ui.theme.contentColorOn

/**
 * Carries a style to the parts of the system that know nothing about it: resource overlays, the
 * platform's own settings and those of LineageOS. Calls block, so keep them off the main thread.
 */
internal object Forge {
    private const val TAG = "AngelForge"
    private const val ANDROID = "android"
    private const val SYSTEM_UI = "com.android.systemui"
    private const val LAUNCHER = "com.android.launcher3"
    private const val SETTINGS = "com.android.settings"

    /**
     * @param previous the style in place until now. Settings the user can also change elsewhere
     *   are only written when this app changed them, so that it never undoes that.
     */
    @Synchronized
    fun apply(context: Context, style: AngelStyle, previous: AngelStyle? = null) {
        overlay(context, ANDROID, framework(style))
        overlay(context, SYSTEM_UI, systemUi(style))
        overlay(context, LAUNCHER, launcher(style))
        overlay(context, SETTINGS, settings(style))
        palette(context, style, previous)
        platformSettings(context, style, previous)
    }

    // Resources

    private sealed interface Value {
        class Dp(val value: Float) : Value

        class Sp(val value: Float) : Value

        class Argb(val value: Color) : Value

        class Text(val value: String) : Value

        class Number(val value: Int) : Value
    }

    /** Keys are type/name, plus an optional @ and the configuration the value is for. */
    private fun framework(style: AngelStyle): Map<String, Value> = buildMap {
        val corners = style[AngelOptions.DialogCorners].toFloat()
        put("dimen/config_dialogCornerRadius", Value.Dp(corners))
        put("dimen/config_bottomDialogCornerRadius", Value.Dp(corners))

        // What the shade lays over the blurred screen. Without blur the veil does all the work.
        val ground = style[AngelOptions.GroundTone]
        val veil = style[AngelOptions.Veil] / 100f
        for ((night, lightness) in listOf("night" to 0.075f, "notnight" to 0.90f)) {
            val tone = Color.hsl(ground.toneHue, ground.toneSaturation, lightness)
            put("color/shade_panel_bg@$night", Value.Argb(tone.copy(alpha = veil)))
            put("color/shade_panel_fg@$night", Value.Argb(tone.copy(alpha = 0f)))
            put("color/shade_panel_scrim@$night", Value.Argb(tone.copy(alpha = veil * 0.35f)))
        }

        val sheet = style[AngelOptions.NotificationOpacity] / 100f
        for ((mode, lightness) in listOf("night" to 0.20f, "notnight" to 0.985f)) {
            val tone = Color.hsl(ground.toneHue, ground.toneSaturation, lightness)
            put("color/customColorSurfaceEffect1@$mode", Value.Argb(tone.copy(alpha = sheet)))
        }

        val text = 14f * style[AngelOptions.NotificationText] / 100f
        put("dimen/notification_text_size", Value.Sp(text))
        put("dimen/notification_title_text_size", Value.Sp(text))
        val icons = 22f * style[AngelOptions.BarIcons] / 100f
        put("dimen/status_bar_icon_size", Value.Dp(icons))
        put("dimen/status_bar_icon_size_sp", Value.Sp(icons))

        // The hour is chosen with wheels.
        if (UltraTheme.of(style) == UltraTheme.IOS) {
            put("integer/time_picker_mode", Value.Number(TimePicker.MODE_SPINNER))
        }

        val mask = style[AngelOptions.Icons]
        if (mask != IconMask.SYSTEM) {
            put("string/config_icon_mask", Value.Text(iconMask(TileShape.valueOf(mask.name))))
        }
        style[AngelOptions.SystemFont].family?.let { family ->
            for (name in
                listOf(
                    "config_bodyFontFamily",
                    "config_bodyFontFamilyMedium",
                    "config_headlineFontFamily",
                    "config_headlineFontFamilyMedium",
                )) {
                put("string/$name", Value.Text(family))
            }
        }
    }

    private fun systemUi(style: AngelStyle): Map<String, Value> = buildMap {
        fun dp(name: String, value: Number) = put("dimen/$name", Value.Dp(value.toFloat()))
        dp("notification_corner_radius", style[AngelOptions.NotificationCorners])
        dp("notification_corner_radius_small", style[AngelOptions.NotificationCorners] * 0.2f)
        dp("notification_divider_height", style[AngelOptions.NotificationGap])
        dp("notification_shade_content_margin_horizontal", style[AngelOptions.ControlMargin])
        dp("volume_dialog_background_corner_radius", style[AngelOptions.VolumeCorners])
        dp("volume_dialog_slider_width", style[AngelOptions.VolumeWidth])
        dp("volume_dialog_slider_height", style[AngelOptions.VolumeHeight])
        dp("status_bar_padding_start", style[AngelOptions.BarInset])
        dp("status_bar_padding_end", style[AngelOptions.BarInset])
        dp("navigation_home_handle_width", style[AngelOptions.HandleWidth])
        dp("navigation_handle_radius", style[AngelOptions.HandleThickness] / 2f)
        dp("angel_media_corner_radius", style[AngelOptions.MediaCorners])
        dp("global_actions_corner_radius", style[AngelOptions.DialogCorners])
        dp("angel_menu_corner", style[AngelOptions.MenuCorners])
        dp("settingslib_entry_bg_radius", style[AngelOptions.MenuCorners] * 1.4f)
        dp("angel_switch_corner", style[AngelOptions.SwitchCorners])
        dp("angel_switch_thumb_corner", (style[AngelOptions.SwitchCorners] - 5f).coerceAtLeast(0f))
        if (style[AngelOptions.SwitchStyle] == SwitchForm.PILL) {
            dp("angel_switch_corner", 14)
            dp("angel_switch_thumb_corner", 11)
            dp("angel_switch_width", 62)
            dp("angel_switch_thumb_on", 30)
            dp("angel_switch_thumb_off", 30)
            dp("angel_switch_thumb_height", 22)
            dp("angel_switch_side_on", 3)
            dp("angel_switch_side_off", 3)
            dp("angel_switch_top", 3)
            for ((mode, off) in listOf("night" to 0xFF48484E, "notnight" to 0xFFD9D9DE)) {
                put("color/angel_switch_on@$mode", Value.Argb(AngelSignals.Green))
                put("color/angel_switch_off@$mode", Value.Argb(Color(off)))
                put("color/angel_switch_off_rim@$mode", Value.Argb(Color.Transparent))
                put("color/angel_switch_on_thumb@$mode", Value.Argb(Color.White))
                put("color/angel_switch_off_thumb@$mode", Value.Argb(Color.White))
            }
        }
        put(
            "string/angel_menu_font",
            Value.Text(style[AngelOptions.DisplayFont].family ?: "sans-serif"),
        )
        dp("status_bar_icon_drawing_size", 15f * style[AngelOptions.BarIcons] / 100f)

        fun sp(name: String, value: Number) = put("dimen/$name", Value.Sp(value.toFloat()))
        sp("status_bar_clock_size", style[AngelOptions.BarClockSize])

        // The bubble of the back gesture, in each of the states it goes through.
        val bubble = style[AngelOptions.BackSize].toFloat()
        val roundness = style[AngelOptions.BackCorners] / 24f * bubble / 2f
        dp("navigation_edge_arrow_thickness", style[AngelOptions.BackArrow])
        dp("navigation_edge_entry_background_height", bubble)
        dp("navigation_edge_pre_threshold_background_width", bubble * 1.06f)
        dp("navigation_edge_pre_threshold_background_height", bubble * 0.96f)
        dp("navigation_edge_pre_threshold_edge_corners", roundness * 0.7f)
        dp("navigation_edge_pre_threshold_far_corners", roundness * 0.85f)
        dp("navigation_edge_active_background_width", bubble)
        dp("navigation_edge_active_background_height", bubble)
        dp("navigation_edge_stretch_background_width", bubble * 1.25f)
        dp("navigation_edge_stretch_background_height", bubble)
        for (state in listOf("active", "stretch")) {
            dp("navigation_edge_${state}_edge_corners", roundness)
            dp("navigation_edge_${state}_far_corners", roundness)
        }

        // The sheet behind the notifications, and what replaces the blur when it is off.
        val ground = style[AngelOptions.GroundTone]
        for ((mode, sheet, solid) in
            listOf(Triple("night", 0.12f, 0.10f), Triple("notnight", 0.80f, 0.88f))) {
            fun tone(lightness: Float) =
                Value.Argb(Color.hsl(ground.toneHue, ground.toneSaturation, lightness))
            put("color/notification_scrim_base@$mode", tone(sheet))
            put("color/notification_scrim_fallback@$mode", tone(solid))
            put("color/shade_panel_fallback@$mode", tone(solid))
        }

        // The emergency button stays red, but a red that came out of a jar.
        for (mode in listOf("night", "notnight")) {
            put(
                "color/global_actions_lite_emergency_background@$mode",
                Value.Argb(AngelPigments.Sanguine),
            )
            put("color/global_actions_lite_emergency_icon@$mode", Value.Argb(AngelPigments.Chalk))
        }
    }

    private fun launcher(style: AngelStyle): Map<String, Value> = buildMap {
        fun dp(name: String, value: Number) = put("dimen/$name", Value.Dp(value.toFloat()))
        dp("max_depth_blur_radius_enhanced", 30f * style[AngelOptions.HomeBlur] / 100f)
        dp("folder_blur_radius", 20f * style[AngelOptions.HomeMenuBlur] / 100f)
        dp("all_apps_recycler_view_decorator_group_radius", style[AngelOptions.HomeMenuCorners])
        dp("default_dialog_corner_radius", style[AngelOptions.HomeMenuCorners])
        dp("page_indicator_dot_size", style[AngelOptions.HomeDots])
    }

    /** The first page of Settings as iOS has it: plain ground, grouped cards and one color each. */
    private fun iosSettings(): Map<String, Value> = buildMap {
        val colors =
            mapOf(
                "network" to 0xFF0088FF,
                "connected_device" to 0xFF0088FF,
                "device" to 0xFF0088FF,
                "apps" to 0xFF6155F5,
                "notification" to 0xFFFF383C,
                "sound" to 0xFFFF2D55,
                "modes" to 0xFF6155F5,
                "display" to 0xFF0088FF,
                "wallpaper" to 0xFF00C0E8,
                "storage" to 0xFF8E8E93,
                "battery" to 0xFF34C759,
                "system" to 0xFF8E8E93,
                "about" to 0xFF8E8E93,
                "security" to 0xFF34C759,
                "location" to 0xFF0088FF,
                "accounts" to 0xFF8E8E93,
                "supervision" to 0xFF6155F5,
                "safety" to 0xFFFF383C,
                "accessibility" to 0xFF0088FF,
                "support" to 0xFFFF8D28,
            )
        for ((name, color) in colors) {
            put("color/homepage_${name}_background", Value.Argb(Color(color)))
            put("color/homepage_${name}_foreground", Value.Argb(Color.White))
        }
        for ((mode, ground, card) in
            listOf(
                Triple("night", 0xFF000000, 0xFF1C1C1E),
                Triple("notnight", 0xFFF2F2F7, 0xFFFFFFFF),
            )) {
            for (name in listOf("Surface", "SurfaceContainer")) {
                put("color/settingslib_materialColor$name@$mode", Value.Argb(Color(ground)))
            }
            put("color/settingslib_materialColorSurfaceBright@$mode", Value.Argb(Color(card)))
        }
        put("dimen/settingslib_preference_corner_radius", Value.Dp(26f))
    }

    /** Dips the icons of the first page of Settings in the workshop's pigments. */
    private fun settings(style: AngelStyle): Map<String, Value> = buildMap {
        if (UltraTheme.of(style) == UltraTheme.IOS) {
            putAll(iosSettings())
            return@buildMap
        }
        if (!style[AngelOptions.SystemTint]) return@buildMap
        val pots =
            mapOf(
                "blue_variant" to AngelPigments.Lapis,
                "blue" to AngelPigments.Verdigris,
                "pink" to AngelPigments.Madder,
                "orange" to AngelPigments.Ochre,
                "yellow" to AngelPigments.Naples,
                "green" to AngelPigments.Malachite,
                "grey" to AngelPigments.Umber,
                "cyan" to AngelPigments.Verdigris,
                "red" to AngelPigments.Sanguine,
                "purple" to AngelPigments.Madder,
            )
        for ((name, pigment) in pots) {
            for (mode in listOf("night", "notnight")) {
                put("color/homepage_${name}_bg@$mode", Value.Argb(pigment))
                put("color/homepage_${name}_fg@$mode", Value.Argb(contentColorOn(pigment)))
            }
        }
    }

    private fun overlay(context: Context, target: String, values: Map<String, Value>) {
        val manager = context.getSystemService(OverlayManager::class.java) ?: return
        val name = "angel_$target".replace('.', '_')
        val resources =
            try {
                if (target == ANDROID) context.resources
                else context.packageManager.getResourcesForApplication(target)
            } catch (e: PackageManager.NameNotFoundException) {
                Log.w(TAG, "$target is not installed")
                return
            }
        val overlay = FabricatedOverlay(name, target)
        overlay.setOwningPackage(context.packageName)
        var count = 0
        for ((key, value) in values) {
            val path = key.substringBefore('@')
            val configuration = key.substringAfter('@', "").ifEmpty { null }
            // One unknown name makes the system reject the whole overlay.
            val type = path.substringBefore('/')
            if (resources.getIdentifier(path.substringAfter('/'), type, target) == 0) {
                Log.w(TAG, "$target has no $path")
                continue
            }
            val resource = "$target:$path"
            when (value) {
                is Value.Dp ->
                    overlay.setResourceValue(
                        resource,
                        value.value,
                        TypedValue.COMPLEX_UNIT_DIP,
                        configuration,
                    )
                is Value.Sp ->
                    overlay.setResourceValue(
                        resource,
                        value.value,
                        TypedValue.COMPLEX_UNIT_SP,
                        configuration,
                    )
                is Value.Argb ->
                    overlay.setResourceValue(
                        resource,
                        TypedValue.TYPE_INT_COLOR_ARGB8,
                        value.value.toArgb(),
                        configuration,
                    )
                is Value.Number ->
                    overlay.setResourceValue(
                        resource,
                        TypedValue.TYPE_INT_DEC,
                        value.value,
                        configuration,
                    )
                is Value.Text ->
                    overlay.setResourceValue(
                        resource,
                        TypedValue.TYPE_STRING,
                        value.value,
                        configuration,
                    )
            }
            count++
        }
        val transaction = OverlayManagerTransaction.Builder()
        val id = OverlayIdentifier(context.packageName, name)
        if (count == 0) {
            if (manager.getOverlayInfo(id, context.user) == null) return
            transaction.unregisterFabricatedOverlay(id)
        } else {
            transaction.registerFabricatedOverlay(overlay)
            transaction.setEnabled(id, true, context.userId)
        }
        try {
            manager.commit(transaction.build())
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not dress $target", e)
        }
    }

    /** An icon mask in the 100 by 100 space the platform expects. */
    private fun iconMask(form: TileShape): String {
        val outline =
            form.toShape(100).createOutline(Size(100f, 100f), LayoutDirection.Ltr, Density(1f))
        val path =
            when (outline) {
                is Outline.Generic -> outline.path.asAndroidPath()
                is Outline.Rounded ->
                    Path().apply {
                        val r = outline.roundRect
                        val radii =
                            listOf(
                                    r.topLeftCornerRadius,
                                    r.topRightCornerRadius,
                                    r.bottomRightCornerRadius,
                                    r.bottomLeftCornerRadius,
                                )
                                .flatMap { listOf(it.x, it.y) }
                        addRoundRect(
                            r.left,
                            r.top,
                            r.right,
                            r.bottom,
                            radii.toFloatArray(),
                            Path.Direction.CW,
                        )
                    }
                is Outline.Rectangle ->
                    Path().apply { addRect(0f, 0f, 100f, 100f, Path.Direction.CW) }
            }
        return buildString {
            val points = FloatArray(8)
            val segments = path.pathIterator
            fun put(command: String, from: Int, to: Int) {
                append(command)
                for (i in from until to) append(String.format(Locale.ROOT, " %.2f", points[i]))
                append(' ')
            }
            while (segments.hasNext()) {
                when (segments.next(points, 0)) {
                    PathIterator.VERB_MOVE -> put("M", 0, 2)
                    PathIterator.VERB_LINE -> put("L", 2, 4)
                    PathIterator.VERB_QUAD -> put("Q", 2, 6)
                    // Conics only come from round corners, which the quads below follow closely.
                    PathIterator.VERB_CONIC -> put("Q", 2, 6)
                    PathIterator.VERB_CUBIC -> put("C", 2, 8)
                    PathIterator.VERB_CLOSE -> append("Z ")
                }
            }
        }
    }

    // Settings

    /** Dyes Material You with the user's pigment, so that every app follows. */
    private fun palette(context: Context, style: AngelStyle, previous: AngelStyle?) {
        val relevant =
            listOf(
                AngelOptions.Accent,
                AngelOptions.Hue,
                AngelOptions.Saturation,
                AngelOptions.SystemTint,
                AngelOptions.Palette,
            )
        if (previous != null && relevant.all { previous[it] == style[it] }) return
        val key = Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES
        val resolver = context.contentResolver
        val json =
            try {
                JSONObject(Settings.Secure.getString(resolver, key) ?: "{}")
            } catch (e: JSONException) {
                JSONObject()
            }
        val ours = style[AngelOptions.SystemTint] && style[AngelOptions.Accent] != Pigment.WALLPAPER
        if (ours) {
            val rgb = style.accentColor(context, dark = true).toArgb() and 0xFFFFFF
            val seed = String.format(Locale.ROOT, "%06X", rgb)
            json.put("android.theme.customization.system_palette", seed)
            json.put("android.theme.customization.accent_color", seed)
            json.put("android.theme.customization.color_source", "preset")
        } else {
            json.remove("android.theme.customization.system_palette")
            json.remove("android.theme.customization.accent_color")
            json.put("android.theme.customization.color_source", "home_wallpaper")
        }
        json.put("android.theme.customization.theme_style", style[AngelOptions.Palette].name)
        json.put("_applied_timestamp", System.currentTimeMillis())
        Settings.Secure.putString(resolver, key, json.toString())
    }

    private fun lockInk(context: Context, style: AngelStyle): Int? =
        when (style[AngelOptions.LockColor]) {
            LockInk.WALLPAPER -> null
            LockInk.ACCENT -> style.accentColor(context, dark = true)
            LockInk.CHALK -> AngelPigments.Chalk
            LockInk.NAPLES -> AngelPigments.Naples
            LockInk.LISA -> AngelPigments.Lisa
            LockInk.SANGUINE -> AngelPigments.Sanguine
            LockInk.WHITE -> Color.White
        }?.toArgb()

    /** Android takes a while to write down which apps are on, and a sudden restart forgets it. */
    fun bringAgain(context: Context, style: AngelStyle) {
        val ios = UltraTheme.of(style) == UltraTheme.IOS
        icons(context, ios)
        bring(context, ios)
    }

    /** The icons of the iOS UltraTheme, one overlay for each app that comes with the system. */
    private fun icons(context: Context, here: Boolean) {
        val manager = context.getSystemService(OverlayManager::class.java) ?: return
        val packages =
            context.packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        val transaction = OverlayManagerTransaction.Builder()
        var count = 0
        for (one in packages) {
            if (!one.packageName.startsWith(ICONS)) continue
            val id = OverlayIdentifier(one.packageName)
            val info = manager.getOverlayInfo(id, context.user) ?: continue
            if (info.isEnabled == here) continue
            transaction.setEnabled(id, here, context.userId)
            count++
        }
        if (count == 0) return
        try {
            manager.commit(transaction.build())
        } catch (e: RuntimeException) {
            Log.e(TAG, "Could not change the icons", e)
        }
    }

    /** The apps that only the iOS UltraTheme brings. */
    private fun bring(context: Context, here: Boolean) {
        for (app in
            listOf(
                NotesActivity::class.java,
                RemindersActivity::class.java,
                WeatherActivity::class.java,
            )) {
            val name = ComponentName(context, app)
            val state =
                if (here) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val packages = context.packageManager
            if (packages.getComponentEnabledSetting(name) == state) continue
            packages.setComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP)
        }
        if (here) showSamples(context)
    }

    /** What the gallery of the home screen shows of the widgets that need something to tell. */
    private fun showSamples(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val samples =
            listOf(
                MonthWidget::class.java to { MonthWidget().views(context) },
                WeatherWidget::class.java to { WeatherWidget.sample(context) },
                SunWidget::class.java to { SunWidget().views(context) },
                MoonWidget::class.java to { MoonWidget().views(context) },
                NextWidget::class.java to { NextWidget().views(context) },
                TodoWidget::class.java to { TodoWidget.views(context) },
            )
        for ((widget, views) in samples) {
            try {
                manager.setWidgetPreview(
                    ComponentName(context, widget),
                    AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN,
                    views(),
                )
            } catch (e: Exception) {
                Log.w(TAG, "No sample of ${widget.simpleName}", e)
            }
        }
    }

    private fun platformSettings(context: Context, style: AngelStyle, previous: AngelStyle?) {
        val resolver = context.contentResolver
        fun changed(option: AngelOption<*>) =
            if (previous == null) style.isSet(option) else previous[option] != style[option]

        if (changed(AngelOptions.SystemPace)) {
            val scale = 100f / style[AngelOptions.SystemPace]
            for (name in
                listOf(
                    Settings.Global.WINDOW_ANIMATION_SCALE,
                    Settings.Global.TRANSITION_ANIMATION_SCALE,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                )) {
                Settings.Global.putFloat(resolver, name, scale)
            }
        }
        if (changed(AngelOptions.BarSeconds)) {
            Settings.Secure.putInt(
                resolver,
                "clock_seconds",
                if (style[AngelOptions.BarSeconds]) 1 else 0,
            )
        }
        val oil = style[AngelOptions.IconOil]
        val repaint = Settings.Secure.getInt(resolver, KEY_ICON_OIL, 0) != oil
        if (repaint) Settings.Secure.putInt(resolver, KEY_ICON_OIL, oil)
        if (repaint || previous != null && changed(AngelOptions.Icons)) {
            // The launcher checks its icons against these settings when it starts.
            context.getSystemService(ActivityManager::class.java)?.forceStopPackage(LAUNCHER)
        }

        // Another home screen altogether: dock, library, folders, switcher and movements.
        val ios = if (UltraTheme.of(style) == UltraTheme.IOS) 1 else 0
        // They have to be there before its home screen looks for them, and until it is gone.
        if (ios == 1) bring(context, true)
        icons(context, ios == 1)
        if (Settings.Secure.getInt(resolver, KEY_HOME_IOS, 0) != ios) {
            Settings.Secure.putInt(resolver, KEY_HOME_IOS, ios)
            // It is on from the first day there, and nobody else has it.
            if (ios == 1 || StandBy.isOn(context)) StandBy.turn(context, ios == 1)
            // It would keep the letters of the other theme for as long as it lives.
            context.getSystemService(ActivityManager::class.java)?.forceStopPackage(SETTINGS)
        }

        // Those who wore it before there was one. Turning it off keeps it as the chosen one.
        if (ios == 1 && !StandBy.isChosen(context)) StandBy.turn(context, true)

        if (ios != 1) bring(context, false)

        // The glass of the launcher.
        if (Settings.Secure.getInt(resolver, KEY_HOME_GLASS, 0) != style[AngelOptions.GlassTint]) {
            Settings.Secure.putInt(resolver, KEY_HOME_GLASS, style[AngelOptions.GlassTint])
        }

        // The launcher watches these two and lays itself out again.
        for ((key, option) in
            listOf(KEY_HOME_ICONS to AngelOptions.HomeIcons, KEY_HOME_NAMES to AngelOptions.HomeNames)) {
            if (Settings.Secure.getInt(resolver, key, 100) != style[option]) {
                Settings.Secure.putInt(resolver, key, style[option])
            }
        }

        // system_server hands this one to every app as it starts.
        val systemFont = style[AngelOptions.SystemFont].family.orEmpty()
        if (Settings.Secure.getString(resolver, KEY_SYSTEM_FONT).orEmpty() != systemFont) {
            Settings.Secure.putString(resolver, KEY_SYSTEM_FONT, systemFont)
        }

        val lockFont = style[AngelOptions.LockFont].family
        val ink = lockInk(context, style)
        val inkName = ink?.toString().orEmpty()
        if (
            Settings.Secure.getString(resolver, KEY_LOCK_FONT) != lockFont ||
                Settings.Secure.getString(resolver, KEY_LOCK_INK).orEmpty() != inkName
        ) {
            Settings.Secure.putString(resolver, KEY_LOCK_FONT, lockFont)
            Settings.Secure.putString(resolver, KEY_LOCK_INK, inkName)
            // The lock screen only rebuilds its clock when the clock setting itself changes.
            Settings.Secure.putString(
                resolver,
                "lock_screen_custom_clock_face",
                JSONObject()
                    .put("clockId", "DEFAULT")
                    // Nothing is written for null, which leaves the color to the wallpaper.
                    .putOpt("seedColor", ink)
                    .put(
                        "metadata",
                        JSONObject().put("appliedTimestamp", System.currentTimeMillis()),
                    )
                    .toString(),
            )
        }

        if (changed(AngelOptions.LockBig)) {
            Settings.Secure.putInt(
                resolver,
                "lockscreen_use_double_line_clock",
                if (style[AngelOptions.LockBig]) 1 else 0,
            )
        }
        if (changed(AngelOptions.LockMedia)) {
            Settings.Secure.putInt(
                resolver,
                "media_controls_lock_screen",
                if (style[AngelOptions.LockMedia]) 1 else 0,
            )
        }

        fun lineage(option: AngelOption<*>, table: String, name: String, value: Int) {
            if (!changed(option)) return
            val row = ContentValues()
            row.put("name", name)
            row.put("value", value.toString())
            try {
                resolver.insert(Uri.parse("content://lineagesettings/$table"), row)
            } catch (e: RuntimeException) {
                Log.e(TAG, "LineageOS did not accept $name", e)
            }
        }
        fun flag(option: AngelOption<Boolean>) = if (style[option]) 1 else 0
        lineage(
            AngelOptions.BarClock,
            "system",
            "status_bar_clock",
            style[AngelOptions.BarClock].ordinal,
        )
        lineage(
            AngelOptions.BarBattery,
            "system",
            "status_bar_battery_style",
            style[AngelOptions.BarBattery].ordinal,
        )
        lineage(
            AngelOptions.BarPercent,
            "system",
            "status_bar_show_battery_percent",
            style[AngelOptions.BarPercent].ordinal,
        )
        lineage(
            AngelOptions.BarPulldown,
            "system",
            "qs_quick_pulldown",
            style[AngelOptions.BarPulldown].ordinal,
        )
        lineage(AngelOptions.BarSleep, "system", "double_tap_sleep_gesture", flag(AngelOptions.BarSleep))
        lineage(
            AngelOptions.HandleVisible,
            "system",
            "navigation_bar_hint",
            flag(AngelOptions.HandleVisible),
        )
    }

    private const val ICONS = "org.theangelos.icons."
    private const val KEY_ICON_OIL = "angel_icon_oil"
    private const val KEY_HOME_IOS = "angel_home_ios"
    private const val KEY_HOME_GLASS = "angel_home_glass"
    private const val KEY_HOME_ICONS = "angel_home_icons"
    private const val KEY_HOME_NAMES = "angel_home_names"
    private const val KEY_LOCK_FONT = "angel_lock_font"
    private const val KEY_LOCK_INK = "angel_lock_ink"
    private const val KEY_SYSTEM_FONT = "angel_system_font"
}
