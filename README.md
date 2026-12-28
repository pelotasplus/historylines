# Historyline 1914-1918 - Compose Multiplatform Remake

This project brings *Historyline 1914-1918* (Blue Byte, 1992) to modern platforms: the turn-based
strategy game of the First World War, on hexes, for two sides on one split screen. It is rebuilt in
Kotlin from the German DOS version and checked against it, pixel by pixel.

**The whole game can be played**, from the intro through both campaigns to the extro, against the computer or by two
players at one keyboard, and saved, with the animated sequences of the fights, music and sound.

## What works

- Your own copy of the game is read, checked and, in the browser, kept. Nothing needs converting first
- All pictures, animations, maps, tables, fonts, music data and samples are decoded
- The film of the logo, the title and the whole main menu: codes, settings, the question for the country.
  They were compared with recordings of the original, picture by picture and in the order of the sounds
- The rules: moving, fighting, buildings, depots, trenches, the end of a turn. And the computer player.
  They were compared with recorded battles of the original, and over whole battles on all 72 maps, phase by
  phase, with the Python model of the reverse engineering
- The battle: both windows, buildings, transports, overview, information, the fights at the end of a turn. It
  was compared frame by frame with recorded battles of the original, played with the same keys
- What lies between the battles: the scenes, the orders for a good score, the newspapers, the new units, the
  list of the best and the next level. It was compared page by page with recordings of the original
- The sequences of the fights. Every page was compared with the original in recorded fights, and for all kinds of
  units with the Python model
- Music and sound, as on a PC with both an AdLib and a Sound Blaster: the original's driver and mixer, which make
  the same writes to the chip and the same bytes for the card as in 23 recordings of the original, and the chip
  itself, equal to Nuked OPL3 sample by sample
- The intro and the extro, with their films, texts and music. They were compared page by page with recordings of the
  original, with and without Esc
- Saved games, which the DOS game can load, and the other way round
- The 320x200 screen, scaled as large as the window allows
- The texts in German, as they are in the game, or in English

Apart from the language and a mouse that points and clicks, off until you switch it on, only what the original has will
be in it: its screen, its rules, its controls.

## German and English

"Debug" in the upper right corner opens a menu that switches the language at any time. The main menu changes as soon as
"Debug" is closed, everything else when it is drawn next: a message, a newspaper or a text of the intro that is already
there stays as it is. The game stands still while the menu is open. The next start begins in the language chosen last.
"Keyboard shortcuts" in the same menu lists the keys.

- German is the reference: every comparison with the original is made in it, and it is the language of the first start
- Rules, saved games and lists are the same in both languages. A name typed or saved stays as it is
- Words that are painted into pictures stay German: the heads of some newspapers, names on the map of Europe, signs
- The English texts are a translation made for this project from the German ones, and not those of the English version
  that Blue Byte sold. The files of the German release are needed for both

## The intro and the extro

The game begins with the intro and, after the last level of a campaign, ends with the extro. Only Esc does anything in
them. It ends the whole show, but while a book, the murder or the map of Europe moves only that film, so it may have to
be pressed twice. While a picture fades or moves it is not heard; hold it, then it is. A key held or pressed there does
nothing in the menu.

## Controls of the menu

| | |
|---|---|
| Choose | Up, Down; for player 2: D or F, C; or the mouse |
| Fire | Space, Enter; for player 2: Ctrl, Alt; or the left button |
| Back | Esc or the right button |
| Country | Left, Right |

The mouse pointer is the game's own and jumps to what the keys choose, as in the original.

## Controls of a battle

| | Player 1 | Player 2 |
|---|---|---|
| Move the cursor | Arrows | D or F up, C down, X left, V right |
| Fire | Space, Enter | Ctrl, Alt |

Germany is on the left, France on the right. With one player it is always the keys of player 1, for France too.
The mouse moves the cursor of the player chosen in the menu, its left button fires.

Hold fire and signs appear around the cursor for what is possible there. Press a direction, then let fire go:

