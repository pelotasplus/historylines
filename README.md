# Historyline 1914-1918 - Compose Multiplatform Remake

This project brings *Historyline 1914-1918* (Blue Byte, 1992) to modern platforms: the turn-based
strategy game of the First World War, on hexes, for two sides on one split screen. It is rebuilt in
Kotlin from the German DOS version and checked against it, pixel by pixel.

**It cannot be played yet.** This is stage 3 of 8: it starts as the original does, with the logo, the title
and the main menu. START shows what was chosen instead of a battle. The rules and the computer player are
there and tested, but nothing shows them yet.

## What works

- Your own copy of the game is read, checked and, in the browser, kept. Nothing needs converting first
- All pictures, animations, maps, tables, fonts, music data and samples are decoded
- The film of the logo, the title and the whole main menu: codes, settings, the question for the country.
  They were compared with recordings of the original, picture by picture and in the order of the sounds
- The rules: moving, fighting, buildings, depots, trenches, the end of a turn. And the computer player.
  They were compared with recorded battles of the original, and over whole battles on all 72 maps, phase by
  phase, with the Python model of the reverse engineering
- The 320x200 screen, scaled as large as the window allows

Only what the original has will be in it: its screen, its rules, its controls.

No sound yet. The list of the best and the saved games are empty until battles can be won and saved (stage 5).

## Controls of the menu

| | |
|---|---|
| Choose | Up, Down; for player 2: D or F, C; or the mouse |
| Fire | Space, Enter; for player 2: Ctrl, Alt; or the left button |
| Back | Esc or the right button |
| Country | Left, Right |

The mouse pointer is the game's own and jumps to what the keys choose, as in the original.

### Bugs of the original, kept

- After a code was opened with Space, fire has to be pressed twice
- Fire with the pointer beside all items goes back
- Left or Right pressed in the menu changes the country as soon as the question for it comes up

### Different from the original

- An eleventh depot is not finished. The original writes it over the first factory
- Where the original reads or writes in the memory before or behind the map, nothing happens

## Platforms

| Platform | Status |
|----------|--------|
| Desktop (JVM) | Titles and menu |
| Web (Wasm) | Titles and menu, not deployed |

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

- `sharedLogic` - reading the game's files, the game as a `Machine` that takes inputs and gives
  pictures and sounds, one screen retrace at a time. `rules` is what the sides may do and what comes of it,
  `computer` the player that gives orders for one side. No Compose
- `sharedUI` - the Compose screens
- `desktopApp`, `webApp` - start-up, storage and finding the player's files

### Tests

```bash
./check.sh
```

It runs all tests and fails if one was skipped, or if the web build holds a file that is not its own. Tests that need the original skip without it.
`local.properties` says where it is:

```properties
# default: ../History Lines 1914 To 1918 (1992)(Blue Byte)
historyline.game.dir=...
# recordings of the original; default: ../captures
historyline.captures.dir=...
```

With everything in place, each decoded file must have the hash that the Python tools of the reverse
engineering give for it, and titles and menu must do what the original did in the recordings.

## Credits

- **[Spice86](https://github.com/OpenRakis/Spice86)** - a PC emulator built for reverse engineering,
  which ran the DOS game while it was taken apart and recorded what this one is checked against.

And, of course, **Blue Byte**, who made the game in 1992.

## Legal

This is a fan project for educational purposes. The game's own data is not part of it, not even in
the tests; see [Getting the game data](#getting-the-game-data).

*Historyline 1914-1918* belongs to its owners; this project is not affiliated with or endorsed by
any of them.
