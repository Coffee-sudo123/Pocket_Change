# Pocket Change

Pocket Change is a small arcade launcher built with Java 17 and FXGL 17.3. Choose a tile from the library and jump into a quick game.

## Included games

- **Coin Flip** – flip a coin and see what luck gives you.
- **Tile Tap** – tap the highlighted tile before the twenty‑second timer runs out.
- **Memory Grid** – reveal and match all eight symbol pairs.
- **Space Shooter** – fly a ship (WASD/Arrows), dodge meteors, fire lasers (Space), and survive as long as possible. Score is shown at the top‑right; a "PLAY AGAIN" button appears on game over.

## Shared settings

The library and all games share a single settings profile (`AppSettings`):

- Master volume (0‑100 %).
- Frame limit: 30 → 60 → 120 FPS.
- Graphics preset: Low, Medium, High (Low disables the starfield in Space Shooter).
- Reduced motion (shortens explosion animation).

Open settings with the on‑screen button or **F1**. Press **Esc** to close settings or return to the library.

## Controls

| Game | Controls |
|------|----------|
| Coin Flip | **F** to flip. |
| Tile Tap | Arrow keys to move, **Esc** to quit. |
| Memory Grid | Click tiles to reveal, **Esc** to quit. |
| Space Shooter | **W/A/S/D** or **Arrows** to move, **Space** to fire, **Esc** to quit. |

## Run

Requires Java 17.

```powershell
.\mvnw.cmd compile exec:java
```

For validation:

```powershell
.\mvnw.cmd test
.\mvnw.cmd package
```

## Thought process & implementation notes

- **Asset migration** – copied all original Space Shooter assets into `src/main/resources/assets/space_shooter/` and referenced them via classpath, ensuring no code points to the now‑removed `games/` directory.
- **Game port** – re‑implemented the Python pygame logic in Java/FXGL (`SpaceShooterGame.java`), preserving movement physics, laser cooldown (0.259 s), rotating meteors, starfield, explosion animation, and scoring.
- **Launcher integration** – added a fourth tile in `PocketChangeApp`, instantiated `SpaceShooterGame` on click, and routed per‑frame `dt` updates while respecting the global frame‑rate and pausing when the settings overlay is open.
- **Settings compliance** – the new game respects the shared `AppSettings` for volume, graphics quality (disables stars on Low), and reduced‑motion (shortens explosion).
- **Testing** – `mvnw test package` succeeds; the generated JAR includes all new assets.

All changes are detailed in **AGENTS.md** for contributors.
