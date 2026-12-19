<p align="center">
  <img src="docs/img/cbreader/logo.png" width="160" alt="CBReader logo">
</p>

# CBReader

A free and open source comic book reader for Android. It opens **CBZ, CBR, CB7, CBT and PDF**
files, has no ads and collects no data. It uses the network only to check for its own updates.

CBReader is a fork of [Seeneva](https://github.com/Seeneva/seeneva-reader-android) by
Sergei Solodovnikov. It keeps Seeneva's smart speech balloon zooming, OCR and text-to-speech,
updates the old native libraries and adds library and reading features.

<p align="center">
  <img src="docs/img/cbreader/settings.png" width="300" alt="Settings screen">
</p>

## What is new compared to Seeneva

**Reading**

- Page fit modes: whole page, fit width, fit height.
- Two pages side by side in landscape.
- A Settings tab for reading and library options. The About screen moved into it.
- A dark colour theme.

**Updates**

- The app looks for a new version in the [releases](https://github.com/cyberhirsch/CBReader/releases)
  of this repository at start, at most once a day. You can turn it off in the settings.
- An update is downloaded only from the releases of this repository, and Android installs it
  only if it is signed with the same key as the installed app.

**Library**

- Sort by publication date or by series.
- Group comic books by series or by publication year, with a title for each group.
- Series and date come from `ComicInfo.xml` if the file has it. Otherwise they are read from the
  file name, e.g. `Heavy_Metal-1977-11-01X08-November` becomes series "Heavy Metal", November 1977.

**Security and maintenance**

- libarchive updated from 3.5.1 to 3.8.11. The old version had known memory corruption bugs in its
  RAR reader.
- An archive entry larger than 256 MiB is rejected, and images are limited to 20,000 px per side,
  so a crafted file can't exhaust the memory.
- Rust toolchain updated from 1.52.1 to 1.100.1, Android NDK from r21 to r27.
- `lopdf`, `quick-xml`, `image` and all other Rust dependencies updated.
- Minimal Android version is now 5.0 (API 21). The new NDK requires it.

## Features inherited from Seeneva

- Smart speech balloon zooming, powered by a YOLO based neural network.
- OCR and text-to-speech for speech balloons (English only).
- Left-to-right and right-to-left reading.
- Reading position is saved for every comic book.
- Supports ComicRack metadata (`ComicInfo.xml`).

## Build

The native library builds on Linux only. On Windows use WSL.

You need:

- JDK 17
- Rust 1.100.1 with the Android targets (`rustup` reads the `rust-toolchain` file)
- Android SDK with platform 33, build-tools 33.0.2, NDK `27.1.12297006` and CMake `3.22.1`
- `cmake`, `ninja`, `autoconf`, `automake`, `libtool`, `autopoint`, `libclang`

On Ubuntu:

```sh
sudo apt-get install openjdk-17-jdk-headless cmake ninja-build libclang-dev clang \
    autoconf automake libtool autopoint gettext
```

Clone the repository with its submodule and build a debug APK:

```sh
git clone --recurse-submodules https://github.com/cyberhirsch/CBReader.git
cd CBReader
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew :app:assembleGithubDebug
```

Add `-Pandroid.injected.build.abi=x86_64` to build for one ABI only, e.g. for an emulator.
The first build takes a while because it compiles Tesseract, TensorFlow Lite and libarchive.

## Repository layout

| Folder | Content |
| --- | --- |
| `app`, `logic`, `data`, `common` | The Android app (Kotlin) |
| `native` | The native library (Rust): archives, PDF, images, ML and OCR. It was the `seeneva-lib` submodule in Seeneva |
| `libarchive-sys` | Rust bindings for libarchive, with libarchive itself as a git submodule |

## Privacy

CBReader does not collect or store any personal information. See [PRIVACY.md](PRIVACY.md).

## License

CBReader is free software: you can redistribute it and/or modify it under the terms of the
[GNU General Public License](COPYING) as published by the Free Software Foundation, either
version 3 of the License, or (at your option) any later version.

- CBReader: Copyright © 2026 Seb Hirsch
- Seeneva: Copyright © 2021-2023 Sergei Solodovnikov

Third party code keeps its own license. See [docs/COPYRIGHT](docs/COPYRIGHT) and the
"Third-party libraries" screen in the app.
