# Podcasts

A small Material 3 Expressive podcast player for Android that plays **local audio files**. No feeds, no accounts, no network.

- Pick one or more folders. Every folder that holds audio files becomes a show, and each file an episode.
- Artwork comes from `cover.jpg` / `folder.jpg` (or any image) in the folder, or from the art embedded in the files.
- Remembers your place in every episode, marks finished ones as played, and carries on to the next unfinished episode.
- Back 10 s, forward 30 s, playback speed, sleep timer (minutes or end of episode).
- Plays in the background with lock-screen and notification controls, and supports Bluetooth/system "resume".
- Dynamic colour from your wallpaper.

## Install

Every push to `main` builds a signed APK and publishes it as a [release](../../releases).

On the phone: open the latest release in the browser (signed in to GitHub), download `podcasts-*.apk`, and open it. Allow "install unknown apps" for your browser when asked. Updates install over the top because every build is signed with the same key.

To get updates automatically, use [Obtainium](https://github.com/ImranR98/Obtainium) with a GitHub personal access token (the repo is private).

## Build locally

Needs JDK 17+ and the Android SDK (compileSdk 37).

```sh
./gradlew assembleDebug
```
