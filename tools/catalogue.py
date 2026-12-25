#!/usr/bin/env python3
# Copyright (C) 2026 The Angel OS Project
# SPDX-License-Identifier: Apache-2.0
"""Writes StudioCatalogue.kt and the strings from one table, so that no option lacks a name."""

import pathlib
import re

ROOT = pathlib.Path(__file__).parent.parent

# Room: pigment, preview, name, summary, then its options as name, note.
ROOMS = [
    ("COLOR", "Ochre", True, ("Pigments", "Pigmentos"), ("Accent, ground and system palette", "Acento, fondo y paleta del sistema"), [
        ("Accent", ("Accent pigment", "Pigmento de acento"), None),
        ("Hue", ("Hue", "Tono"), None),
        ("Saturation", ("Saturation", "Saturación"), None),
        ("GroundTone", ("Ground", "Imprimación"), ("The base every neutral color is mixed with.", "La base con la que se mezclan todos los colores neutros.")),
        ("TileColors", ("Colors in the panel", "Colores en el panel"), None),
        ("SystemTint", ("Dye the whole system", "Teñir todo el sistema"), ("Apps that follow the system palette take your pigment instead of the wallpaper.", "Las apps que siguen la paleta del sistema usan tu pigmento en vez del fondo de pantalla.")),
        ("Palette", ("Palette recipe", "Receta de la paleta"), None),
    ]),
    ("MATERIAL", "Verdigris", True, ("Material", "Materia"), ("Oil, glass, blur and veil", "Óleo, cristal, desenfoque y velo"), [
        ("TileStyle", ("Paint", "Pintura"), None),
        ("Grain", ("Brush strokes", "Pincelada"), ("Only seen with oil.", "Solo se ve con óleo.")),
        ("Blur", ("Blur behind the panel", "Desenfoque tras el panel"), ("This is the real blur of Android. At 0 it is off, which also saves battery.", "Es el desenfoque real de Android. A 0 se apaga y además ahorra batería.")),
        ("Veil", ("Veil", "Velo"), ("How much the panel darkens or lightens what is behind.", "Cuánto oscurece o aclara el panel lo que hay detrás.")),
        ("Opacity", ("Opacity of what is off", "Opacidad de lo apagado"), None),
        ("StrokeSize", ("Size of the brush", "Tamaño del pincel"), None),
        ("StrokeAngle", ("Direction of the strokes", "Dirección de la pincelada"), None),
        ("Rim", ("Light on the edges", "Luz en los bordes"), None),
        ("Tier", ("Glass inside apps", "Cristal dentro de las apps"), ("Liquid bends what is behind and uses the most graphics power.", "Líquido deforma lo que tiene detrás y es el que más gráficos consume.")),
    ]),
    ("PANEL", "Lapis", True, ("Control centre", "Centro de control"), ("Layout, plaques, sliders and margins", "Disposición, placas, barras y márgenes"), [
        ("ControlEnabled", ("Angel Studio control centre", "Centro de control Angel Studio"), ("Turn it off to use the original Android panel.", "Desactívalo para usar el panel original de Android.")),
        ("Connections", ("Connections", "Conexiones"), None),
        ("PlaqueTouch", ("Touching a plaque", "Al tocar una placa"), ("With the list, the icon is still the switch.", "Si abre la lista, el icono sigue siendo el interruptor.")),
        ("ControlHeight", ("Height of plaques and sliders", "Altura de placas y barras"), None),
        ("ControlSliders", ("Direction of the sliders", "Dirección de las barras"), None),
        ("SliderForm", ("Shape of the sliders", "Forma de las barras"), None),
        ("InkBrightness", ("Paint of the brightness", "Pintura del brillo"), None),
        ("InkVolume", ("Paint of the volume", "Pintura del volumen"), None),
        ("SliderPercent", ("Show the value", "Mostrar el valor"), None),
        ("ControlVolume", ("Volume slider", "Barra de volumen"), None),
        ("ControlMirrored", ("Sliders on the other side", "Barras al otro lado"), None),
        ("ControlOrder", ("Order of the blocks", "Orden de los bloques"), None),
        ("ControlGap", ("Spacing", "Separación"), None),
        ("ControlMargin", ("Side margin", "Margen lateral"), ("Shared with the notifications.", "Compartido con las notificaciones.")),
        ("ControlMascot", ("Calamardo Lisa in the panel", "Calamardo Lisa en el panel"), None),
        ("ControlRemarks", ("What the critic thinks", "Lo que opina el crítico"), ("Next to the portrait, according to the moment.", "Junto a su retrato, según el momento.")),
    ]),
    ("TILES", "Sanguine", True, ("Tiles", "Botones"), ("Shape, size, columns and names", "Forma, tamaño, columnas y nombres"), [
        ("TileForm", ("Shape", "Forma"), None),
        ("TileOff", ("When off", "Cuando están apagados"), None),
        ("TileTouches", ("One by one", "Uno a uno"), ("Choose a tile, then its paint and its shape.", "Elige un botón y luego su pintura y su forma.")),
        ("TileLine", ("Thickness of lines and rings", "Grosor de líneas y anillos"), None),
        ("TileTilt", ("Badly hung", "Mal colgados"), ("Each tile leans a little, like a painting nobody straightens.", "Cada botón se tuerce un poco, como un cuadro que nadie endereza.")),
        ("TileColumns", ("Columns", "Columnas"), None),
        ("TileRowsCompact", ("Rows above notifications", "Filas sobre las notificaciones"), None),
        ("TileSize", ("Size", "Tamaño"), None),
        ("TileIcon", ("Icon size", "Tamaño del icono"), None),
        ("TileLabels", ("Show names", "Mostrar nombres"), None),
        ("TileLabelSize", ("Name size", "Tamaño del nombre"), None),
    ]),
    ("TYPE", "Bone", True, ("Lettering", "Letra"), ("Fonts for titles, text and system", "Tipografías de títulos, texto y sistema"), [
        ("DisplayFont", ("Titles and clocks", "Títulos y relojes"), None),
        ("TextFont", ("Text of the panel", "Texto del panel"), None),
        ("SystemFont", ("Whole system", "Todo el sistema"), ("Apps that bring their own font will not change. The others take it when they start, so restart the phone to see it everywhere.", "Las apps con tipografía propia no cambian. Las demás la cogen al arrancar: reinicia el móvil para verla en todas partes.")),
        ("Weight", ("Weight of the names", "Grosor de los nombres"), None),
        ("Capitals", ("Names in capitals", "Nombres en mayúsculas"), None),
    ]),
    ("LOCK", "Lisa", False, ("Lock screen", "Pantalla de bloqueo"), ("Clock, music and charging", "Reloj, música y carga"), [
        ("LockFont", ("Lettering of the clock", "Letra del reloj"), None),
        ("LockColor", ("Paint of the clock", "Pintura del reloj"), None),
        ("LockBig", ("Large clock", "Reloj grande"), ("It still shrinks when there are notifications.", "Se encoge igualmente cuando hay notificaciones.")),
        ("LockDepth", ("Clock behind the figure", "Reloj detrás de la figura"), ("With the paintings of La Lisa.", "Con los cuadros de La Lisa.")),
        ("LockMedia", ("Music player", "Reproductor de música"), None),
        ("ChargeScene", ("Paint the critic when charging", "Pintar al crítico al cargar"), ("His niche fills up to the level of the battery. Off, you get the ripple of Android.", "Su hornacina se llena hasta el nivel de la batería. Desactivado, sale la onda de Android.")),
    ]),
    ("SHAPE", "Madder", True, ("Shape and movement", "Forma y movimiento"), ("Corners, icons, speed and bounce", "Esquinas, iconos, velocidad y rebote"), [
        ("Corners", ("Corner roundness", "Redondez de las esquinas"), None),
        ("DialogCorners", ("Corners of dialogs", "Esquinas de los diálogos"), None),
        ("MenuCorners", ("Buttons and rows in menus", "Botones y filas de los menús"), ("Wi-Fi, Bluetooth, Modes and the rest.", "Wi-Fi, Bluetooth, Modos y los demás.")),
        ("SwitchCorners", ("Corners of switches", "Esquinas de los interruptores"), None),
        ("Icons", ("App icons", "Iconos de las apps"), ("The home screen may take a moment to redraw them.", "La pantalla de inicio puede tardar un momento en redibujarlos.")),
        ("IconOil", ("Icons painted in oil", "Iconos pintados al óleo"), ("Every app icon goes through the brush. 0 leaves them as their authors made them.", "Todos los iconos pasan por el pincel. A 0 se quedan como los hicieron sus autores.")),
        ("MotionSpeed", ("Speed of Angel animations", "Velocidad de las animaciones Angel"), None),
        ("MotionBounce", ("Bounce", "Rebote"), None),
        ("MotionPress", ("How much buttons sink", "Cuánto se hunden los botones"), None),
        ("SystemPace", ("Speed of system animations", "Velocidad de las animaciones del sistema"), None),
        ("Haptics", ("Vibrate when touching tiles", "Vibrar al tocar los botones"), None),
    ]),
    ("NOTICES", "Naples", False, ("Notifications and volume", "Notificaciones y volumen"), ("Corners, spacing and volume bar", "Esquinas, separación y barra de volumen"), [
        ("NotificationCorners", ("Corners of notifications", "Esquinas de las notificaciones"), None),
        ("NotificationGap", ("Space between notifications", "Espacio entre notificaciones"), None),
        ("NotificationOpacity", ("Opacity of notifications", "Opacidad de las notificaciones"), None),
        ("NotificationText", ("Text size of notifications", "Tamaño del texto de las notificaciones"), None),
        ("MediaCorners", ("Corners of the music player", "Esquinas del reproductor"), None),
        ("MediaColors", ("Color of the music player", "Color del reproductor"), ("Changes with the next song.", "Cambia con la siguiente canción.")),
        ("VolumeCorners", ("Corners of the volume bar", "Esquinas de la barra de volumen"), None),
        ("VolumeWidth", ("Width of the volume bar", "Ancho de la barra de volumen"), None),
        ("VolumeHeight", ("Height of the volume bar", "Alto de la barra de volumen"), None),
    ]),
    ("HOME", "Malachite", False, ("Home screen", "Pantalla de inicio"), ("Icons, blur, menus and page dots", "Iconos, desenfoque, menús y puntos de página"), [
        ("HomeIcons", ("Icon size", "Tamaño de los iconos"), None),
        ("HomeNames", ("Size of the names", "Tamaño de los nombres"), None),
        ("HomeBlur", ("Blur behind the app drawer", "Desenfoque tras el cajón de apps"), None),
        ("HomeMenuBlur", ("Blur behind folders", "Desenfoque tras las carpetas"), None),
        ("HomeMenuCorners", ("Corners of app lists and menus", "Esquinas de listas y menús"), None),
        ("HomeDots", ("Size of the page dots", "Tamaño de los puntos de página"), None),
    ]),
    ("BARS", "Umber", False, ("Status and gesture bars", "Barra de estado y de gestos"), ("Clock, battery, margins and gesture handle", "Reloj, batería, márgenes y línea de gestos"), [
        ("BarClock", ("Clock position", "Posición del reloj"), None),
        ("BarClockSize", ("Clock size", "Tamaño del reloj"), None),
        ("BarIcons", ("Icon size", "Tamaño de los iconos"), None),
        ("BarSeconds", ("Show seconds", "Mostrar segundos"), ("Uses a little more battery.", "Gasta un poco más de batería.")),
        ("BarBattery", ("Battery", "Batería"), None),
        ("BarBatterySize", ("Battery size", "Tamaño de la batería"), None),
        ("BarPercent", ("Battery percentage", "Porcentaje de batería"), None),
        ("BarInset", ("Side margin", "Margen lateral"), None),
        ("BarPulldown", ("Open the control centre with one swipe", "Abrir el centro de control de un gesto"), ("Swipe down from that side of the status bar.", "Desliza hacia abajo desde ese lado de la barra de estado.")),
        ("BarSleep", ("Double tap to sleep", "Doble toque para apagar la pantalla"), None),
        ("HandleVisible", ("Show the gesture handle", "Mostrar la línea de gestos"), None),
        ("HandleWidth", ("Width of the handle", "Ancho de la línea"), None),
        ("HandleThickness", ("Thickness of the handle", "Grosor de la línea"), None),
        ("BackSize", ("Size of the back gesture bubble", "Tamaño de la burbuja del gesto atrás"), None),
        ("BackCorners", ("Corners of the back gesture bubble", "Esquinas de la burbuja del gesto atrás"), None),
        ("BackArrow", ("Thickness of the back arrow", "Grosor de la flecha atrás"), None),
    ]),
]

