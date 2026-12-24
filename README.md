# Angel Studio

Personalization app of The Angel OS, with an entry on the first page of Settings. It has ready-made looks, a room for each kind of option, a live preview and a resident art critic.

`Forge.kt` carries a look to the rest of the system: resource overlays for Android, SystemUI and the launcher, the Material You palette, and settings of Android and LineageOS.

The easel (`EaselActivity`) paints a photo of the user stroke by stroke, following [Hertzmann's algorithm](https://dl.acm.org/doi/10.1145/280814.280951), and offers its colors to the rest of the system. The user can also go around a figure in it: `Figure.kt` finds the real edge near the line, and SystemUI places the clock of the lock screen behind it.

A look can be signed and sent as a picture (`PlateActivity.kt`). It carries the look in a QR code, which Angel Studio recognizes when the picture is shared back with it. `PlateCode.kt` describes the format.

`LivingPainting.kt` is a live wallpaper: La Lisa follows the finger with its eyes. It only draws while something moves.

Names and descriptions come from `tools/catalogue.py`, which writes the strings and `StudioCatalogue.kt` and checks that no option is missing.

Part of **The Angel OS**, a custom ROM based on LineageOS 24 (Android 17).
Reference device: Xiaomi Redmi Note 13 4G (sapphire / sapphiren).

> Early development: builds on LineageOS 24 and runs on the reference device; performance is still being tuned.

Place it at `packages/apps/AngelStudio` in the source tree.

Licensed under Apache-2.0.

## UltraThemes

The first page (`Hub.kt`) offers the UltraThemes, declared in `Gallery.kt`. The layout of the control centre tells which one a look belongs to.

- **Lisa**: `Lobby.kt` and `RoomScreen.kt`, with the rooms of `ROOMS` in `tools/catalogue.py`.
- **iOS**: `IosStudio.kt`, with the rooms of `IOS_ROOMS` in the same file.

`StudioModel.kt` keeps the last look of each, so that changing themes loses nothing. The daily exhibition and the dice stay inside the one in use.

## Apps of the iOS UltraTheme

`Forge.kt` turns these on with that theme and off with any other.

- **Notes** (`Notes.kt`, `NotesActivity.kt`) and **Reminders** (`Reminders.kt`, `RemindersActivity.kt`) keep everything in files of the app.
- **Weather** (`Weather.kt`, `WeatherActivity.kt`, `WeatherWidget.kt`) shows the cities that the user adds. It never asks for the location of the phone. The data is by [Open-Meteo.com](https://open-meteo.com/), under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); its free service is for non-commercial use.
- **StandBy** (`StandBy.kt`) is a screen saver. SystemUI starts it when the phone charges on its side.