| | |
|---|---|
| Up | Move the unit, or attack with it, as the phase says |
| Down | Information about the unit |
| Left | Into the building or transport; on empty ground: end your phase |
| Right | Overview |

In a building or transport the directions go through its places, and fire shows other signs:

| | |
|---|---|
| Up | Take the unit out, in the moving phase |
| Down | Repair it, in the attacking phase |
| Left | Choose what to build here: an empty place of a factory, in the attacking phase |
| Right | Leave |

To let go of a chosen unit, press fire twice quickly on a hex it cannot reach.

One side moves while the other attacks. When both have ended their phase, F1 ends the turn.

| | |
|---|---|
| F1 | End of the turn |
| D, then a digit | Save the game when both sides have ended their phase; Esc gives up |
| F2, F3 | Music, effects on or off. Fights and scenes keep their sounds |
| F4 | Two numbers of the headquarters' radio |
| F5, F6 | Joystick 1, 2 on or off; there are none here |
| F7, F8 | Mouse on or off, its speed |
| F9 | Sequences of the fights: all steps, every second step, none; then all steps again |
| Esc, then Y | Back to the menu; fire says no |

The menu also turns the sequences on or off for the next battle. Any key ends a sequence, but not the mouse; a key
still held from the board ends it at once. The losses are the same.

### Point and click

"Mouse: as in 1992" in the Debug menu switches to "Mouse: point and click", at any time, and the choice is kept. Then the
game's hand is shown in a battle and gives the orders:

| | |
|---|---|
| Click a unit | Marks where it can go or, in the attacking phase, what it can hit |
| Click a marked hex | Attacks, or shows the way; click it again and the unit goes |
| Click a building | Enters it. There a click takes a unit out or repairs it, an empty place of a factory opens the list to build |
| Click twice in the list | Builds that unit |
| Right click | Gives a choice up, leaves a building; else a ring of signs for overview, information, enter and end of the phase |
| Hand at the edge | Scrolls the map, at the middle line too |
| Both phases have ended | A click goes on like F1, a right click takes the end back |

Each click counts in the half where it is made, so two players can share the mouse. The keys work as before; saving, Esc
and the function keys are theirs alone, and F7 and F8 do nothing.

In a newspaper, holding Space stops the text and Esc goes on to what follows. No key ends a scene.

The browser build keeps Ctrl or Alt with C, D, F, V and X from the browser, as player 2 holds fire and presses a
direction. All other combinations stay the browser's.

### Sound

The game starts at once. A browser lets the sound start with the first key or click; without the keyboard the
game stands still, and so does its sound. If there is no sound device, the game is silent.

### Saved games

There are ten, `00.DAT` to `09.DAT`. Load them in the menu under EXTRAS. The lists of the best are `00.HI` to
`71.HI`, one for each level. The desktop app keeps both in `~/.historyline`, the web build in the browser.

They are the files of the DOS game. To exchange them, put the `.DAT` files beside its `HL.EXE` and the `.HI`
files into its folder `MAP`, or take them from there.

### Bugs of the original, kept

- After a code was opened with Space, fire has to be pressed twice
- Fire with the pointer beside all items goes back
- Left or Right pressed in the menu changes the country as soon as the question for it comes up
- The board of a fight stays in the attacker's half until the turn is over
- The frame around a long gun or a ship is drawn in the left half, whichever side chose it
- The signs of player 1 also decide how a hex is drawn again in the half of player 2
- When two depots are taken in the turn of a shown fight, the picture goes dark and comes back before the second
- After a lost battle the newspapers are those of the level before; on the first level there are none
- When an effect ends, a note of the music that ended meanwhile may be heard again
- A sample that ends may be followed by a scrap of what was played before it
- What is said after saving is seen on the left for a moment only
- Esc ends only the film in the books, the murder and the map of Europe of the intro and extro, and only the pause where
  their texts pause; everywhere else it ends the whole show

### Different from the original

- A sequence always takes about 12 seconds, or half of that with every second step: the pace measured in the
  emulator. On a PC of 1992 it depended on the processor and on how much moved in the picture