# The same for the iOS UltraTheme: glyph, color, preview, name, summary, options.
IOS_ROOMS = [
    ("GLASS", "glass", "Cyan", True, ("Liquid Glass", "Liquid Glass"), ("From clear to tinted", "De transparente a teñido"), [
        ("GlassTint", ("Liquid Glass", "Liquid Glass"), ("Clear is more transparent and tinted increases opacity, adding contrast to content and controls.", "Transparente deja ver más lo que hay detrás y teñido aumenta la opacidad, con más contraste para el contenido y los controles.")),
    ]),
    ("CONTROL", "control", "Graphite", True, ("Control Center", "Centro de control"), ("Connections, controls and gesture", "Conexiones, controles y gesto"), [
        ("ControlVolume", ("Volume", "Volumen"), None),
        ("ControlGap", ("Space between controls", "Espacio entre controles"), None),
        ("Blur", ("Blur", "Desenfoque"), ("At 0 it is off, which also saves battery.", "A 0 se apaga y además ahorra batería.")),
        ("Veil", ("Darken the background", "Oscurecer el fondo"), None),
        ("Rim", ("Brightness of the edges", "Brillo de los bordes"), None),
        ("BarPulldown", ("Open with one swipe", "Abrir con un gesto"), ("Swipe down from that corner. The other one opens the notifications.", "Desliza hacia abajo desde esa esquina. La otra abre las notificaciones.")),
        ("Haptics", ("Haptics", "Vibración"), None),
    ]),
    ("COLOR", "color", "Blue", True, ("Color", "Color"), ("Accent of the system and the apps", "Acento del sistema y las apps"), [
        ("Hue", ("Accent color", "Color de acento"), None),
        ("Saturation", ("Intensity", "Intensidad"), None),
        ("SystemTint", ("Use it in the apps", "Usarlo en las apps"), ("Apps that follow the system palette take this color.", "Las apps que siguen la paleta del sistema usan este color.")),
        ("MediaColors", ("Color of the player", "Color del reproductor"), None),
    ]),
    ("TEXT", "text", "Blue", True, ("Text", "Texto"), ("Font and weight", "Tipografía y grosor"), [
        ("SystemFont", ("System font", "Tipografía del sistema"), ("Restart the phone to see it in every app.", "Reinicia el teléfono para verla en todas las apps.")),
        ("DisplayFont", ("Titles", "Títulos"), None),
        ("TextFont", ("Text of Control Center", "Texto del centro de control"), None),
        ("Weight", ("Weight", "Grosor"), None),
    ]),
    ("LOCK", "lock", "Graphite", False, ("Lock Screen", "Pantalla bloqueada"), ("Clock and music", "Reloj y música"), [
        ("LockFont", ("Font of the clock", "Tipografía del reloj"), None),
        ("LockHeight", ("Height of the clock", "Altura del reloj"), ("Hold the lock screen to change everything else.", "Mantén pulsada la pantalla bloqueada para cambiar todo lo demás.")),
        ("LockMedia", ("Music player", "Reproductor de música"), None),
    ]),
    ("STANDBY", "standby", "Graphite", False, ("StandBy", "En reposo"), ("A clock while it charges on its side", "Un reloj mientras carga de lado"), [
    ]),
    ("HOME", "home", "Indigo", False, ("Home Screen", "Pantalla de inicio"), ("Icons, names, App Library and folders", "Iconos, nombres, biblioteca y carpetas"), [
        ("Icons", ("Shape of the icons", "Forma de los iconos"), None),
        ("HomeIcons", ("Size of the icons", "Tamaño de los iconos"), None),
        ("HomeNames", ("Size of the names", "Tamaño de los nombres"), None),
        ("HomeBlur", ("Blur behind the apps", "Desenfoque tras las apps"), None),
        ("HomeMenuBlur", ("Blur behind folders", "Desenfoque tras las carpetas"), None),
        ("HomeMenuCorners", ("Corners of menus", "Esquinas de los menús"), None),
        ("HomeDots", ("Page dots", "Puntos de página"), None),
    ]),
    ("NOTICES", "notices", "Red", False, ("Notifications and volume", "Notificaciones y volumen"), ("Corners, spacing and size", "Esquinas, separación y tamaño"), [
        ("NotificationCorners", ("Corners", "Esquinas"), None),
        ("NotificationGap", ("Spacing", "Separación"), None),
        ("NotificationOpacity", ("Tint of the glass", "Tinte del cristal"), None),
        ("NotificationText", ("Text size", "Tamaño del texto"), None),
        ("MediaCorners", ("Corners of the player", "Esquinas del reproductor"), None),
        ("VolumeWidth", ("Width of the volume bar", "Ancho de la barra de volumen"), None),
        ("VolumeHeight", ("Height of the volume bar", "Alto de la barra de volumen"), None),
        ("VolumeCorners", ("Corners of the volume bar", "Esquinas de la barra de volumen"), None),
    ]),
    ("MOTION", "motion", "Green", False, ("Motion", "Movimiento"), ("Speed and bounce", "Velocidad y rebote"), [
        ("MotionSpeed", ("Speed of Control Center", "Velocidad del centro de control"), None),
        ("MotionBounce", ("Bounce", "Rebote"), None),
        ("MotionPress", ("Response to touch", "Respuesta al toque"), None),
        ("SystemPace", ("Speed of the apps", "Velocidad de las apps"), None),
    ]),
    ("BARS", "bars", "Orange", False, ("Status bar and Home bar", "Barra de estado y de inicio"), ("Clock, battery and gesture bar", "Reloj, batería y barra de gestos"), [
        ("BarClock", ("Position of the clock", "Posición del reloj"), None),
        ("BarClockSize", ("Size of the clock", "Tamaño del reloj"), None),
        ("BarIcons", ("Size of the icons", "Tamaño de los iconos"), None),
        ("BarPercent", ("Battery percentage", "Porcentaje de batería"), None),
        ("BarBatterySize", ("Size of the battery", "Tamaño de la batería"), None),
        ("BarInset", ("Side margin", "Margen lateral"), None),
        ("Island", ("Dynamic Island", "Dynamic Island"), ("Around the camera, it shows calls, timers, music and charging. Touch and hold it to see more.", "Alrededor de la cámara, muestra llamadas, temporizadores, música y carga. Mantenla pulsada para ver más.")),
        ("HandleVisible", ("Home bar", "Barra de inicio"), None),
        ("HandleWidth", ("Width of the bar", "Ancho de la barra"), None),
        ("HandleThickness", ("Thickness of the bar", "Grosor de la barra"), None),
    ]),
]

