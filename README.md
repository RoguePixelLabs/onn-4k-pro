# Onn 4K Pro

OnTV is a custom Android TV home screen with Live TV, a Cinema browser, a guide companion, and a Windows setup utility. Live channels use LibVLC with automatic reconnection. Other playback surfaces, including trailers, can use Media3.

This source snapshot excludes device profiles, subscriptions, signing material, private artwork, and compiled packages. Supply your own services and use content you have permission to access. Game streaming uses generic cards until configured.

## Build on Windows

Use PowerShell, JDK 17, Python 3, curl.exe, Android SDK platform 35, Android build tools, the standalone R8 8.11.18 JAR, and the LibVLC Android 3.7.7 AAR. Put java, javac and python on PATH. From the repository root, replace the example dependency paths with your own.

```powershell
python tools/media3.py
./build.ps1 -AndroidJar ./deps/android.jar -Aapt2 ./deps/aapt2.exe -R8Jar ./deps/r8.jar -LibVlcAar ./deps/libvlc.aar
```

The first command downloads dependencies from Google Maven and Maven Central. The build applies the included AWindow change to LibVLC. See [the library license](third-party/libvlc/COPYING.LIB).

## Package and test

1. Align the unsigned APKs under `build` with zipalign. Sign all three with the same private key using apksigner and verify their signatures. The guide companion requires matching signatures. Keep your key outside the checkout. A different key cannot update an existing installation in place.
2. Place the signed files in `bundle/apps` as `OnTV.apk` (live-tv), `Cinema.apk` (cinema), and `Catalog.apk` (catalog).
3. With .NET Framework 4.x and WPF installed on 64-bit Windows, run `./windows/build.ps1` from the root. This embeds the package hashes. Run `./bundle/OnnSetup.exe --self-test` from the root and check for exit code 0. Rebuild the utility whenever the APKs change.
4. For setup, use a trusted local network and an authorized ADB connection on port 5555. The utility targets the Onn 4K Pro (jarvis2). Configure labels and accounts on the PC and follow the pairing prompts. The guide requires a VPN connection. Disable debugging when finished.

## Playback tests

```powershell
$j = 'live-tv/src/local/pitv'
javac -encoding UTF-8 -d build "$j/TsAudioRepair.java" "$j/LiveReconnect.java" "$j/LiveFixWindow.java" "$j/PlaybackHealthPolicy.java" tests/ReconnectTest.java tests/LiveFixTest.java tests/PlaybackTest.java
foreach ($name in 'LiveFixTest','PlaybackTest','ReconnectTest') { java -ea -cp build local.pitv.$name }
```

Keep personal configuration, saved profiles, screenshots, logs, and release bundles out of Git. Third-party components retain their respective licenses.

