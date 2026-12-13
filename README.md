# CHESS TITAN AI — Android + Stockfish (v0.4)

Native Android Studio project using Kotlin, Jetpack Compose, and the Stockfish UCI chess engine.

## Engine integration

- Stockfish 19 is compiled for Android `arm64-v8a` and packaged as a standalone executable in the app's `jniLibs` directory. Android extracts it into the app's native library directory for execution.
- The app launches Stockfish locally on the phone and communicates with it using UCI.
- The Analyze Position button requests the engine's best move, evaluation, and principal variation.
- The recommended move is drawn on the board as a red arrow.
- Analyze Move compares a selected from/to move with Stockfish's best line and estimates the evaluation loss.
- Move ratings compare the played move with Stockfish analysis before and after it, including mate-score handling.
- “Brilliant candidate” requires a non-pawn piece sacrifice, an immediate capture in Stockfish’s principal variation, and an evaluation drop of no more than 0.30 pawns. This is a transparent engine-assisted heuristic, not an exact reproduction of Chess.com’s proprietary rating rules.
- Search depth is adjustable. The app uses two engine threads and a 128 MB hash by default.

## Build the APK with GitHub Actions (easiest)

1. Upload the contents of this project to a GitHub repository.
2. Open the repository's **Actions** tab.
3. Run **Build CHESS TITAN AI APK** (or push to `main`).
4. The workflow checks out the official Stockfish 19 source at tag `sf_19`, builds its Android ARM64 executable with the Android NDK, packages it into the app, and builds the APK.
5. Download the `CHESS-TITAN-AI-Stockfish-debug-apk` artifact from the completed workflow run.

The Stockfish executable is generated during the workflow rather than committed as a binary in this ZIP. This keeps the project archive smaller and makes the build reproducible from the corresponding source. The app launches that packaged executable locally through the UCI protocol; it does not rely on a cloud chess service.

## Build locally in Android Studio

1. Install Android Studio and Android SDK.
2. Install Android NDK `28.2.13676358` from SDK Manager.
3. Set `ANDROID_HOME` to your Android SDK directory.
4. From the project root, run `scripts/build-stockfish.sh` in a terminal. It checks out the official Stockfish source if needed, builds the ARM64 engine, and packages it into `app/src/main/jniLibs/arm64-v8a/`.
5. Open/sync the project and build `app` → `assembleDebug`.

The generated engine binary targets ARM64 devices and the app's minimum Android version is API 29. Your Android 16 phone meets that requirement.

## Engine notes

Stockfish is a strong open-source chess engine. Analysis strength depends on depth, available CPU time, and phone hardware. Deep searches can use significant battery and make the phone warm. Start around depth 14–18 on a phone and increase only when needed.

The current prototype analyzes FEN positions and manually selected candidate moves. It is not yet a complete game interface with automatic legal-move handling, PGN import, or automatic classification of every move in a full game. Brilliant labels are candidates based on the explicit heuristic above; they are not guaranteed to match Chess.com or human annotations. The APK has not been built or device-tested in this environment; use the GitHub Actions workflow to compile and package Stockfish.

## Stockfish license and source

Stockfish is distributed under GNU GPL v3. The build workflow copies Stockfish's `Copying.txt` license into the app assets. Corresponding source: https://github.com/official-stockfish/Stockfish/tree/sf_19

Stockfish is developed by the Stockfish team; CHESS TITAN AI is a separate application that communicates with it through the UCI process interface.