# Options that make an UltraTheme what it is. They are not offered in any room.
FIXED = {"Layout", "SwitchStyle"}

VALUES = {
    "Pigment": [("WALLPAPER", "Wallpaper", "Fondo de pantalla"), ("OCHRE", "Ochre", "Ocre"), ("SANGUINE", "Sanguine", "Sanguina"), ("VERDIGRIS", "Verdigris", "Cardenillo"), ("LAPIS", "Lapis lazuli", "Lapislázuli"), ("MALACHITE", "Malachite", "Malaquita"), ("MADDER", "Madder", "Granza"), ("NAPLES", "Naples yellow", "Amarillo de Nápoles"), ("BONE", "Bone", "Hueso"), ("LISA", "Lisa green", "Verde Lisa"), ("CUSTOM", "Your own mix", "Tu mezcla")],
    "PartInk": [("OWN", "Like the rest", "Como el resto"), ("OCHRE", "Ochre", "Ocre"), ("SANGUINE", "Sanguine", "Sanguina"), ("VERDIGRIS", "Verdigris", "Cardenillo"), ("LAPIS", "Lapis lazuli", "Lapislázuli"), ("MALACHITE", "Malachite", "Malaquita"), ("MADDER", "Madder", "Granza"), ("NAPLES", "Naples yellow", "Amarillo de Nápoles"), ("BONE", "Bone", "Hueso"), ("LISA", "Lisa green", "Verde Lisa"), ("UMBER", "Umber", "Sombra")],
    "PlaqueTap": [("MENU", "Open the list", "Abrir la lista"), ("SWITCH", "Switch on or off", "Encender o apagar")],
    "Ground": [("OLIVE", "Olive", "Oliva"), ("UMBER", "Umber", "Sombra"), ("SLATE", "Slate", "Pizarra"), ("WINE", "Wine", "Vino"), ("INK", "Ink", "Tinta"), ("CRYSTAL", "Crystal", "Cristal")],
    "PaletteStyle": [("TONAL_SPOT", "Calm", "Serena"), ("VIBRANT", "Vibrant", "Viva"), ("EXPRESSIVE", "Expressive", "Expresiva"), ("SPRITZ", "Faded", "Apagada"), ("FRUIT_SALAD", "Fruit salad", "Macedonia"), ("RAINBOW", "Rainbow", "Arcoíris"), ("MONOCHROMATIC", "Grisaille", "Grisalla")],
    "GlassTier": [("LITE", "Light", "Ligero"), ("FROSTED", "Frosted", "Esmerilado"), ("LIQUID", "Liquid", "Líquido")],
    "AngelTypeface": [("SYSTEM", "System", "Sistema"), ("ALEGREYA", "Alegreya", "Alegreya"), ("ALEGREYA_SANS", "Alegreya Sans", "Alegreya Sans"), ("FELL", "Fell", "Fell"), ("FRAKTUR", "Fraktur", "Fraktur"), ("CAVEAT", "Caveat", "Caveat"), ("POSTER", "Poster", "Cartel"), ("PIXEL", "Pixel", "Píxel"), ("OUTFIT", "Outfit", "Outfit"), ("INTER", "Inter", "Inter")],
    "LabelWeight": [("REGULAR", "Fine", "Fino"), ("MEDIUM", "Medium", "Medio"), ("BOLD", "Bold", "Grueso")],
    "TileShape": [("CIRCLE", "Medallion", "Medallón"), ("ARCH", "Arch", "Arco"), ("SQUIRCLE", "Pebble", "Canto rodado"), ("ROUNDED", "Rounded", "Redondeado"), ("SHIELD", "Shield", "Escudo"), ("FLOWER", "Flower", "Flor"), ("HEXAGON", "Hexagon", "Hexágono"), ("LEAF", "Leaf", "Hoja"), ("DROP", "Drop", "Gota")],
    "TileFill": [("OIL", "Oil", "Óleo"), ("SOLID", "Tempera", "Temple"), ("GRADIENT", "Gradient", "Degradado"), ("GLASS", "Glass", "Cristal"), ("OUTLINE", "Line", "Línea")],
    "TileIdle": [("FILLED", "Filled", "Rellenos"), ("RING", "Ring", "Anillo"), ("BARE", "Bare", "Desnudos")],
    "TilePalette": [("ACCENT", "Only the accent", "Solo el acento"), ("COLORFUL", "One each", "Uno para cada uno"), ("HARMONY", "In harmony", "En armonía"), ("SIGNAL", "Bright signals", "Señales vivas")],
    "SliderLayout": [("PILLARS", "Vertical", "Verticales"), ("BARS", "Horizontal", "Horizontales")],
    "SliderShape": [("ARCH", "Niche", "Hornacina"), ("CAPSULE", "Capsule", "Cápsula"), ("BLOCK", "Block", "Bloque")],
    "LockInk": [("WALLPAPER", "Wallpaper", "Fondo de pantalla"), ("ACCENT", "The accent", "El acento"), ("CHALK", "Chalk", "Tiza"), ("NAPLES", "Naples yellow", "Amarillo de Nápoles"), ("LISA", "Lisa green", "Verde Lisa"), ("SANGUINE", "Sanguine", "Sanguina"), ("WHITE", "White", "Blanco")],
    "MediaPigment": [("COVER", "From the cover", "De la carátula"), ("ACCENT", "The accent", "El acento")],
    "ConnectionLayout": [("PLAQUES", "Plaques", "Placas"), ("MEDALLIONS", "Small tiles", "Botones pequeños")],
    "ControlModule": [("CONTROLS", "Connections and sliders", "Conexiones y barras"), ("MEDIA", "Media player", "Reproductor"), ("TILES", "Tiles", "Botones")],
    "IconMask": [("SYSTEM", "System", "Sistema"), ("CIRCLE", "Medallion", "Medallón"), ("SQUIRCLE", "Pebble", "Canto rodado"), ("ARCH", "Arch", "Arco"), ("SHIELD", "Shield", "Escudo"), ("FLOWER", "Flower", "Flor"), ("HEXAGON", "Hexagon", "Hexágono"), ("LEAF", "Leaf", "Hoja"), ("DROP", "Drop", "Gota")],
    "ClockPosition": [("END", "Right", "Derecha"), ("CENTER", "Center", "Centro"), ("START", "Left", "Izquierda")],
    "BatteryStyle": [("ICON", "Battery", "Pila"), ("CIRCLE", "Circle", "Círculo"), ("TEXT", "Only text", "Solo texto"), ("DOTTED", "Dotted circle", "Círculo de puntos")],
    "BatteryPercent": [("HIDDEN", "Hidden", "Oculto"), ("INSIDE", "Inside", "Dentro"), ("BESIDE", "Beside", "Al lado")],
    "IslandShow": [("ALWAYS", "Always", "Siempre"), ("ACTIVE", "When in use", "Cuando se usa"), ("OFF", "Off", "Desactivada")],
    "QuickPulldown": [("OFF", "No", "No"), ("RIGHT", "From the right", "Desde la derecha"), ("LEFT", "From the left", "Desde la izquierda")],
}

