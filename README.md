# DropRoute

**Offline-first Android delivery route planner built for independent parcel couriers in Malaysia.**

DropRoute (`com.fmz.droproute`) is a lightweight, open-source native Android app built with **Kotlin**, **Jetpack Compose**, and **Material 3** for independent riders and van drivers (SPX, LEX, J&T Express, Ninja Van, Pos Laju, Lalamove, Flash Express) delivering **50–120+ parcels per day**.

No ads, no forced login, no subscriptions, and no onboarding clutter — just **zero-friction label scanning**, **one-tap on-device route optimization**, and a **one-handed focus UI** that survives condo basements and lift dead zones.

---

## Key Features

### 1. Home / Today's Stops (`HomeScreen`)
- **Live Progress Bar:** Tracks `Delivered / Total`, remaining stops, total pending parcels, and failed deliveries at a glance.
- **Clean Stop List:** Sequence badges (`1`, `2`, `3`…), bold building/unit names, parcel-count badges (`x3 parcels`) for multi-parcel condo drops, `"Pin needed"` offline indicators, and status styling.
- **Zero-Friction Address Entry:**
  - **Scan Label FAB:** Launches the on-device CameraX + ML Kit OCR scanner.
  - **Add / Paste Sheet:** Manual entry, one-tap clipboard auto-parse, parcel count stepper, quick note chips (*Leave at guardhouse*, *Call on arrival*, *Lobby drop-off*, *COD*), and Android `ACTION_SEND` share receiver for pasted WhatsApp addresses or Google Maps pins.
- **One-Tap Optimize & Start:** Acquires current GPS via `FusedLocationProviderClient`, runs the on-device Nearest Neighbor + 2-opt optimizer, persists the sequence to Room, and jumps straight into Active Delivery mode.
- **Settings Menu:** Switch preferred navigation app (**Waze** vs. **Google Maps**), toggle **Return to start**, clear delivered stops, or reset all stops for a new day.

### 2. Malaysian Shipping Label Scanner (`ScannerScreen`)
- Full-screen **CameraX** preview with a rectangular framing overlay and live **Flash/Torch** toggle.
- Runs **Google ML Kit Text Recognition** 100% on-device (no photos leave the phone).
- **`MalaysianLabelParser`** tuned for Malaysian shipping labels:
  - Extracts Malaysian mobile & landline formats (`01X-XXXXXXX`, `011-XXXXXXXX`, `+601X…`, `601X…`).
  - Extracts 5-digit Malaysian postcodes (`\b\d{5}\b`).
  - Isolates recipient blocks (`To:`, `Penerima:`, `Receiver:`) while ignoring sender/merchant addresses and courier tracking noise.
  - Identifies condo/apartment units & buildings (`Blok`, `Unit`, `Level`, `Tingkat`, `Residensi`, `Kondominium`, `A-12-03`, etc.) and multi-line Malaysian addresses (`Jalan`, `Lorong`, `Taman`, `Seksyen`, `Selangor`, `Kuala Lumpur`, etc.).
- **Confirm & Add** bottom sheet for instant typo fixes or adding guardhouse notes before saving.
- **Batch Scan Mode:** Keep scanning parcels back-to-back without bouncing back to Home.

### 3. Active Delivery / Focus Mode (`ActiveDeliveryScreen`)
- Engineered strictly for **one-handed use** on motorbike mounts and van dashboards (56dp–62dp primary touch targets, Light & Dark themes, haptic feedback).
- Displays only the current stop (`1 of N remaining`), oversized typography for **Unit/Building**, **Full Address**, and **Delivery Note**, plus a prominent **Parcel Count chip** so riders grab the right number of boxes before walking up.
- **3 Oversized Action Buttons:**
  1. **Navigate** — deep-links straight to Waze (`https://waze.com/ul?ll=lat,lng&navigate=yes`) or Google Maps (`google.navigation:q=lat,lng`), falling back to address search if unpinned.
  2. **WhatsApp** — normalizes Malaysian phone numbers (`012…` → `6012…`) and opens `wa.me` with a pre-filled greeting: *"Salam/Hi [Name], your parcel is on the way."*
  3. **Call** — opens the system dialer (`ACTION_DIAL`).
- **Swipe or Tap Completion:** Supports `SwipeToDismissBox` (right = Delivered, left = Failed) alongside large bottom **Delivered** / **Failed** buttons. Failed stops pop up one-tap quick-reason chips (*No answer*, *Wrong address*, *Reschedule*).
- **Undo Snackbar** on every status change to recover instantly from accidental taps.

