# Polymath

A lightweight, offline-first Android hub (plain Java 8 + Android SDK, no Gradle or external dependencies) built around broad curiosity, analytical study, and ADHD-friendly workflows—with a dark theme and English + Burmese touches.

## Features

- **Explore (`ဗဟုသုတ`)**: Daily curated cards across Astronomy, Geography, History, Buddhism (broad early-sutta + analytical Mahāyāna + scholarly perspectives), Mind & Science, Perfume, and Fitness. Includes an offline synodic lunar phase calculator with Burmese waxing/waning labels, plus optional live online extras (Open-Meteo sky/weather for Yangon or Mandalay, Wikipedia On This Day, NASA APOD, live ISS position & distance, and random Wikipedia Rabbit Hole).
- **Brain**: Quick-capture Inbox & Reading Queue with tags, energy levels, pinning, and an ADHD-friendly **Pick One For Me** selector. Integrated **Focus Timer** (persistent across tabs) with presets, linked tasks, and a 1-tap **Park Distraction** button.
- **Quiz**: Interactive spaced-repetition (SM-2/Leitner) flashcards across all 7 topics plus custom user-created cards and mastery tracking.
- **Fit**: Bodyweight skill progressions across 8 tracks (`push`, `pull`, `squat`, `hinge`, `row`, `dip`, `core`, `handstand`), workout logging with streaks, and a built-in rest timer.
- **Scents**: Perfume shelf manager (`Owned`, `Sample`, `Wishlist`), wear logger, and searchable fragrance family & aroma-note guide that highlights notes present in your shelf.

## Project Layout

```
AndroidManifest.xml
app.properties
res/drawable/ic_launcher.xml
java/com/buddyapps/polymath/
  MainActivity.java
  Theme.java
  Storage.java
  AstronomyMath.java
  ContentLoader.java
  OnlineService.java
  ExploreTab.java
  BrainTab.java
  QuizTab.java
  WorkoutTab.java
  PerfumeTab.java
assets/
  explore_<topic>.json
  quiz_<topic>.json
  workout.json
  perfume_guide.json
```

## Build

Requires OpenJDK 17, `aapt2`, `d8`, `apksigner`, and Android platform `android-36/android.jar` (no Gradle):

```bash
bash build-apk.sh .
```

The signed APK is output to `build/app.apk`.