STRINGS = [
    ("bench_plate", "Sign a print", "Firmar lámina"),
    ("bench_read", "Read a print", "Leer lámina"),
    ("plate_title", "Signed print", "Lámina firmada"),
    ("plate_summary", "Whoever opens this picture with Angel Studio can wear your look.", "Quien abra esta imagen con Angel Studio podrá ponerse tu estilo."),
    ("plate_sign", "Sign here, artist", "Firma aquí, artista"),
    ("plate_send", "Send", "Enviar"),
    ("plate_by", "A work by %1$s", "Obra de %1$s"),
    ("plate_anonymous", "Anonymous, prudently", "Anónimo, por prudencia"),
    ("plate_hint", "Share this picture with Angel Studio to wear it.", "Comparte esta imagen con Angel Studio para ponértelo."),
    ("plate_received", "You have been sent a look", "Te han mandado un estilo"),
    ("plate_found", "Nobody dared to sign it.", "Nadie se ha atrevido a firmarlo."),
    ("plate_found_by", "Signed by %1$s. The responsibility is theirs.", "Firmado por %1$s. La responsabilidad es suya."),
    ("plate_wear", "Wear it", "Ponérmelo"),
    ("plate_missing", "I see no look in there. Not even a bad one.", "Ahí no veo ningún estilo. Ni siquiera uno malo."),
    ("painting_lisa_watching", "La Lisa, watching", "La Lisa, vigilando"),
    ("painting_lisa_dusk_watching", "La Lisa at dusk, watching", "La Lisa al atardecer, vigilando"),
    ("living_description", "Follows your finger with its eyes. Do not poke them.", "Te sigue el dedo con la mirada. No le toques los ojos."),
    ("touch_same", "Same shape as the rest", "La misma forma que el resto"),
    ("tile_wifi", "Wi-Fi", "Wi-Fi"),
    ("tile_internet", "Internet", "Internet"),
    ("tile_bt", "Bluetooth", "Bluetooth"),
    ("tile_cell", "Mobile data", "Datos"),
    ("tile_airplane", "Airplane", "Avión"),
    ("tile_hotspot", "Hotspot", "Punto de acceso"),
    ("tile_flashlight", "Torch", "Linterna"),
    ("tile_dnd", "Modes", "Modos"),
    ("tile_battery", "Battery saver", "Ahorro"),
    ("tile_location", "Location", "Ubicación"),
    ("tile_night", "Night light", "Luz nocturna"),
    ("tile_dark", "Dark theme", "Tema oscuro"),
    ("tile_screenrecord", "Screen record", "Grabar"),
    ("tile_rotation", "Rotation", "Rotación"),
    ("tile_cast", "Cast", "Enviar"),
    ("tile_alarm", "Alarm", "Alarma"),
    ("tile_wallet", "Wallet", "Cartera"),
    ("tile_controls", "Home", "Casa"),
    ("tile_mictoggle", "Microphone", "Micrófono"),
    ("tile_cameratoggle", "Camera", "Cámara"),
    ("tile_nfc", "NFC", "NFC"),
    ("tile_vpn", "VPN", "VPN"),
    ("tile_sync", "Sync", "Sincronizar"),
    ("tile_caffeine", "Caffeine", "Cafeína"),
    ("tile_aod", "Always on", "Siempre activa"),
    ("tile_heads_up", "Heads up", "Avisos"),
    ("tile_qr_code_scanner", "QR scanner", "Escáner QR"),
    ("app_name", "Angel Studio", "Angel Studio"),
    ("mascot_name", "Calamardo Lisa, art critic", "Calamardo Lisa, crítico de arte"),
    ("mascot_short", "Calamardo Lisa", "Calamardo Lisa"),
    ("widget_month", "Calendar", "Calendario"),
    ("widget_clock", "Clock", "Reloj"),
    ("widget_next", "Up Next", "A continuación"),
    ("widget_next_about", "Keep track of your upcoming events and meetings.", "Consulta tus próximos eventos y reuniones."),
    ("widget_whole_month", "Month", "Mes"),
    ("widget_month_about", "See today's date and the whole month at a glance.", "Consulta de un vistazo la fecha de hoy y el mes entero."),
    ("widget_city", "City", "Ciudad"),
    ("widget_clock_about", "See the time where you are.", "Consulta la hora del lugar en el que estás."),
    ("widget_forecast", "Forecast", "Previsión"),
    ("widget_forecast_about", "See the current weather conditions and forecast for a location.", "Consulta el tiempo actual y la previsión de una ubicación."),
    ("widget_list", "List", "Lista"),
    ("widget_list_about", "Get things done by viewing and completing reminders in a list.", "Consulta y completa los recordatorios de una lista."),
    ("widget_no_events", "No Events Today", "Sin eventos hoy"),
    ("widget_more_events", "%1$d all-day events", "%1$d eventos de día"),
    ("widget_all_done", "No Reminders", "Sin recordatorios"),
    ("settings_summary", "Colors, blur, fonts, control centre, icons and bars", "Colores, desenfoque, tipografías, centro de control, iconos y barras"),
    ("state_on", "On", "Activado"),
    ("state_off", "Off", "Desactivado"),
    ("gallery", "Gallery", "Galería"),
    ("gallery_discard", "Remove from the gallery", "Quitar de la galería"),
    ("rooms", "Rooms", "Salas"),
    ("workbench", "Workbench", "Mesa de trabajo"),
    ("room_back", "Back", "Volver"),
    ("room_shuffle", "Surprise me", "Sorpréndeme"),
    ("room_reset", "Undo my changes in this room", "Deshacer mis cambios en esta sala"),
    ("room_changed", "Changed by you: %1$d", "Cambiado por ti: %1$d"),
    ("move_up", "Move up", "Subir"),
    ("tile_improvise", "Improvise", "Improvisar"),
    ("bench_shuffle", "Surprise me", "Sorpréndeme"),
    ("bench_keep", "Hang in the gallery", "Colgar en la galería"),
    ("bench_undo", "Previous look", "Estilo anterior"),
    ("bench_copy", "Copy look", "Copiar estilo"),
    ("bench_paste", "Paste look", "Pegar estilo"),
    ("bench_invalid", "The clipboard does not contain a look", "El portapapeles no contiene un estilo"),
    ("bench_count", "There are about %1$s × 10%2$s different looks.", "Hay unos %1$s × 10%2$s estilos distintos."),
    ("work_yours", "Yours", "Tuyo"),
    ("work_lisa", "The original", "La original"),
    ("work_crystal", "iOS 27", "iOS 27"),
    ("work_clear", "Clear", "Transparente"),
    ("work_tinted", "Tinted", "Tintado"),
    ("ultrathemes", "UltraThemes", "UltraThemes"),
    ("ultrathemes_summary", "Each one is a whole system, with settings of its own. What you change in one stays in it.", "Cada uno es un sistema entero, con sus propios ajustes. Lo que cambies en uno se queda en él."),
    ("theme_lisa", "Lisa", "Lisa"),
    ("theme_lisa_summary", "Oil, pigments and dyes. By Calamardo Lisa, who regrets it already.", "Óleos, pigmentos y tintes. De Calamardo Lisa, que ya se arrepiente."),
    ("theme_ios", "iOS", "iOS"),
    ("theme_ios_summary", "Liquid Glass, Control Center by pages and springs in every movement.", "Liquid Glass, centro de control por páginas y muelles en cada gesto."),
    ("theme_in_use", "In use", "En uso"),
    ("theme_wear", "Use", "Usar"),
    ("theme_open", "Customize", "Personalizar"),
    ("ios_styles", "Styles", "Estilos"),
    ("ios_wallpapers", "Wallpapers", "Fondos"),
    ("ios_note_standby", "StandBy will turn on when the phone is placed on its side while charging to show information like widgets, photo frames, or clocks.", "La función En reposo se activa cuando el teléfono se coloca de lado mientras se carga para mostrar información como widgets, marcos de fotos o relojes."),
    ("ios_standby_off", "Turn Off Display", "Apagar pantalla"),
    ("ios_standby_automatic", "Automatically", "Automáticamente"),
    ("ios_standby_soon", "After 20 Seconds", "Tras 20 segundos"),
    ("ios_standby_never", "Never", "Nunca"),
    ("ios_note_standby_off", "The display turns off automatically when the phone is not in use and the room is dark.", "La pantalla se apaga automáticamente cuando el teléfono no se usa y la habitación está a oscuras."),
    ("ios_standby_night", "Night Mode", "Modo nocturno"),
    ("ios_note_standby_night", "StandBy displays with a red tint in low ambient lighting.", "En reposo se muestra con un tono rojo cuando hay poca luz ambiental."),
    ("ios_standby_motion", "Motion To Wake", "Activar con movimiento"),
    ("ios_note_standby_motion", "StandBy turns the display on when motion is detected in low ambient lighting.", "En reposo enciende la pantalla cuando detecta movimiento con poca luz ambiental."),
    ("ios_shuffle", "Try another combination", "Probar otra combinación"),
    ("ios_sample_title", "The lake at first light", "El lago al amanecer"),
    ("ios_sample_text", "We left before the sun was up. The water was so still that the hills seemed to go on beneath it, and nobody wanted to be the first to speak.", "Salimos antes de que asomara el sol. El agua estaba tan quieta que las colinas parecían seguir por debajo, y nadie quería ser el primero en hablar."),
    ("ios_sample_search", "Search", "Buscar"),
    ("ios_keep", "Save this style", "Guardar este estilo"),
    ("ios_undo", "Go back to the previous style", "Volver al estilo anterior"),
    ("ios_reset", "Reset", "Restablecer"),
    ("ios_yours", "Saved", "Guardado"),
    ("ios_wall_blue", "Blue wave", "Ola azul"),
    ("ios_wall_dawn", "Dawn", "Amanecer"),
    ("ios_wall_night", "Night", "Noche"),
    ("ios_hung", "Wallpaper set", "Fondo puesto"),
    ("ios_color_blue", "Blue", "Azul"),
    ("ios_color_purple", "Purple", "Morado"),
    ("ios_color_pink", "Pink", "Rosa"),
    ("ios_color_red", "Red", "Rojo"),
    ("ios_color_orange", "Orange", "Naranja"),
    ("ios_color_yellow", "Yellow", "Amarillo"),
    ("ios_color_green", "Green", "Verde"),
    ("ios_color_teal", "Teal", "Turquesa"),
    ("work_harbour", "Harbour at night", "Puerto de noche"),
    ("work_carmine", "Carmine altarpiece", "Retablo carmín"),
    ("work_glasshouse", "Glasshouse", "Invernadero"),
    ("work_charcoal", "Charcoal", "Carboncillo"),
    ("work_codex", "Codex", "Códice"),
    ("work_arcade", "Arcade", "Recreativa"),
    ("work_poster", "Poster", "Cartel"),
    ("work_notebook", "Notebook", "Cuaderno"),
    ("work_garden", "Garden", "Jardín"),
    ("paintings", "Paintings", "Cuadros"),
    ("painting_lisa", "La Lisa", "La Lisa"),
    ("painting_lisa_dusk", "La Lisa at dusk", "La Lisa al atardecer"),
    ("painting_valley", "The valley alone", "El valle a solas"),
    ("painting_dusk", "River at dusk", "Río al atardecer"),
    ("painting_harbour", "River at night", "Río de noche"),
    ("painting_morning", "Morning mist", "Niebla de la mañana"),
    ("easel_title", "Paint a photo", "Pintar una foto"),
    ("easel_offer", "Bring me a photo", "Tráeme una foto"),
    ("easel_1", "Do not move. Well, you are a photo.", "No te muevas. Bueno, eres una foto."),
    ("easel_2", "I have seen worse models. Not many.", "He visto modelos peores. No muchos."),
    ("easel_3", "Silence. I am suffering for art.", "Silencio. Estoy sufriendo por el arte."),
    ("easel_4", "Fix the ugly parts? I am a painter, not a surgeon.", "¿Arreglar lo feo? Soy pintor, no cirujano."),
    ("easel_dry", "Done. You may applaud.", "Listo. Puedes aplaudir."),
    ("easel_hang", "Hang it as wallpaper", "Colgar como fondo"),
    ("easel_mix", "Paint the system with its colors", "Pintar el sistema con sus colores"),
    ("easel_dab", "Color %1$d of the painting", "Color %1$d del cuadro"),
    ("easel_depth", "Clock behind something", "Reloj detrás de algo"),
    ("easel_depth_ready", "Clock behind: ready", "Reloj detrás: listo"),
    ("easel_trace", "Go around the figure with your finger. I will take care of the edges.", "Rodea la figura con el dedo. De los bordes me encargo yo."),
    ("easel_traced", "Is that it? I have seen worse scissors.", "¿Es eso? He visto tijeras peores."),
    ("easel_missed", "There is nothing inside. Go all the way around it.", "Ahí dentro no hay nada. Rodéala entera."),
    ("easel_accept", "That is it", "Eso es"),
    ("easel_again", "None", "Ninguna"),
    ("easel_save", "Keep a copy", "Guardar copia"),
    ("easel_saved", "Saved in Pictures, Angel Studio", "Guardado en Pictures, Angel Studio"),
    ("easel_unreadable", "That photo cannot be opened", "No se puede abrir esa foto"),
    ("brush_broad", "Broad brush", "Brocha"),
    ("brush_round", "Brush", "Pincel"),
    ("brush_fine", "Fine brush", "Pincel fino"),
    ("finder_hint", "What shall we touch up?", "¿Qué retocamos?"),
    ("finder_clear", "Clear", "Borrar"),
    ("finder_nothing", "I do not paint that. Not yet.", "Eso no lo pinto. Todavía."),
    ("painting_hung", "Hung on your wall", "Colgado en tu pared"),
    ("painting_failed", "The nail did not hold. Try again.", "El clavo no aguantó. Inténtalo otra vez."),
    ("portrait_title", "La Lisa", "La Lisa"),
    ("portrait_caption", "Oil on glass. Private collection.", "Óleo sobre cristal. Colección privada."),
    ("portrait_0", "Three taps to see me. The Louvre charges for this.", "Tres toques para verme. En el Louvre cobran por esto."),
    ("portrait_1", "Please do not touch the painting.", "Por favor, no toques el cuadro."),
    ("portrait_2", "You touched the painting.", "Has tocado el cuadro."),
    ("portrait_3", "I am not smiling. It is the varnish.", "No estoy sonriendo. Es el barniz."),
    ("portrait_4", "I follow you with my eyes because I do not trust you.", "Te sigo con la mirada porque no me fío de ti."),
    ("portrait_5", "Five hundred years of art so that you could look at your battery.", "Quinientos años de arte para que mires la batería."),
    ("portrait_6", "Would you like me to play the clarinet? No? Nobody ever does.", "¿Quieres que toque el clarinete? ¿No? Nunca quiere nadie."),
    ("portrait_7", "My shift ended an hour ago.", "Mi turno acabó hace una hora."),
    ("portrait_8", "If you hear laughing, it is the neighbour. Ignore him.", "Si oyes risas, es el vecino. Ignóralo."),
    ("portrait_9", "You are still here. So am I. What a pity for both of us.", "Sigues aquí. Yo también. Qué pena para los dos."),
    ("exhibition", "Exhibition", "Exposición"),
    ("exhibition_summary", "Wake up to a different look every day.", "Despierta cada día con un aspecto distinto."),
    ("exhibition_permanent", "Permanent", "Permanente"),
    ("exhibition_gallery", "Gallery", "Galería"),
    ("exhibition_improvised", "Improvised", "Improvisada"),
    ("widget_description", "The time, and what Calamardo Lisa thinks of it", "La hora, y lo que opina de ella Calamardo Lisa"),
    ("widget_date", "EEEE, MMMM d", "EEEE, d 'de' MMMM"),
    ("widget_night_0", "At this hour only artists are awake. And you.", "A estas horas solo estamos despiertos los artistas. Y tú."),
    ("widget_night_1", "Go to sleep. I cannot, I am painted with my eyes open.", "Vete a dormir. Yo no puedo, me pintaron con los ojos abiertos."),
    ("widget_night_2", "Lower the brightness. The varnish hurts.", "Baja el brillo. Me escuece el barniz."),
    ("widget_morning_0", "Good morning. That is a manner of speaking.", "Buenos días. Es una forma de hablar."),
    ("widget_morning_1", "Another day at the cash register.", "Otro día en la caja registradora."),
    ("widget_morning_2", "Too early for so much notification.", "Es muy pronto para tanta notificación."),
    ("widget_afternoon_0", "You have looked at the time again. It has not changed much.", "Has vuelto a mirar la hora. No ha cambiado mucho."),
    ("widget_afternoon_1", "Five centuries posing and nobody offers me a chair.", "Cinco siglos posando y nadie me ofrece una silla."),
    ("widget_afternoon_2", "I was about to practise the clarinet. You have been lucky.", "Iba a ensayar el clarinete. Has tenido suerte."),
    ("widget_evening_0", "The day is over. Finally, something well done.", "Se acaba el día. Por fin algo bien hecho."),
    ("widget_evening_1", "If anyone calls, I am not in the painting.", "Si llama alguien, no estoy en el cuadro."),
    ("widget_evening_2", "Charge the phone. I am not going out in the dark.", "Carga el móvil. A oscuras no poso."),
    ("preview_light", "Sample brightness", "Brillo de muestra"),
    ("preview_sound", "Sample volume", "Volumen de muestra"),
    ("preview_network", "Krusty Krab", "Crustáceo Crujiente"),
    ("preview_wifi", "Wi-Fi", "Wi-Fi"),
    ("preview_bluetooth", "Bluetooth", "Bluetooth"),
    ("preview_data", "Data", "Datos"),
    ("preview_torch", "Torch", "Linterna"),
    ("preview_quiet", "Quiet", "Silencio"),
    ("preview_rotation", "Rotation", "Rotación"),
    ("preview_night", "Night", "Noche"),
    ("preview_plane", "Airplane", "Avión"),
    ("critic_default", "It is my portrait. Naturally it cannot be improved. Go on, ruin it.", "Es mi retrato. Es evidente que no se puede mejorar. Adelante, estropéalo."),
    ("critic_silence", "I have seen worse. Not often.", "He visto cosas peores. No muchas."),
    ("critic_stock", "You turned my work off. I expected nothing and I am still let down.", "Has apagado mi obra. No esperaba nada y aun así me decepcionas."),
    ("critic_no_mascot", "You took me out of the panel. I did not want to be there anyway.", "Me has quitado del panel. Tampoco quería estar ahí."),
    ("critic_pixel", "Ah, letters made of little squares. How moving.", "Ah, letras hechas de cuadraditos. Qué emotivo."),
    ("critic_fraktur", "Nobody will be able to read it. At last, true art.", "Nadie va a poder leerlo. Por fin, arte de verdad."),
    ("critic_capitals", "THERE IS NO NEED TO SHOUT.", "NO HACE FALTA GRITAR."),
    ("critic_bounce", "It bounces. Like my neighbour. I beg you to stop.", "Rebota. Como mi vecino. Te suplico que pares."),
    ("critic_no_blur", "Without blur you can see what is behind. That was what it was for.", "Sin desenfoque se ve lo que hay detrás. Para eso estaba."),
    ("critic_blur", "So much blur that I cannot tell where my studio ends.", "Tanto desenfoque que ya no sé dónde acaba mi estudio."),
    ("critic_crowded", "Six columns. Is it a panel or the cash register at work?", "Seis columnas. ¿Es un panel o la caja registradora de mi trabajo?"),
    ("critic_sharp", "Not one curve. You must be great fun at parties.", "Ni una curva. En las fiestas debes de ser la monda."),
    ("critic_flower", "Little flowers. How daring.", "Florecitas. Qué atrevimiento."),
    ("critic_glass", "Glass. Of course. Like everybody else.", "Cristal. Cómo no. Como todo el mundo."),
    ("critic_gradient", "A gradient. Someone has discovered computers.", "Un degradado. Alguien ha descubierto el ordenador."),
    ("critic_bare", "You have left them bare. Minimalism, or laziness?", "Los has dejado desnudos. ¿Minimalismo o pereza?"),
    ("critic_icons", "You have cut out every icon. I hope you used the good scissors.", "Has recortado todos los iconos. Espero que con las tijeras buenas."),
    ("critic_icon_oil", "I have painted every icon by hand. You are welcome. Nobody says it.", "He pintado todos los iconos a mano. De nada. Nadie lo dice nunca."),
    ("critic_ink", "All black. My clarinet case has more joy in it.", "Todo negro. El estuche de mi clarinete tiene más alegría."),
    ("critic_lisa", "My green. At least you have taste in models.", "Mi verde. Al menos tienes gusto para los modelos."),
    ("critic_lapis", "Lapis lazuli used to cost more than gold. You have it for free, and so you use it.", "El lapislázuli costaba más que el oro. Tú lo tienes gratis, y así lo usas."),
    ("critic_monochrome", "A single color. Very elegant, or you ran out of paint.", "Un solo color. Muy elegante, o te has quedado sin pintura."),
    ("critic_caveat", "It looks written on the bus.", "Parece escrito en el autobús."),
    ("critic_thin", "Oil without brush strokes. That is what I call a wall.", "Óleo sin pincelada. Yo a eso lo llamo pared."),
]


