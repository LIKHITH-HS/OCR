# Satyadarshini (Fresh App)

Modern Android app scaffold with Jetpack Compose, Material 3, Android 12+ Splash, and 3-step onboarding, ready to add overlay + backend verification features.

## Tech
- Kotlin 1.9.x, JDK 21 toolchain
- AGP 8.5, Compose, Material 3
- Navigation Compose

## Structure
- `app/src/main/java/com/satyadarshini/app/MainActivity.kt` — entry, splash setup, navigation bootstrap
- `ui/onboarding/OnboardingScreen.kt` — reusable onboarding screen (3 steps configured in `AppNavHost`)
- `ui/home/HomeScreen.kt` — empty home scaffold
- `ui/navigation/AppNavHost.kt` — routes and graph
- `ui/theme/*` — theme, colors, typography, shapes

## Run
1. Open `Satyadarshini/` in Android Studio (Giraffe+ recommended)
2. Use JDK 21 (Gradle toolchain is configured)
3. Sync Gradle, then Run on a device/emulator

## Next milestones
- Overlay permission flow (SYSTEM_ALERT_WINDOW) and accessibility setup screen
- Foreground overlay service stub (Compose-based floating UI later)
- Backend base URL config + Retrofit client (reuse from backend repo as needed)
- Hook overlay action -> screenshot/OCR -> verification endpoints


Satyadarshini/
├── app/
│   ├── build.gradle.kts (AGP 8.5, Kotlin 1.9, JDK 21, Compose)
│   ├── src/main/
│   │   ├── AndroidManifest.xml (Basic app config, gallery icon)
│   │   ├── java/com/satyadarshini/app/
│   │   │   ├── MainActivity.kt (Splash + Navigation setup)
│   │   │   └── ui/
│   │   │       ├── theme/ (Color.kt, Theme.kt, Typography.kt, Shape.kt)
│   │   │       ├── navigation/ (AppNavHost.kt, NavRoutes.kt)
│   │   │       ├── onboarding/ (OnboardingScreen.kt - 3 screens)
│   │   │       └── home/ (HomeScreen.kt - empty scaffold)
│   │   └── res/values/ (strings.xml, themes.xml, colors.xml)
├── build.gradle.kts (Project-level config)
├── settings.gradle.kts
├── gradle.properties
└── README.md