# Pocket Change

> A retro pixel-arcade launcher built with **Java 17** and **FXGL 17.3**, featuring fullscreen-ready gameplay, persistent save slots, and faithful arcade mini-game clones.

Pocket Change boots into a dark-indigo pixel-art arcade menu (**PLAY**, **SAVES**, **OPTIONS**, **QUIT**) with animated starfields, live game previews, and a unified `ESC` pause & settings system.

---

## Features

- **Pixel-Art Arcade UI** — Custom `Oxanium-Bold` typography, `menu_bg.png` pixel-art backdrop, drifting starfield, and sharp pixel-bordered menus.
- **Dynamic Fullscreen & Live Resize** — Launches in fullscreen (`1280×720` base, adapts to any monitor resolution) and rescales UI and gameplay viewports on resize.
- **3 Persistent Save Slots** — Local save file at `~/.pocket-change/save.properties` tracking Space Shooter high scores/runs, Pong match tallies, and your shared settings.
- **Unified `ESC` Pause Menu** — Pause any game at any time to **RESUME**, **RESTART**, tweak **OPTIONS**, or return to the **MENU** (Game Selector) with automatic progress saving.
- **Hidden In-Game Cursor** — Mouse cursor hides automatically during active play and returns in menus, pause overlays, and death screens.

---

## Included Games

### 1. Space Shooter
Pilot your starfighter through an endless meteor storm.
- **Gameplay**: 8-directional flight with smooth acceleration and release damping, rapid-fire lasers (`0.23s` cooldown), rotating meteors, 21-frame explosion animations, and a live survival score counter.
- **Audio**: Looping background music (`game_music.wav`) with preloaded `AudioClip` laser and explosion SFX, all scaled by Master Volume.
- **Death Screen**: Displays your run score, best score, new-record banner, and quick **PLAY AGAIN** / **BACK** options.

### 2. Pong
Classic arcade table tennis against a relentless AI paddle.
- **Gameplay**: Right-hand player paddle vs. left-hand AI paddle on a `#002633` court with `#004a63` center line, large background score readout, 4-step drop shadows, and swept horizontal/vertical paddle collisions.
- **Persistence**: Match scores (`Player` vs `CPU`) auto-save to your active save slot on every goal, restart, or exit.

---

## Controls

| Context | Keys | Action |
|---|---|---|
| **Main Menu** | `W`/`S` or `↑`/`↓` | Move selection |
| **Main Menu** | `Enter` / `Space` | Confirm selection |
| **Game Selector** | `W`/`S` or `↑`/`↓` | Switch between Space Shooter & Pong |
| **Game Selector** | `Enter` / `Space` | Launch selected game |
| **Space Shooter** | `W`/`A`/`S`/`D` or `Arrows` | Fly ship |
| **Space Shooter** | `Space` | Fire laser (or retry on Game Over) |
| **Pong** | `W`/`S` or `↑`/`↓` | Move paddle up / down |
| **Global** | `Esc` | Pause game / Close overlay / Back to menu |
| **Global** | `F1` | Open Options |

---

## Shared Settings

All settings are shared across the launcher and every game, and persist automatically:

- **Master Volume (`0–100%`)** — Scales Space Shooter music and sound effects live.
- **Frame Limit (`30 / 60 / 120 FPS`)** — 60 and 120 FPS run unthrottled per-frame `dt` for smooth motion; 30 FPS caps update rate.
- **Graphics (`Low / Medium / High`)** — `Low` reduces menu/space starfields and disables Pong drop shadows for modest hardware.
- **Reduced Motion (`ON / OFF`)** — Disables menu animations, speeds up Space Shooter explosions, and shortens Pong kickoff delays.
- **Fullscreen (`ON / OFF`)** — Toggles fullscreen mode live.

---

## Getting Started

### Prerequisites
- **Java 17** or newer
- Maven Wrapper (`mvnw.cmd` on Windows, `./mvnw` on macOS/Linux)

### Run the Game
```powershell
.\mvnw.cmd compile exec:java
```

### Build & Validate
```powershell
.\mvnw.cmd test
.\mvnw.cmd package
```

---

## Project Structure

```text
src/
├── main/
│   ├── java/game/
│   │   ├── Main.java              # Maven entry point
│   │   ├── PocketChangeApp.java   # FXGL app, menus, Game Selector, ESC pause, resize
│   │   ├── AppSettings.java       # Shared settings model
│   │   ├── SaveManager.java       # 3-slot local persistence (~/.pocket-change/save.properties)
│   │   ├── SpaceShooterGame.java  # Space Shooter implementation
│   │   └── PongGame.java          # Pong implementation
│   └── resources/assets/
│       ├── ui/menu_bg.png         # Pixel-art menu backdrop
│       └── space_shooter/         # Sprites, 21-frame explosion, Oxanium-Bold.ttf, audio
└── test/java/
```
