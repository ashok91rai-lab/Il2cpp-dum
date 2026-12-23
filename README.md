# IL2CPP Toolkit

Native Android application (Kotlin, Jetpack Compose, Material 3, Android Storage Access Framework, and Rust JNI) with **exactly two primary features** for authorized read-only static Unity IL2CPP metadata inspection:

1. **Metadata Dumper**
   - Independently pick `libil2cpp.so` and `global-metadata.dat` via zero-permission Android SAF.
   - Detects file format signatures, ELF architecture (`ARM64`, `ARMv7`, `x86_64`), wrong-file-in-slot mistakes, metadata magic (`0xFAB11BAF`), and supported versions (`v24`, `v27`, `v29`, `v31`).
   - Generates `dump.cs`, `script.json`, `stringliteral.json`, `il2cpp.h`, `processing_report.json`, and `validation_report.json`.
   - Saves generated outputs directly into a user-selected Android SAF folder (`OpenDocumentTree`), tracks per-file save status, and supports Reopen, Share, Open Folder, and direct Open in Dump Explorer.

2. **Dump Explorer**
   - Opens any previously generated `dump.cs` via streaming `BufferedReader` (never loads huge dump files into one giant heap string).
   - Fast indexed search across classes, methods, fields, and namespaces.
   - Filter chips, namespace filter, sort options, incremental pagination (`60` items per page), structured detail inspection sheet, copy declaration, and export selected items as `.cs` or `.json`.
   - Strictly read-only: no runtime game modification, memory patching, or injection.

## Architecture

- `app/src/main/java/com/example/engine/` — ELF & IL2CPP metadata parsers, export formatters, streaming `DumpExplorerEngine`, SAF `AnalysisRepository`, and JNI bridge (`NativeEngineBridge`).
- `app/src/main/java/com/example/ui/` — `ToolkitViewModel`, Material 3 dark navy theme, `MetadataDumperScreen`, `DumpExplorerScreen`, and minimal shared components/settings dialog.
- `rust_engine/il2cpp_toolkit_engine/` — Zero-unsafe, bounds-checked Rust crate (`elf`, `metadata`, `validation`, `export`, `error`, optional `jni_bridge`).
- `.github/workflows/android-build.yml` — Automated JDK 21 + Android SDK/NDK + Rust cross-compilation (`arm64-v8a`, `armeabi-v7a`, `x86_64`) + Rust & Robolectric tests + Debug/optional Release APK + SHA-256 checksum + artifact upload.

## Building & Verifying Locally / in CI

```bash
# Rust host unit tests (requires Rust toolchain)
cd rust_engine/il2cpp_toolkit_engine && cargo test --no-default-features

# Android JVM unit & Robolectric UI tests
./gradlew :app:testDebugUnitTest

# Debug APK
./gradlew :app:assembleDebug
sha256sum app/build/outputs/apk/debug/app-debug.apk
```

## Installation

1. Download `app-debug.apk` and `app-debug.apk.sha256` from the GitHub Actions run artifacts (or from `app/build/outputs/apk/debug/`).
2. Verify checksum: `sha256sum -c app-debug.apk.sha256`.
3. Enable installation from unknown sources on Android (API 24+) and install the APK.

## Honest Technical Notes

- **Rust + NDK compilation**: Cloud environments without `rustc`/`cargo`/Android NDK cannot cross-compile `.so` binaries locally; the app automatically falls back to the pure-Kotlin safe parser and reports the active backend honestly in Settings and reports. Push to GitHub to run `.github/workflows/android-build.yml` for full native `.so` bundling.
- **Unresolved addresses**: Stripped release `libil2cpp.so` binaries omit per-method symbols. Missing RVAs, VAs, file offsets, and field offsets are reported as `<unavailable>` rather than fabricated.
- **DummyDLL**: Not emitted because valid ECMA-335 .NET PE assemblies require a dedicated .NET emitter.
- **Private GitHub repository**: Connect this project via the AI Studio GitHub panel to create/push to a private `IL2CPP-Toolkit` repository.