- How loud music and samples are against each other was a matter of the sound card. Here the loudest of both are
  equally loud
- The texts of the intro and extro move at the pace measured in the emulator, like the sequences. On a PC of 1992 it
  depended on how fast it drew. Files are read at once, so the intro is about a quarter of a minute shorter
- The music keeps its tempo. On a PC it lost a little time whenever the program was busy
- A best list that cannot be stored, in a private window for example, is shown but lost without a message
- A saved game that is damaged is not loaded. The original looks at two bytes only
- A saved game brings the computer's plans and the ground of its own level. The original takes those of the level
  chosen in the menu
- An eleventh depot is not finished. The original writes it over the first factory
- Where the original reads or writes in the memory before or behind the map, nothing happens
- Only the letter Y ends a battle after Esc. The original asks for the key at its place on a German keyboard
- A pointer that has reached the edge of the picture goes on moving the cursor of a battle, until a direction key is
  pressed. A mouse of 1992 had no edge
- If the window loses the keyboard while fire is held, nothing is ordered

## Platforms

| Platform | Status |
|----------|--------|
| Desktop (JVM) | Complete; tried on macOS only |
| Web (Wasm) | Complete, published behind a password; tried in Chrome. Needs a browser with WebAssembly GC, else the page stays black |

## Getting the game data

The game itself is not part of this project. You need the folder of your own copy, the German DOS
release, with `hl.exe` and the files that belong to it. The app asks for the folder. It never writes
into it, and the web build sends nothing anywhere.

| Platform | What is kept |
|----------|--------------|
| Desktop | The folder's path, in `~/.historyline/game-folder.txt`; the language in `language.txt`, saved games and lists beside it |
| Web | The files, in the browser's IndexedDB; saved games, lists and the language stay with them |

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

### Packages

```bash
# A package for the system it is built on: .dmg, .msi or .deb, in desktopApp/build/compose/binaries
./gradlew :desktopApp:packageDistributionForCurrentOS
```

Each has its own Java and needs nothing else, and each has to be built on its own system. Only the one for macOS has been
built and tried. They are not signed: after the first try to open such an app, macOS asks for "Open Anyway" under
Privacy & Security in the settings. `desktopApp/icons/make.sh` makes the icons from the drawing beside it.

### Publishing the web build

`npx wrangler deploy` builds the release and puts it on Cloudflare under historylines.pelotasplus.dev, as `wrangler.toml`
says. `webApp/site/password.js` lets nobody in without the password, which is the secret `SITE_PASSWORD`; the user name
does not matter. Run `check.sh` before. For the English texts see [Legal](#legal).

For another server, the release is the folder `webApp/build/dist/wasmJs/productionExecutable`; put all its files
into any folder of a web server, for all addresses in them are relative. The server must

- send `.wasm` files as `application/wasm`
- use HTTPS, except on the same machine
- compress what it sends, if it can: the `.wasm` files get much smaller

`check-build.sh` makes sure that the build and the jars hold none of the game's files as they were shipped, no kind of
file that is not their own and no path of the machine that built them. It does not know a file of the game that was
unpacked or changed. `check.sh` runs it.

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
engineering give for it, and titles, menu, battles and sound must do what the original did in the recordings.

## Credits

- **[Spice86](https://github.com/OpenRakis/Spice86)** - a PC emulator built for reverse engineering,
  which ran the DOS game while it was taken apart and recorded what this one is checked against.

- **[Nuked OPL3](https://github.com/nukeykt/Nuked-OPL3)** - the emulator of the AdLib's chip that this one's own
  is measured by. The chip's code comes from the remake of *Ugh!* by the same author.

And, of course, **Blue Byte**, who made the game in 1992.

## Legal

This is a fan project for educational purposes. The game's own data is not part of it, not even in
the tests; see [Getting the game data](#getting-the-game-data).

*Historyline 1914-1918* belongs to its owners; this project is not affiliated with or endorsed by
any of them.

The English texts are a translation of the game's own. The rights to them have to be settled before a build that
holds them is open to everyone.
