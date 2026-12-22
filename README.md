# Barcode Home Widget

Show barcodes and QR codes as home screen widgets on Android. Tap a barcode on the widget to blur it for safe scanning. Tap it again to show it.

## Features

- Save many barcodes with a title and content.
- Use Code39, Code128, QR Code, EAN-13, EAN-8 or UPC-A format.
- Show one barcode per home screen widget.
- Hide the content text under the barcode, or show it.
- Tap the barcode on a widget to blur it. Tap it again to remove the blur.
- Open a barcode in full screen for easy scanning from a distance.
- Undo a delete from the message at the bottom of the screen.
- Pick a title background color for each barcode.
- Resize a widget on the home screen.
- Change widget settings later from the home screen.
- Long press a barcode in the list to reorder it.
- Export data to a JSON backup file and restore it later.

## Data and backup

The app saves all data only on the phone, in private app storage. It has no Internet permission and sends no data anywhere.

There is no automatic backup. If you reinstall the app or change to a new phone, you lose all barcodes. Use **Export data** in the menu to save a backup file, and **Restore data** to load it.

Notes about backup:

- The backup file holds barcodes only. It does not hold widget settings, such as which barcode a widget shows, the text setting, or the blur state.
- Restore keeps barcodes that are already on the phone. A barcode with the same ID is replaced. A new barcode is added.
- After a reinstall or phone change, add the widgets to your home screen again.
- The app uses the Android file picker. Pick any folder for the backup file. No extra permission is needed.

## Requirements

- Android 8.0 (API 26) or newer. Android 15 (API 35) is the target.
- Android Studio with JDK 17, or a command line build with JDK 17 and the Android SDK.

## Build and install

Build a debug APK:

```sh
./gradlew assembleDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. A ready debug APK is also in the project root as `BarcodeHomeWidget.apk`.

Install it on a phone with USB debugging on:

```sh
adb install -r BarcodeHomeWidget.apk
```

Or open the project in Android Studio and run the `app` configuration.

The debug build uses the package name `com.barcodehome.widget`.

## How to use

1. Open the app and tap **Add barcode**.
2. Type a title, the content, and pick a format. Pick a title background color.
3. Turn **Show content text under barcode** off to hide the text under the barcode.
4. Tap **OK** to save.
5. Long press an empty area on the home screen and tap **Widgets**.
6. Find **Barcode Home Widget** and drag the **Barcode** widget to the home screen.
7. Pick a barcode for the widget. Set the text option for this widget. Tap **Save widget**.
8. Tap the barcode on the widget to blur it. Tap it again to remove the blur.
9. Tap the small full screen icon in the widget title bar, or the same icon on a card in the app, to show the barcode large for scanning. The full screen view opens in landscape, is always sharp and sets the screen to full brightness.

If you delete a barcode by mistake, tap **Undo** on the message at the bottom of the screen.

To change a widget later, tap its title bar, or long press it and tap **Settings** or **Edit**. To change the barcode itself, use **Edit** in the app.

To save a backup, tap the menu and pick **Export data**. To load a backup, pick **Restore data**.

## Formats

- **Code39**: uppercase A-Z, digits 0-9, space and `- . $ / + %`. Use Code128 for lowercase letters.
- **Code128**: letters, digits and punctuation. Uppercase and lowercase stay as typed.
- **QR Code**: any text, including long text, accents and symbols.
- **EAN-13**: 12 or 13 digits. Type 12 digits and the app adds the check digit.
- **EAN-8**: 7 or 8 digits. Type 7 digits and the app adds the check digit.
- **UPC-A**: 11 or 12 digits. Type 11 digits and the app adds the check digit.

## Tests

Run the unit tests:

```sh
./gradlew testDebugUnitTest
```

The tests use JUnit and Robolectric. They cover barcode drawing, blur, widget settings, blur on tap, export and restore, undo delete, the full screen view and the retail formats.

Run lint:

```sh
./gradlew lintDebug
```

## Project structure

```
app/src/main/java/com/barcodehome/widget/
  MainActivity.kt            List, edit mode, undo delete, export and restore
  BarcodeFullscreenActivity.kt  Large barcode view for scanning
  WidgetConfigActivity.kt    Widget setup and settings
  BarcodeDialogFragment.kt   Add and edit barcode dialog
  barcode/BarcodeRenderer.kt Draws barcodes and the blur
  barcode/BarcodeCardView.kt Barcode card shown in the app
  data/BarcodeStore.kt       Local storage and backup file
  model/Barcode.kt           Data classes and colors
  widget/BarcodeWidgetProvider.kt  Widget drawing and tap handling
app/src/main/res/layout/     Screen and widget layouts
app/src/main/res/values/     Strings and theme
app/src/test/                Unit tests
```

## Libraries

- AndroidX Core, AppCompat, Activity and RecyclerView
- Material Components for Android
- ZXing core (barcode and QR code drawing)

## Limitations

- The app does not request the camera or scan barcodes.
- The backup file holds barcodes only. Widgets must be added again after a reinstall or phone change.
- The app is built for a single phone. It has no account and no cloud sync.
