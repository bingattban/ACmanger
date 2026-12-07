# ACmanger — نجم واي فاي

Android Kotlin starter project imported from the supplied archive. The package ID remains `com.najimwifi.app`. The app currently contains a basic activity and layout, not a complete Wi-Fi or accounting system.

## Build

Requires JDK 21 and Android SDK 36. The included Gradle wrapper is 9.6.1; AGP is 9.3.1.

```sh
./gradlew :app:lintDebug :app:testDebugUnitTest
./gradlew :app:assembleDebug :app:assembleRelease
```

The original archive has no unit or instrumented test sources. A successful build is not evidence of complete application functionality.

## Signing

The supplied private keystore and release.properties were excluded. For local release signing, copy release.properties.example to release.properties and provide your own key path and credentials locally. Both the key and real properties must remain outside Git. Until a key is configured, the release APK is unsigned. Debug is signed with the standard development key.

GitHub Actions validates source and runs lint/unit-test tasks before building APKs. Owner signing is deferred until the owner configures encrypted GitHub Actions secrets.
