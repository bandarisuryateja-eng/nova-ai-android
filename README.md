# NOVA AI — Stage 1

Native Android foundation for an offline-first AI assistant.

## Included in Stage 1
- Kotlin + Jetpack Compose app shell
- Bottom navigation: Chat, Agents, Plugins, Workspace, Activity
- Chat composer and local in-memory UI interaction
- Room/SQLite schema for conversations and messages
- Local-first product structure and architecture boundaries

## Not yet implemented
This is deliberately a Stage 1 foundation. It does **not** yet include:
- a downloadable LLM or llama.cpp JNI runtime
- actual model inference or tool calling
- Whisper/Piper voice models
- executable plugin installation
- a secure code-execution sandbox
- autonomous background agent execution

The chat screen currently stores messages in app state only. Room entities and DAO are provided as the persistence foundation.

## Requirements
- Android Studio (recent stable release)
- JDK 17
- Android SDK Platform 35
- Android Gradle Plugin 8.7.3 / Gradle 8.9 compatible environment
- Android device or emulator running Android 8.0 (API 26) or newer

## Build locally
1. Open this repository in Android Studio.
2. Allow Gradle sync and install requested Android SDK components.
3. Connect an Android device with USB debugging enabled, or select an emulator.
4. Choose **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. The debug APK is normally at `app/build/outputs/apk/debug/app-debug.apk`.

## Build APK with GitHub Actions
1. Open the **Actions** tab.
2. Select **Build NOVA AI APK** (or wait for the push-triggered build).
3. Open the completed run and download the `nova-ai-debug-apk` artifact.
4. Extract the artifact ZIP and install `app-debug.apk`. Android may ask you to allow installation from that source.

The workflow builds a debug APK for testing, not a signed production release. Do not publish secrets in this repository.

## Package
`com.novaai.mobile`

## Architecture
- `ui/`: Compose screens and navigation
- `data/`: Room database, entities and DAO
- `core/`: reserved for model and agent orchestration layers
