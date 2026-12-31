# NOVA AI — Android offline assistant

NOVA AI is an Android-first, local-first assistant. Stage 1 established the app shell. Stage 2 adds the llama.cpp native inference runtime and a first-run model download flow.

## Stage 2 implementation

- llama.cpp native inference built for Android `arm64-v8a`
- JNI bridge based on the official llama.cpp Android example
- Qwen2.5 1.5B Instruct GGUF, Q4_0 (approximately 1.07 GB)
- First-run download to app-specific model storage using Android DownloadManager
- Model loading and token streaming in the chat screen
- Room-backed conversation messages
- 2,048-token context and 256-token generation cap as conservative starting limits

The first model download requires internet access. Once the GGUF file is downloaded and loaded, inference runs locally. The app does not call a cloud inference API for chat.

## Build

The GitHub Actions workflow pins llama.cpp to commit `43f93ee8f1614e5d9b8af3ffa3be8af5c21d8100`, installs Android NDK `29.0.13113456` and CMake `3.31.6`, and builds the arm64 debug APK.

Open **Actions → Build NOVA AI APK**. Download the `nova-ai-debug-apk` artifact from a successful run.

## First launch

1. Open NOVA AI.
2. Tap **Download model**. The download is approximately 1.07 GB; use Wi-Fi and keep sufficient free storage.
3. After the download completes, tap **Load offline model**.
4. Wait for the model to load into memory, then send a chat message.
5. After the model is downloaded, disable network access to verify offline chat.

The model is stored in app-specific external files. Android removes this data if the app is uninstalled. Do not clear app storage if you want to keep the model.

## Device constraints

The initial target is a phone with 8 GB RAM. A 1.5B Q4 model and 2,048-token context are conservative starting settings, not a guarantee of a particular generation speed or thermal behavior. Performance must be measured on the target device. Avoid running other memory-heavy apps during the first model load.

## Current scope and limitations

- The app supports one active model at a time.
- The native runtime currently targets `arm64-v8a`.
- Chat is local after model download; the download itself is online.
- Voice, tool execution, autonomous agents, plugin installation and coding workspace execution are not yet implemented.
- This is a debug APK, not a signed production release.

## Upstream components and model

- llama.cpp Android JNI implementation: https://github.com/ggml-org/llama.cpp (MIT; pinned commit in workflow)
- Qwen2.5-1.5B-Instruct-GGUF: https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF (Apache-2.0 model license)
- Package: `com.novaai.mobile`