### Zero-Cost Offline-First Geocoding
- **`GeocoderService`** pipeline:
  1. **Instant offline extraction** if a shared Google Maps URL or `lat,lng` pair is present.
  2. **Android built-in `Geocoder`** (biased to Malaysia).
  3. **OpenStreetMap Nominatim fallback** with compliant `User-Agent` header and rate limiting.
  4. **Never loses a parcel:** If offline or geocoding fails, the stop is saved locally with `(0.0, 0.0)` flagged as `"Pin needed"` and can be retried later or navigated by address text.

---

## Tech Stack & Architecture

DropRoute follows **MVVM + Clean Architecture** (`UI → ViewModel → Repository → Data`) with a Single-Activity Compose setup:

| Layer | Technology |
| :--- | :--- |
| **Language** | Kotlin 100% |
| **UI & Navigation** | Jetpack Compose, Material 3 (Light & Dark), Navigation Compose |
| **Dependency Injection** | Dagger Hilt |
| **Local Storage** | Room (SQLite) + DataStore Preferences |
| **Camera & OCR** | CameraX + Google ML Kit Text Recognition (on-device) |
| **Location** | Google Play Services `FusedLocationProviderClient` |
| **Route Optimization** | On-device Haversine + Nearest Neighbor + 2-opt (`RouteOptimizer`) |
| **External Intents** | Waze, Google Maps, WhatsApp (`wa.me`), Android Dialer, `ACTION_SEND` |

### Project Structure

```text
app/src/main/
├── AndroidManifest.xml
├── java/com/fmz/droproute/
│   ├── DropRouteApp.kt                     # @HiltAndroidApp
│   ├── MainActivity.kt                     # Single-Activity + ACTION_SEND receiver
│   ├── data/
│   │   ├── geocoding/GeocoderService.kt    # Embedded coords -> Android Geocoder -> Nominatim
│   │   ├── local/                          # StopEntity, DeliveryStatus, Converters, StopDao, DropRouteDatabase
│   │   ├── location/LocationProvider.kt    # FusedLocationProviderClient wrapper
│   │   ├── preferences/                    # DataStore preferences (Waze/Maps, Return to start)
│   │   └── repository/                     # StopRepository & StopRepositoryImpl
│   ├── di/                                 # DatabaseModule, AppModule
│   ├── domain/
│   │   ├── optimizer/RouteOptimizer.kt     # Haversine + Nearest Neighbor + 2-opt
│   │   └── parser/MalaysianLabelParser.kt  # Malaysian shipping label regex/heuristic parser
│   ├── ui/
│   │   ├── active/                         # ActiveDeliveryScreen & ActiveDeliveryViewModel
│   │   ├── components/AddEditStopSheet.kt  # Shared Add/Paste/Edit/Confirm bottom sheet
│   │   ├── home/                           # HomeScreen & HomeViewModel
│   │   ├── navigation/DropRouteNavGraph.kt # 3-screen NavHost
│   │   ├── scanner/                        # ScannerScreen & ScannerViewModel
│   │   └── theme/                          # Brand-matched Material 3 Light/Dark theme
│   └── util/IntentUtils.kt                 # Waze, Google Maps, WhatsApp & Dialer intents
└── res/
    ├── drawable/                           # Adaptive icon layers (background, foreground, monochrome)
    └── mipmap-anydpi-v26/                  # Adaptive launcher icon configs
```

---

## Getting Started

### Prerequisites
- **Android Studio** (latest stable with AGP 9.x support)
- **JDK 17+**
- **Android SDK** (API 26+ device/emulator; compiled against SDK 37.1)

### Build & Run Tests

```bash
# Clone the repository
git clone https://github.com/mfaizalzain/DropRoute.git
cd DropRoute

# Run unit tests (MalaysianLabelParser, RouteOptimizer, IntentUtils)
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

---

## Contributing

Contributions, bug reports, and Malaysian shipping label parsing improvements (e.g., new courier label formats or address edge cases) are very welcome!

1. Fork the repository
2. Create a feature branch (`git checkout -b feat/your-feature`)
3. Add unit tests where applicable (`./gradlew :app:testDebugUnitTest`)
4. Open a Pull Request

---

## License

This project is open source and licensed under the [MIT License](LICENSE).
