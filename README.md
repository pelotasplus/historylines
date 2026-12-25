# Historyline 1914-1918 - Compose Multiplatform Remake

This project brings *Historyline 1914-1918* (Blue Byte, 1992) to modern platforms: the turn-based
strategy game of the First World War, on hexes, for two sides on one split screen. It is rebuilt in
Kotlin from the German DOS version and checked against it, pixel by pixel.

**It cannot be played yet.** This is stage 1 of 8: it reads all files of the original and shows two
pictures made from them, the title and the screen of the first battle. A key or a click changes from one to
the other.

## What works

- Your own copy of the game is read, checked and, in the browser, kept. Nothing needs converting first
- All pictures, animations, maps, tables, fonts, music data and samples are decoded
- The 320x200 screen, scaled as large as the window allows

Only what the original has will be in it: its screen, its rules, its controls.

## Platforms

| Platform | Status |
|----------|--------|
| Desktop (JVM) | Title and first battle screen |
| Web (Wasm) | Title and first battle screen, not deployed |

## Getting the game data

The game itself is not part of this project. You need the folder of your own copy, the German DOS
release, with `hl.exe` and the files that belong to it. The app asks for the folder. It never writes
into it, and the web build sends nothing anywhere.

| Platform | What is kept |
|----------|--------------|
| Desktop | The folder's path, in `~/.historyline/game-folder.txt` |
| Web | The files, in the browser's IndexedDB, until "Forget the game's files" |

For development, copy the files into `game-data/`, which git ignores: the desktop app and the
development server then start without asking.

## Quick Start

```bash
# Run desktop application
./gradlew :desktopApp:run
./gradlew :desktopApp:run --args="--data-dir '/path/to/the game'"

# Run the web build
./gradlew :webApp:wasmJsBrowserDevelopmentRun

# Build the web release, without anything of the game
./gradlew :webApp:wasmJsBrowserDistribution
```

### Modules

- `sharedLogic` - reading the game's files, drawing into a 320x200 `Framebuffer`. No Compose
- `sharedUI` - the Compose screens
- `desktopApp`, `webApp` - start-up, storage and finding the player's files

### Tests

```bash
./check.sh
```

It runs all tests and fails if one was skipped. Tests that need the original skip without it.
`local.properties` says where it is:

```properties
# default: ../History Lines 1914 To 1918 (1992)(Blue Byte)
historyline.game.dir=...
# recordings of the original; default: ../captures
historyline.captures.dir=...
```

With everything in place, each decoded file must have the hash that the Python tools of the reverse
engineering give for it, and the two pictures must be the recorded ones. Left out of the comparison:
the cursors and the message bars, which come with later stages.

## Credits

- **[Spice86](https://github.com/OpenRakis/Spice86)** - a PC emulator built for reverse engineering,
  which ran the DOS game while it was taken apart and recorded what this one is checked against.

And, of course, **Blue Byte**, who made the game in 1992.

## Legal

This is a fan project for educational purposes. The game's own data is not part of it, not even in
the tests; see [Getting the game data](#getting-the-game-data).

*Historyline 1914-1918* belongs to its owners; this project is not affiliated with or endorsed by
any of them.
