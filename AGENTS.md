# HoloAR Agent Operating Rules

## CRITICAL: Zero Local Builds or Tests — Git Workflow Only

1. **FORBIDDEN LOCALLY:** Never execute `./gradlew`, `gradle`, `javac`, `kotlinc`, `java`, `adb`, `emulator`, `sdkmanager`, or any local build, compilation, lint, or test command on this workstation.
2. **NO LOCAL TOOLCHAIN INSTALLS:** Never download or install Android SDK, JDK, or Gradle locally.
3. **CLOUD-ONLY VERIFICATION:** All compilation, Android Lint, JUnit unit tests, and APK packaging happen exclusively on GitHub Actions (`.github/workflows/android-ci.yml`).
4. **WORKFLOW:** Edit source files -> perform meticulous static verification (imports, Compose/Material3/SceneView 4.x/Filament/ARCore signatures, XML resources, version catalog alignment) -> `git commit` -> `git push origin main`.
5. **ARTIFACT OUTPUT:** Download the compiled debug APK (`HoloAR-debug-apk`) from the GitHub Actions run summary.