def snake(name):
    return re.sub(r"(?<!^)(?<!_)([A-Z])", r"_\1", name).lower()


def escape(text):
    return text.replace("&", "&amp;").replace("<", "&lt;").replace("'", "\\'")


def main():
    rows = list(STRINGS)
    for key, _, _, title, summary, options in ROOMS:
        rows.append((f"room_{key.lower()}", *title))
        rows.append((f"room_{key.lower()}_summary", *summary))
        for name, label, note in options:
            rows.append((f"option_{snake(name)}", *label))
            if note:
                rows.append((f"note_{snake(name)}", *note))
    for key, _, _, _, title, summary, options in IOS_ROOMS:
        rows.append((f"ios_{key.lower()}", *title))
        rows.append((f"ios_{key.lower()}_summary", *summary))
        for name, label, note in options:
            rows.append((f"ios_option_{snake(name)}", *label))
            if note:
                rows.append((f"ios_note_{snake(name)}", *note))
    for enum, values in VALUES.items():
        rows += [(f"{snake(enum)}_{v.lower()}", en, es) for v, en, es in values]
    for folder, column in (("values", 1), ("values-es", 2)):
        body = "".join(f'    <string name="{r[0]}">{escape(r[column])}</string>\n' for r in rows)
        write(f"res/{folder}/strings.xml", f'<?xml version="1.0" encoding="utf-8"?>\n<!-- Generated by tools/catalogue.py. -->\n<resources>\n{body}</resources>\n')

    options = [o for room in ROOMS for o in room[5]]
    imports = sorted(["AngelOption", "AngelOptions", *VALUES])
    rooms = ""
    for key, pigment, preview, _, _, own in ROOMS:
        items = "".join(f"            AngelOptions.{o[0]},\n" for o in own)
        rooms += (
            f"    {key}(\n        R.string.room_{key.lower()},\n        R.string.room_{key.lower()}_summary,\n"
            f"        AngelPigments.{pigment},\n        preview = {str(preview).lower()},\n        listOf(\n{items}        ),\n    ),\n"
        )
    ios_rooms = ""
    for key, glyph, color, preview, _, _, own in IOS_ROOMS:
        items = "".join(f"            AngelOptions.{o[0]},\n" for o in own)
        ios_rooms += (
            f"    {key}(\n        R.string.ios_{key.lower()},\n        R.string.ios_{key.lower()}_summary,\n"
            f"        R.drawable.ios_{glyph},\n        AngelSignals.{color},\n        preview = {str(preview).lower()},\n"
            f"        listOf(\n{items}        ),\n    ),\n"
        )
    ios_options = [o for room in IOS_ROOMS for o in room[6]]
    ios_titles = "".join(f"        AngelOptions.{o[0]} -> R.string.ios_option_{snake(o[0])}\n" for o in ios_options)
    ios_notes = "".join(f"        AngelOptions.{o[0]} -> R.string.ios_note_{snake(o[0])}\n" for o in ios_options if o[2])
    titles = "".join(f"        AngelOptions.{o[0]} -> R.string.option_{snake(o[0])}\n" for o in options)
    notes = "".join(f"        AngelOptions.{o[0]} -> R.string.note_{snake(o[0])}\n" for o in options if o[2])
    labels = "".join(
        f"        {enum}.{v[0]} -> R.string.{snake(enum)}_{v[0].lower()}\n" for enum, values in VALUES.items() for v in values
    )
    write(
        "src/org/theangelos/studio/StudioCatalogue.kt",
        f"""/*
 * Copyright (C) 2026 The Angel OS Project
 * SPDX-License-Identifier: Apache-2.0
 */

// Generated by tools/catalogue.py.

package org.theangelos.studio

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
{"".join(f"import org.theangelos.ui.settings.{i}{chr(10)}" for i in imports)}import org.theangelos.ui.theme.AngelPigments
import org.theangelos.ui.theme.AngelSignals

/** The rooms of the Lisa UltraTheme and what each of them changes. */
internal enum class Room(
    @StringRes val title: Int,
    @StringRes val summary: Int,
    val pigment: Color,
    /** Whether the control centre preview shows what the room does. */
    val preview: Boolean,
    val options: List<AngelOption<*>>,
) {{
{rooms}}}

/** The settings of the iOS UltraTheme. */
internal enum class IosRoom(
    @StringRes val title: Int,
    @StringRes val summary: Int,
    @DrawableRes val glyph: Int,
    val color: Color,
    val preview: Boolean,
    val options: List<AngelOption<*>>,
) {{
{ios_rooms}}}

@StringRes
internal fun iosTitleOf(option: AngelOption<*>): Int =
    when (option) {{
{ios_titles}        else -> error("Untitled option ${{option.key}}")
    }}

@StringRes
internal fun iosNoteOf(option: AngelOption<*>): Int? =
    when (option) {{
{ios_notes}        else -> null
    }}

@StringRes
internal fun titleOf(option: AngelOption<*>): Int =
    when (option) {{
{titles}        else -> error("Untitled option ${{option.key}}")
    }}

@StringRes
internal fun noteOf(option: AngelOption<*>): Int? =
    when (option) {{
{notes}        else -> null
    }}

@StringRes
internal fun labelOf(value: Enum<*>): Int =
    when (value) {{
{labels}        else -> error("Unlabelled value $value")
    }}
""",
    )
    check(options + ios_options)


def check(options):
    """Every option and value declared in the framework must be in the tables above."""
    source = ROOT.parent / "frameworks_angel/ui/src/org/theangelos/ui/settings/AngelOptions.kt"
    if not source.exists():
        return
    text = source.read_text(encoding="utf-8")
    declared = set(re.findall(r"^    val (\w+) =", text, re.M))
    missing = declared ^ ({o[0] for o in options} | FIXED)
    assert not missing, f"Options out of step: {missing}"
    listed = set(re.findall(r"\w+", text[text.index("listOf("):text.index("val combinations")]))
    assert declared <= listed, f"Not in AngelOptions.all: {declared - listed}"
    for enum, values in VALUES.items():
        body = re.search(rf"enum class {enum}\b.*?\{{\n(.*?)\n\}}", text, re.S).group(1)
        names = re.findall(r"^    ([A-Z][A-Z_]+)\b", body, re.M)
        assert names == [v[0] for v in values], f"{enum} out of step: {names}"


def write(path, text):
    (ROOT / path).write_text(text, encoding="utf-8", newline="\n")


if __name__ == "__main__":
    main()
