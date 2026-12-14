package game;

import javafx.geometry.Insets;
import javafx.scene.Cursor;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Random;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Faithful Java/JavaFX port of the TCOD Roguelike ("Tombs of the Ancient Kings").
 * Renders an 80x50 glyph console using {@code pic.png} (10x10 glyphs, 800x500 native)
 * scaled by the largest integer factor that fits the viewport with Pocket Change's
 * {@code #110d1b} backdrop filling any surrounding space.
 */
public final class RoguelikeGame {

    public static final int CONSOLE_W = 80;
    public static final int CONSOLE_H = 50;
    public static final int MAP_W = 80;
    public static final int MAP_H = 43;
    private static final int TILE_SIZE = 10;
    private static final int NATIVE_W = CONSOLE_W * TILE_SIZE; // 800
    private static final int NATIVE_H = CONSOLE_H * TILE_SIZE; // 500
    private static final Color POCKET_BG = Color.web("#110d1b");

    private static final int[] CHARMAP_TCOD = {
        32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42, 43, 44, 45, 46, 47,
        48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63,
        64, 91, 92, 93, 94, 95, 96, 123, 124, 125, 126, 9617, 9618, 9619, 9474, 9472,
        9532, 9508, 9524, 9500, 9516, 9492, 9484, 9488, 9496, 9624, 9629, 9600, 9622, 9626, 9616, 9623,
        8593, 8595, 8592, 8594, 9650, 9660, 9668, 9658, 8597, 8596, 9744, 9745, 9675, 9673, 9553, 9552,
        9580, 9571, 9577, 9568, 9574, 9562, 9556, 9559, 9565, 0, 0, 0, 0, 0, 0, 0,
        65, 66, 67, 68, 69, 70, 71, 72, 73, 74, 75, 76, 77, 78, 79, 80,
        81, 82, 83, 84, 85, 86, 87, 88, 89, 90, 0, 0, 0, 0, 0, 0,
        97, 98, 99, 100, 101, 102, 103, 104, 105, 106, 107, 108, 109, 110, 111, 112,
        113, 114, 115, 116, 117, 118, 119, 120, 121, 122, 0, 0, 0, 0, 0, 0
    };

    // Palette matching the roguelike theme
    private static final int C_WHITE = rgb(0xFF, 0xFF, 0xFF);
    private static final int C_BLACK = rgb(0x00, 0x00, 0x00);
    private static final int C_RED = rgb(0xFF, 0x00, 0x00);
    private static final int C_PLAYER_ATK = rgb(0xE0, 0xE0, 0xE0);
    private static final int C_ENEMY_ATK = rgb(0xFF, 0xC0, 0xC0);
    private static final int C_NEEDS_TARGET = rgb(0x3F, 0xFF, 0xFF);
    private static final int C_STATUS_APPLIED = rgb(0x3F, 0xFF, 0x3F);
    private static final int C_DESCEND = rgb(0x9F, 0x3F, 0xFF);
    private static final int C_PLAYER_DIE = rgb(0xFF, 0x30, 0x30);
    private static final int C_ENEMY_DIE = rgb(0xFF, 0xA0, 0x30);
    private static final int C_INVALID = rgb(0xFF, 0xFF, 0x00);
    private static final int C_IMPOSSIBLE = rgb(0x80, 0x80, 0x80);
    private static final int C_WELCOME = rgb(0x20, 0xA0, 0xFF);
    private static final int C_HEAL = rgb(0x00, 0xFF, 0x00);
    private static final int C_BAR_FILLED = rgb(0x00, 0x60, 0x00);
    private static final int C_BAR_EMPTY = rgb(0x40, 0x10, 0x10);
    private static final int C_MENU_TITLE = rgb(255, 255, 63);

    private static final int FLOOR_DARK_BG = rgb(50, 50, 150);
    private static final int FLOOR_LIGHT_BG = rgb(200, 180, 50);
    private static final int WALL_DARK_BG = rgb(0, 0, 100);
    private static final int WALL_LIGHT_BG = rgb(130, 110, 50);

    private enum Mode {
        TITLE,
        PLAYING,
        INVENTORY_USE,
        INVENTORY_DROP,
        CHARACTER,
        LEVEL_UP,
        HISTORY,
        TARGET_SINGLE,
        TARGET_AREA,
        LOOK,
        GAME_OVER
    }

    private final SaveManager saveManager;
    private final Pane container;
    private final Canvas canvas;
    private final WritableImage nativeBuffer = new WritableImage(NATIVE_W, NATIVE_H);
    private final int[] pixelBuffer = new int[NATIVE_W * NATIVE_H];
    private final Map<Integer, byte[]> glyphMasks = new HashMap<>();
    private final int[] menuBgCells = new int[CONSOLE_W * CONSOLE_H];

    private final int[] consoleCh = new int[CONSOLE_W * CONSOLE_H];
    private final int[] consoleFg = new int[CONSOLE_W * CONSOLE_H];
    private final int[] consoleBg = new int[CONSOLE_W * CONSOLE_H];

    private double viewWidth;
    private double viewHeight;
    private int intScale = 1;
    private boolean disposed;

    private Mode mode = Mode.TITLE;
    private String titlePopup = "";
    private final Random random = new Random();
    private GameState state;

    private int historyCursor;
    private int targetX;
    private int targetY;
    private int targetRadius;
    private int pendingItemIndex = -1;
    private int mouseTileX;
    private int mouseTileY;

    public RoguelikeGame(double width, double height, SaveManager saveManager) {
        this.viewWidth = Math.max(NATIVE_W, width);
        this.viewHeight = Math.max(NATIVE_H, height);
        this.saveManager = saveManager;

        this.container = new Pane();
        this.container.setPrefSize(this.viewWidth, this.viewHeight);
        this.container.setBackground(new Background(new BackgroundFill(POCKET_BG, CornerRadii.EMPTY, Insets.EMPTY)));
        this.container.setCursor(Cursor.DEFAULT);

        this.canvas = new Canvas(NATIVE_W, NATIVE_H);
        this.container.getChildren().add(canvas);

        loadTileset();
        loadMenuBackground();
        updateCanvasScale();
        wireMouse();
        render();
    }

    public Pane getView() {
        return container;
    }

    public void resize(double width, double height) {
        this.viewWidth = Math.max(320, width);
        this.viewHeight = Math.max(240, height);
        this.container.setPrefSize(this.viewWidth, this.viewHeight);
        updateCanvasScale();
        presentBuffer();
    }

    public boolean isInTitle() {
        return mode == Mode.TITLE;
    }

    public int getCurrentFloor() {
        return state != null ? state.currentFloor : saveManager.getRoguelikeCurrentFloor();
    }

    public void restartRun() {
        startNewRun();
        render();
    }

    public void saveToActiveSlot() {
        if (state == null) {
            return;
        }
        if (state.player.hp <= 0) {
            saveManager.clearRoguelikeRun();
            return;
        }
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(baos);
                 ObjectOutputStream oos = new ObjectOutputStream(gzip)) {
                oos.writeObject(state);
            }
            String encoded = Base64.getEncoder().encodeToString(baos.toByteArray());
            saveManager.saveRoguelikeState(encoded, state.currentFloor);
        } catch (Exception ignored) {
        }
    }

    private boolean loadFromActiveSlot() {
        String encoded = saveManager.getRoguelikeSaveData();
        if (encoded == null || encoded.isEmpty()) {
            return false;
        }
        try {
            byte[] raw = Base64.getDecoder().decode(encoded);
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(raw));
                 ObjectInputStream ois = new ObjectInputStream(gzip)) {
                Object obj = ois.readObject();
                if (obj instanceof GameState loaded) {
                    this.state = loaded;
                    this.mode = loaded.player.hp > 0 ? Mode.PLAYING : Mode.GAME_OVER;
                    updateFov();
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public void dispose() {
        disposed = true;
    }

    public void onKeyPressed(KeyEvent event) {
        if (disposed) {
            return;
        }
        KeyCode code = event.getCode();
        if (!titlePopup.isEmpty()) {
            titlePopup = "";
            render();
            return;
        }

        switch (mode) {
            case TITLE -> handleTitleKey(code);
            case PLAYING -> handlePlayingKey(code, event.isShiftDown());
            case INVENTORY_USE, INVENTORY_DROP -> handleInventoryKey(code);
            case CHARACTER -> mode = Mode.PLAYING;
            case LEVEL_UP -> handleLevelUpKey(code);
            case HISTORY -> handleHistoryKey(code);
            case TARGET_SINGLE, TARGET_AREA, LOOK -> handleTargetKey(code, event.isShiftDown(), event.isControlDown(), event.isAltDown());
            case GAME_OVER -> {
                if (code == KeyCode.V) {
                    historyCursor = Math.max(0, state.messages.size() - 1);
                    mode = Mode.HISTORY;
                } else if (code == KeyCode.N || code == KeyCode.ENTER || code == KeyCode.SPACE) {
                    startNewRun();
                }
            }
        }
        render();
    }

    private void handleTitleKey(KeyCode code) {
        if (code == KeyCode.N) {
            startNewRun();
        } else if (code == KeyCode.C) {
            if (!loadFromActiveSlot()) {
                titlePopup = "No saved game in Slot " + saveManager.getActiveSlot() + ".";
            }
        }
    }

    private void handlePlayingKey(KeyCode code, boolean shift) {
        if (code == KeyCode.PERIOD && shift) {
            if (state.player.x == state.downstairsX && state.player.y == state.downstairsY) {
                generateNextFloor();
                addMessage("You descend the staircase.", C_DESCEND);
                saveToActiveSlot();
            } else {
                addMessage("There are no stairs here.", C_IMPOSSIBLE);
            }
            return;
        }

        int[] dir = moveDelta(code);
        if (dir != null) {
            if (performBump(dir[0], dir[1])) {
                finishPlayerTurn();
            }
            return;
        }

        if (code == KeyCode.PERIOD || code == KeyCode.NUMPAD5) {
            finishPlayerTurn();
            return;
        }

        switch (code) {
            case G -> {
                if (pickupItem()) {
                    finishPlayerTurn();
                }
            }
            case I -> mode = Mode.INVENTORY_USE;
            case D -> mode = Mode.INVENTORY_DROP;
            case C -> mode = Mode.CHARACTER;
            case V -> {
                historyCursor = Math.max(0, state.messages.size() - 1);
                mode = Mode.HISTORY;
            }
            case SLASH -> {
                targetX = state.player.x;
                targetY = state.player.y;
                mode = Mode.LOOK;
            }
            default -> { }
        }
    }

    private void handleInventoryKey(KeyCode code) {
        if (code.isModifierKey()) {
            return;
        }
        int idx = code.ordinal() - KeyCode.A.ordinal();
        if (idx >= 0 && idx < 26) {
            if (idx >= state.inventory.size()) {
                addMessage("Invalid entry.", C_INVALID);
                return;
            }
            ItemData item = state.inventory.get(idx);
            if (mode == Mode.INVENTORY_DROP) {
                dropItem(idx);
                mode = Mode.PLAYING;
                finishPlayerTurn();
            } else {
                useOrEquipItem(idx, item);
            }
            return;
        }
        mode = Mode.PLAYING;
    }

    private void handleLevelUpKey(KeyCode code) {
        switch (code) {
            case A -> {
                state.player.maxHp += 20;
                state.player.hp += 20;
                addMessage("Your health improves!", C_WHITE);
                advanceLevel();
                mode = Mode.PLAYING;
            }
            case B -> {
                state.player.basePower += 1;
                addMessage("You feel stronger!", C_WHITE);
                advanceLevel();
                mode = Mode.PLAYING;
            }
            case C -> {
                state.player.baseDefense += 1;
                addMessage("Your movements are getting swifter!", C_WHITE);
                advanceLevel();
                mode = Mode.PLAYING;
            }
            default -> addMessage("Invalid entry.", C_INVALID);
        }
    }

    private void handleHistoryKey(KeyCode code) {
        int max = Math.max(0, state.messages.size() - 1);
        switch (code) {
            case UP -> historyCursor = historyCursor == 0 ? max : historyCursor - 1;
            case DOWN -> historyCursor = historyCursor == max ? 0 : historyCursor + 1;
            case PAGE_UP -> historyCursor = Math.max(0, historyCursor - 10);
            case PAGE_DOWN -> historyCursor = Math.min(max, historyCursor + 10);
            case HOME -> historyCursor = 0;
            case END -> historyCursor = max;
            default -> mode = state.player.hp > 0 ? Mode.PLAYING : Mode.GAME_OVER;
        }
    }

    private void handleTargetKey(KeyCode code, boolean shift, boolean ctrl, boolean alt) {
        if (code.isModifierKey()) {
            return;
        }
        int[] dir = moveDelta(code);
        if (dir != null) {
            int mult = 1;
            if (shift) mult *= 5;
            if (ctrl) mult *= 10;
            if (alt) mult *= 20;
            targetX = clamp(targetX + dir[0] * mult, 0, MAP_W - 1);
            targetY = clamp(targetY + dir[1] * mult, 0, MAP_H - 1);
            mouseTileX = targetX;
            mouseTileY = targetY;
            return;
        }
        if (code == KeyCode.ENTER) {
            confirmTarget(targetX, targetY);
            return;
        }
        pendingItemIndex = -1;
        mode = Mode.PLAYING;
    }

    private void confirmTarget(int x, int y) {
        if (mode == Mode.LOOK) {
            mode = Mode.PLAYING;
            return;
        }
        if (pendingItemIndex < 0 || pendingItemIndex >= state.inventory.size()) {
            mode = Mode.PLAYING;
            return;
        }
        ItemData item = state.inventory.get(pendingItemIndex);
        boolean used = false;
        if (item.kind == ItemKind.CONFUSION_SCROLL) {
            used = activateConfusion(x, y);
        } else if (item.kind == ItemKind.FIREBALL_SCROLL) {
            used = activateFireball(x, y);
        }
        if (used) {
            state.inventory.remove(pendingItemIndex);
            pendingItemIndex = -1;
            mode = Mode.PLAYING;
            finishPlayerTurn();
        } else {
            pendingItemIndex = -1;
            mode = Mode.PLAYING;
        }
    }

    private void useOrEquipItem(int idx, ItemData item) {
        switch (item.kind) {
            case HEALTH_POTION -> {
                if (state.player.hp >= state.player.maxHp) {
                    addMessage("Your health is already full.", C_IMPOSSIBLE);
                    mode = Mode.PLAYING;
                    return;
                }
                int healed = Math.min(4, state.player.maxHp - state.player.hp);
                state.player.hp += healed;
                addMessage("You consume the Health Potion, and recover " + healed + " HP!", C_HEAL);
                state.inventory.remove(idx);
                mode = Mode.PLAYING;
                finishPlayerTurn();
            }
            case LIGHTNING_SCROLL -> {
                if (activateLightning()) {
                    state.inventory.remove(idx);
                    mode = Mode.PLAYING;
                    finishPlayerTurn();
                } else {
                    mode = Mode.PLAYING;
                }
            }
            case CONFUSION_SCROLL -> {
                pendingItemIndex = idx;
                targetX = state.player.x;
                targetY = state.player.y;
                addMessage("Select a target location.", C_NEEDS_TARGET);
                mode = Mode.TARGET_SINGLE;
            }
            case FIREBALL_SCROLL -> {
                pendingItemIndex = idx;
                targetX = state.player.x;
                targetY = state.player.y;
                targetRadius = 3;
                addMessage("Select a target location.", C_NEEDS_TARGET);
                mode = Mode.TARGET_AREA;
            }
            case DAGGER, SWORD -> {
                if (state.equippedWeaponIndex == idx) {
                    state.equippedWeaponIndex = -1;
                    addMessage("You unequip the " + item.name + ".", C_WHITE);
                } else {
                    state.equippedWeaponIndex = idx;
                    addMessage("You equip the " + item.name + ".", C_WHITE);
                }
                mode = Mode.PLAYING;
                finishPlayerTurn();
            }
            case LEATHER_ARMOR, CHAIN_MAIL -> {
                if (state.equippedArmorIndex == idx) {
                    state.equippedArmorIndex = -1;
                    addMessage("You unequip the " + item.name + ".", C_WHITE);
                } else {
                    state.equippedArmorIndex = idx;
                    addMessage("You equip the " + item.name + ".", C_WHITE);
                }
                mode = Mode.PLAYING;
                finishPlayerTurn();
            }
        }
    }

    private boolean activateConfusion(int x, int y) {
        if (!inBounds(x, y) || !state.visible[x][y]) {
            addMessage("You cannot target an area that you cannot see.", C_IMPOSSIBLE);
            return false;
        }
        ActorData target = getActorAt(x, y);
        if (target == null) {
            addMessage("You must select an enemy to target.", C_IMPOSSIBLE);
            return false;
        }
        target.confusedTurns = 10;
        addMessage("The eyes of the " + target.name + " look vacant, as it starts to stumble around!", C_STATUS_APPLIED);
        return true;
    }

    private boolean activateFireball(int x, int y) {
        if (!inBounds(x, y) || !state.visible[x][y]) {
            addMessage("You cannot target an area that you cannot see.", C_IMPOSSIBLE);
            return false;
        }
        boolean hitAny = false;
        if (Math.hypot(state.player.x - x, state.player.y - y) <= 3.0) {
            addMessage("The Player is engulfed in a fiery explosion, taking 12 damage!", C_WHITE);
            damagePlayer(12);
            hitAny = true;
        }
        for (ActorData enemy : new ArrayList<>(state.enemies)) {
            if (enemy.hp > 0 && Math.hypot(enemy.x - x, enemy.y - y) <= 3.0) {
                addMessage("The " + enemy.name + " is engulfed in a fiery explosion, taking 12 damage!", C_WHITE);
                damageEnemy(enemy, 12);
                hitAny = true;
            }
        }
        if (!hitAny) {
            addMessage("There are no targets in the radius.", C_IMPOSSIBLE);
        }
        return hitAny;
    }

    private boolean activateLightning() {
        ActorData closest = null;
        double bestDist = 6.0;
        for (ActorData enemy : state.enemies) {
            if (enemy.hp > 0 && state.visible[enemy.x][enemy.y]) {
                double d = Math.hypot(enemy.x - state.player.x, enemy.y - state.player.y);
                if (d < bestDist) {
                    bestDist = d;
                    closest = enemy;
                }
            }
        }
        if (closest == null) {
            addMessage("No enemy is close enough to strike.", C_IMPOSSIBLE);
            return false;
        }
        addMessage("A lightning bolt strikes the " + closest.name + " with a loud thunder, for 20 damage!", C_WHITE);
        damageEnemy(closest, 20);
        return true;
    }

    private void dropItem(int idx) {
        ItemData item = state.inventory.remove(idx);
        if (state.equippedWeaponIndex == idx) {
            state.equippedWeaponIndex = -1;
        } else if (state.equippedWeaponIndex > idx) {
            state.equippedWeaponIndex--;
        }
        if (state.equippedArmorIndex == idx) {
            state.equippedArmorIndex = -1;
        } else if (state.equippedArmorIndex > idx) {
            state.equippedArmorIndex--;
        }
        item.x = state.player.x;
        item.y = state.player.y;
        state.floorItems.add(item);
        addMessage("You dropped the " + item.name + ".", C_WHITE);
    }

    private boolean pickupItem() {
        for (int i = 0; i < state.floorItems.size(); i++) {
            ItemData item = state.floorItems.get(i);
            if (item.x == state.player.x && item.y == state.player.y) {
                if (state.inventory.size() >= 26) {
                    addMessage("Your inventory is full.", C_IMPOSSIBLE);
                    return false;
                }
                state.floorItems.remove(i);
                state.inventory.add(item);
                addMessage("You picked up the " + item.name + "!", C_WHITE);
                return true;
            }
        }
        addMessage("There is nothing here to pick up.", C_IMPOSSIBLE);
        return false;
    }

    private boolean performBump(int dx, int dy) {
        int tx = state.player.x + dx;
        int ty = state.player.y + dy;
        ActorData target = getActorAt(tx, ty);
        if (target != null) {
            int dmg = playerPower() - target.baseDefense;
            if (dmg > 0) {
                addMessage("Player attacks " + target.name + " for " + dmg + " hit points.", C_PLAYER_ATK);
                damageEnemy(target, dmg);
            } else {
                addMessage("Player attacks " + target.name + " but does no damage.", C_PLAYER_ATK);
            }
            return true;
        }
        if (!inBounds(tx, ty) || !state.walkable[tx][ty]) {
            addMessage("That way is blocked.", C_IMPOSSIBLE);
            return false;
        }
        state.player.x = tx;
        state.player.y = ty;
        return true;
    }

    private void finishPlayerTurn() {
        if (state.player.hp <= 0) {
            onPlayerDeath();
            return;
        }
        handleEnemyTurns();
        if (state.player.hp <= 0) {
            onPlayerDeath();
            return;
        }
        updateFov();
        if (requiresLevelUp()) {
            mode = Mode.LEVEL_UP;
        }
    }

    private void handleEnemyTurns() {
        for (ActorData enemy : new ArrayList<>(state.enemies)) {
            if (enemy.hp <= 0 || state.player.hp <= 0) {
                continue;
            }
            if (enemy.confusedTurns > 0) {
                enemy.confusedTurns--;
                if (enemy.confusedTurns == 0) {
                    addMessage("The " + enemy.name + " is no longer confused.", C_WHITE);
                }
                int dx = random.nextInt(3) - 1;
                int dy = random.nextInt(3) - 1;
                if (dx != 0 || dy != 0) {
                    enemyBump(enemy, dx, dy);
                }
                continue;
            }

            int dx = state.player.x - enemy.x;
            int dy = state.player.y - enemy.y;
            int dist = Math.max(Math.abs(dx), Math.abs(dy));

            if (state.visible[enemy.x][enemy.y]) {
                if (dist <= 1) {
                    int dmg = enemy.basePower - playerDefense();
                    if (dmg > 0) {
                        addMessage(enemy.name + " attacks Player for " + dmg + " hit points.", C_ENEMY_ATK);
                        damagePlayer(dmg);
                    } else {
                        addMessage(enemy.name + " attacks Player but does no damage.", C_ENEMY_ATK);
                    }
                    continue;
                }
                int[] nextStep = findNextStep(enemy.x, enemy.y, state.player.x, state.player.y);
                if (nextStep != null && !isBlocked(nextStep[0], nextStep[1])) {
                    enemy.x = nextStep[0];
                    enemy.y = nextStep[1];
                }
            }
        }
    }

    private void enemyBump(ActorData enemy, int dx, int dy) {
        int tx = enemy.x + dx;
        int ty = enemy.y + dy;
        if (tx == state.player.x && ty == state.player.y) {
            int dmg = enemy.basePower - playerDefense();
            if (dmg > 0) {
                addMessage(enemy.name + " attacks Player for " + dmg + " hit points.", C_ENEMY_ATK);
                damagePlayer(dmg);
            }
            return;
        }
        ActorData other = getActorAt(tx, ty);
        if (other != null) {
            int dmg = enemy.basePower - other.baseDefense;
            if (dmg > 0) {
                addMessage(enemy.name + " attacks " + other.name + " for " + dmg + " hit points.", C_ENEMY_ATK);
                damageEnemy(other, dmg);
            }
            return;
        }
        if (inBounds(tx, ty) && state.walkable[tx][ty]) {
            enemy.x = tx;
            enemy.y = ty;
        }
    }

    private void damageEnemy(ActorData enemy, int amount) {
        enemy.hp -= amount;
        if (enemy.hp <= 0) {
            enemy.hp = 0;
            addMessage(enemy.name + " is dead!", C_ENEMY_DIE);
            gainXp(enemy.xpGiven);
            state.corpses.add(new Corpse(enemy.x, enemy.y, "remains of " + enemy.name));
            state.enemies.remove(enemy);
        }
    }

    private void damagePlayer(int amount) {
        state.player.hp = Math.max(0, state.player.hp - amount);
    }

    private void onPlayerDeath() {
        addMessage("You died!", C_PLAYER_DIE);
        mode = Mode.GAME_OVER;
        saveManager.clearRoguelikeRun();
    }

    private void gainXp(int xp) {
        if (xp <= 0) {
            return;
        }
        state.player.xp += xp;
        addMessage("You gain " + xp + " experience points.", C_WHITE);
        if (requiresLevelUp()) {
            addMessage("You advance to level " + (state.player.level + 1) + "!", C_WHITE);
        }
    }

    private boolean requiresLevelUp() {
        return state.player.xp > xpToNextLevel();
    }

    private int xpToNextLevel() {
        return 200 + state.player.level * 150;
    }

    private void advanceLevel() {
        state.player.xp -= xpToNextLevel();
        state.player.level += 1;
    }

    private int playerPower() {
        int bonus = 0;
        if (state.equippedWeaponIndex >= 0 && state.equippedWeaponIndex < state.inventory.size()) {
            bonus = state.inventory.get(state.equippedWeaponIndex).powerBonus;
        }
        return state.player.basePower + bonus;
    }

    private int playerDefense() {
        int bonus = 0;
        if (state.equippedArmorIndex >= 0 && state.equippedArmorIndex < state.inventory.size()) {
            bonus = state.inventory.get(state.equippedArmorIndex).defenseBonus;
        }
        return state.player.baseDefense + bonus;
    }

    // ==================== DUNGEON GENERATION ====================

    private void startNewRun() {
        state = new GameState();
        state.player = new ActorData("Player", '@', C_WHITE, 30, 1, 2, 0);
        state.player.level = 1;

        ItemData dagger = ItemData.create(ItemKind.DAGGER, 0, 0);
        ItemData armor = ItemData.create(ItemKind.LEATHER_ARMOR, 0, 0);
        state.inventory.add(dagger);
        state.inventory.add(armor);
        state.equippedWeaponIndex = 0;
        state.equippedArmorIndex = 1;

        generateNextFloor();
        addMessage("Hello and welcome, adventurer, to yet another dungeon!", C_WELCOME);
        mode = Mode.PLAYING;
        saveToActiveSlot();
    }

    private void generateNextFloor() {
        state.currentFloor += 1;
        state.enemies.clear();
        state.floorItems.clear();
        state.corpses.clear();

        for (int x = 0; x < MAP_W; x++) {
            Arrays.fill(state.walkable[x], false);
            Arrays.fill(state.transparent[x], false);
            Arrays.fill(state.visible[x], false);
            Arrays.fill(state.explored[x], false);
        }

        List<int[]> rooms = new ArrayList<>();
        int lastRoomCenterX = 0;
        int lastRoomCenterY = 0;

        for (int r = 0; r < 30; r++) {
            int rw = 6 + random.nextInt(5);
            int rh = 6 + random.nextInt(5);
            int rx = random.nextInt(MAP_W - rw - 1);
            int ry = random.nextInt(MAP_H - rh - 1);
            int[] room = {rx, ry, rx + rw, ry + rh};

            boolean intersects = false;
            for (int[] other : rooms) {
                if (room[0] <= other[2] && room[2] >= other[0] && room[1] <= other[3] && room[3] >= other[1]) {
                    intersects = true;
                    break;
                }
            }
            if (intersects) {
                continue;
            }

            for (int x = room[0] + 1; x < room[2]; x++) {
                for (int y = room[1] + 1; y < room[3]; y++) {
                    state.walkable[x][y] = true;
                    state.transparent[x][y] = true;
                }
            }

            int cx = (room[0] + room[2]) / 2;
            int cy = (room[1] + room[3]) / 2;

            if (rooms.isEmpty()) {
                state.player.x = cx;
                state.player.y = cy;
            } else {
                int[] prev = rooms.get(rooms.size() - 1);
                int pcx = (prev[0] + prev[2]) / 2;
                int pcy = (prev[1] + prev[3]) / 2;
                carveTunnel(pcx, pcy, cx, cy);
                lastRoomCenterX = cx;
                lastRoomCenterY = cy;
            }

            populateRoom(room);
            rooms.add(room);
        }

        state.downstairsX = lastRoomCenterX;
        state.downstairsY = lastRoomCenterY;
        updateFov();
    }

    private void carveTunnel(int x1, int y1, int x2, int y2) {
        int cornerX = random.nextBoolean() ? x2 : x1;
        int cornerY = cornerX == x2 ? y1 : y2;
        carveLine(x1, y1, cornerX, cornerY);
        carveLine(cornerX, cornerY, x2, y2);
    }

    private void carveLine(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0;
        int y = y0;
        while (true) {
            state.walkable[x][y] = true;
            state.transparent[x][y] = true;
            if (x == x1 && y == y1) break;
            int e2 = 2 * err;
            if (e2 > -dy) { err -= dy; x += sx; }
            if (e2 < dx) { err += dx; y += sy; }
        }
    }

    private void populateRoom(int[] room) {
        int floor = state.currentFloor;
        int maxMonsters = floor >= 6 ? 5 : (floor >= 4 ? 3 : 2);
        int maxItems = floor >= 4 ? 2 : 1;

        int numMonsters = random.nextInt(maxMonsters + 1);
        int numItems = random.nextInt(maxItems + 1);

        for (int i = 0; i < numMonsters; i++) {
            int x = (room[0] + 1) + random.nextInt(Math.max(1, room[2] - room[0] - 1));
            int y = (room[1] + 1) + random.nextInt(Math.max(1, room[3] - room[1] - 1));
            if (isOccupied(x, y)) continue;

            int trollWeight = floor >= 7 ? 60 : (floor >= 5 ? 30 : (floor >= 3 ? 15 : 0));
            boolean spawnTroll = trollWeight > 0 && random.nextInt(80 + trollWeight) >= 80;
            if (spawnTroll) {
                state.enemies.add(new ActorData("Troll", 'T', rgb(0, 127, 0), 16, 1, 4, 100, x, y));
            } else {
                state.enemies.add(new ActorData("Orc", 'o', rgb(63, 127, 63), 10, 0, 3, 35, x, y));
            }
        }

        for (int i = 0; i < numItems; i++) {
            int x = (room[0] + 1) + random.nextInt(Math.max(1, room[2] - room[0] - 1));
            int y = (room[1] + 1) + random.nextInt(Math.max(1, room[3] - room[1] - 1));
            if (isOccupied(x, y)) continue;
            state.floorItems.add(ItemData.create(pickItemForFloor(floor), x, y));
        }
    }

    private ItemKind pickItemForFloor(int floor) {
        int wHeal = 35;
        int wConfuse = floor >= 2 ? 10 : 0;
        int wLight = floor >= 4 ? 25 : 0;
        int wSword = floor >= 4 ? 5 : 0;
        int wFire = floor >= 6 ? 25 : 0;
        int wChain = floor >= 6 ? 15 : 0;
        int total = wHeal + wConfuse + wLight + wSword + wFire + wChain;
        int roll = random.nextInt(total);
        if ((roll -= wHeal) < 0) return ItemKind.HEALTH_POTION;
        if ((roll -= wConfuse) < 0) return ItemKind.CONFUSION_SCROLL;
        if ((roll -= wLight) < 0) return ItemKind.LIGHTNING_SCROLL;
        if ((roll -= wSword) < 0) return ItemKind.SWORD;
        if ((roll -= wFire) < 0) return ItemKind.FIREBALL_SCROLL;
        return ItemKind.CHAIN_MAIL;
    }

    private boolean isOccupied(int x, int y) {
        if (state.player.x == x && state.player.y == y) return true;
        if (getActorAt(x, y) != null) return true;
        for (ItemData item : state.floorItems) {
            if (item.x == x && item.y == y) return true;
        }
        return false;
    }

    private ActorData getActorAt(int x, int y) {
        for (ActorData enemy : state.enemies) {
            if (enemy.hp > 0 && enemy.x == x && enemy.y == y) {
                return enemy;
            }
        }
        return null;
    }

    private boolean isBlocked(int x, int y) {
        if (!inBounds(x, y) || !state.walkable[x][y]) return true;
        if (state.player.x == x && state.player.y == y) return true;
        return getActorAt(x, y) != null;
    }

    // ==================== FOV & PATHFINDING ====================

    private void updateFov() {
        for (int x = 0; x < MAP_W; x++) {
            Arrays.fill(state.visible[x], false);
        }
        int px = state.player.x;
        int py = state.player.y;
        int radius = 8;
        state.visible[px][py] = true;
        state.explored[px][py] = true;

        for (int tx = Math.max(0, px - radius); tx <= Math.min(MAP_W - 1, px + radius); tx++) {
            for (int ty = Math.max(0, py - radius); ty <= Math.min(MAP_H - 1, py + radius); ty++) {
                if ((tx - px) * (tx - px) + (ty - py) * (ty - py) <= radius * radius) {
                    castRay(px, py, tx, ty);
                }
            }
        }
    }

    private void castRay(int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx - dy;
        int x = x0;
        int y = y0;
        while (true) {
            if (!inBounds(x, y)) return;
            state.visible[x][y] = true;
            state.explored[x][y] = true;
            if (!state.transparent[x][y]) return;
            if (x == x1 && y == y1) return;
            int e2 = 2 * err;
            if (e2 > -dy) { err -= dy; x += sx; }
            if (e2 < dx) { err += dx; y += sy; }
        }
    }

    private int[] findNextStep(int sx, int sy, int gx, int gy) {
        int[][] dist = new int[MAP_W][MAP_H];
        int[][] parentX = new int[MAP_W][MAP_H];
        int[][] parentY = new int[MAP_W][MAP_H];
        for (int x = 0; x < MAP_W; x++) {
            Arrays.fill(dist[x], Integer.MAX_VALUE);
        }
        dist[sx][sy] = 0;
        PriorityQueue<int[]> pq = new PriorityQueue<>(Comparator.comparingInt(a -> a[2]));
        pq.add(new int[]{sx, sy, 0});

        while (!pq.isEmpty()) {
            int[] cur = pq.poll();
            int cx = cur[0];
            int cy = cur[1];
            if (cx == gx && cy == gy) break;
            if (cur[2] > dist[cx][cy] + Math.max(Math.abs(gx - cx), Math.abs(gy - cy)) * 2) continue;

            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0) continue;
                    int nx = cx + dx;
                    int ny = cy + dy;
                    if (!inBounds(nx, ny) || !state.walkable[nx][ny]) continue;
                    int stepCost = (dx != 0 && dy != 0) ? 3 : 2;
                    if ((nx != gx || ny != gy) && getActorAt(nx, ny) != null) {
                        stepCost += 10;
                    }
                    int nextG = dist[cx][cy] + stepCost;
                    if (nextG < dist[nx][ny]) {
                        dist[nx][ny] = nextG;
                        parentX[nx][ny] = cx;
                        parentY[nx][ny] = cy;
                        int h = Math.max(Math.abs(gx - nx), Math.abs(gy - ny)) * 2;
                        pq.add(new int[]{nx, ny, nextG + h});
                    }
                }
            }
        }

        if (dist[gx][gy] == Integer.MAX_VALUE) {
            return null;
        }
        int cx = gx;
        int cy = gy;
        while (parentX[cx][cy] != sx || parentY[cx][cy] != sy) {
            int px = parentX[cx][cy];
            int py = parentY[cx][cy];
            cx = px;
            cy = py;
        }
        return new int[]{cx, cy};
    }

    // ==================== CONSOLE RENDERING ====================

    private void render() {
        clearConsole();
        if (mode == Mode.TITLE) {
            renderTitleScreen();
        } else {
            renderDungeon();
            renderHud();
            if (mode == Mode.INVENTORY_USE || mode == Mode.INVENTORY_DROP) {
                renderInventoryModal(mode == Mode.INVENTORY_USE ? "Select an item to use" : "Select an item to drop");
            } else if (mode == Mode.CHARACTER) {
                renderCharacterModal();
            } else if (mode == Mode.LEVEL_UP) {
                renderLevelUpModal();
            } else if (mode == Mode.HISTORY) {
                renderHistoryModal();
            } else if (mode == Mode.TARGET_SINGLE || mode == Mode.TARGET_AREA || mode == Mode.LOOK) {
                setCell(targetX, targetY, consoleCh[idx(targetX, targetY)], C_BLACK, C_WHITE);
                if (mode == Mode.TARGET_AREA) {
                    drawFrame(targetX - targetRadius - 1, targetY - targetRadius - 1, targetRadius * targetRadius, targetRadius * targetRadius, "", C_RED, C_BLACK, false);
                }
            }
        }
        presentBuffer();
    }

    private void renderTitleScreen() {
        for (int y = 0; y < CONSOLE_H; y++) {
            for (int x = 0; x < CONSOLE_W; x++) {
                setCell(x, y, ' ', C_WHITE, menuBgCells[y * CONSOLE_W + x]);
            }
        }
        printCentered(CONSOLE_W / 2, CONSOLE_H / 2 - 4, "TOMBS OF THE ANCIENT KINGS", C_MENU_TITLE, -1);
        printCentered(CONSOLE_W / 2, CONSOLE_H - 2, "By Parth Aggarwal", C_MENU_TITLE, -1);

        String[] items = {"[N] Play a new game", "[C] Continue last game", "[ESC] Pause / Back"};
        for (int i = 0; i < items.length; i++) {
            String padded = String.format("%-24s", items[i]);
            printCentered(CONSOLE_W / 2, CONSOLE_H / 2 - 2 + i, padded, C_WHITE, rgb(12, 12, 18));
        }

        if (!titlePopup.isEmpty()) {
            for (int i = 0; i < CONSOLE_W * CONSOLE_H; i++) {
                consoleFg[i] = dimColor(consoleFg[i], 4);
                consoleBg[i] = dimColor(consoleBg[i], 4);
            }
            printCentered(CONSOLE_W / 2, CONSOLE_H / 2, " " + titlePopup + " ", C_WHITE, C_BLACK);
        }
    }

    private void renderDungeon() {
        for (int x = 0; x < MAP_W; x++) {
            for (int y = 0; y < MAP_H; y++) {
                boolean vis = state.visible[x][y];
                boolean exp = state.explored[x][y];
                if (!vis && !exp) {
                    setCell(x, y, ' ', C_WHITE, C_BLACK);
                } else if (x == state.downstairsX && y == state.downstairsY) {
                    setCell(x, y, '>', vis ? C_WHITE : rgb(0, 0, 100), vis ? FLOOR_LIGHT_BG : FLOOR_DARK_BG);
                } else if (state.walkable[x][y]) {
                    setCell(x, y, ' ', C_WHITE, vis ? FLOOR_LIGHT_BG : FLOOR_DARK_BG);
                } else {
                    setCell(x, y, ' ', C_WHITE, vis ? WALL_LIGHT_BG : WALL_DARK_BG);
                }
            }
        }

        for (Corpse c : state.corpses) {
            if (state.visible[c.x][c.y]) {
                setCell(c.x, c.y, '%', rgb(191, 0, 0), consoleBg[idx(c.x, c.y)]);
            }
        }
        for (ItemData item : state.floorItems) {
            if (state.visible[item.x][item.y]) {
                setCell(item.x, item.y, item.glyph, item.color, consoleBg[idx(item.x, item.y)]);
            }
        }
        for (ActorData enemy : state.enemies) {
            if (enemy.hp > 0 && state.visible[enemy.x][enemy.y]) {
                setCell(enemy.x, enemy.y, enemy.glyph, enemy.color, consoleBg[idx(enemy.x, enemy.y)]);
            }
        }
        if (state.player.hp > 0) {
            setCell(state.player.x, state.player.y, '@', C_WHITE, consoleBg[idx(state.player.x, state.player.y)]);
        } else {
            setCell(state.player.x, state.player.y, '%', rgb(191, 0, 0), consoleBg[idx(state.player.x, state.player.y)]);
        }
    }

    private void renderHud() {
        int barW = 20;
        int filled = state.player.maxHp > 0 ? (int) ((double) state.player.hp / state.player.maxHp * barW) : 0;
        for (int x = 0; x < barW; x++) {
            setCell(x, 45, ' ', C_WHITE, x < filled ? C_BAR_FILLED : C_BAR_EMPTY);
        }
        printString(1, 45, "HP: " + state.player.hp + "/" + state.player.maxHp, C_WHITE, -1);
        printString(0, 47, "Dungeon level: " + state.currentFloor, C_WHITE, -1);
        printString(0, 48, "Slot " + saveManager.getActiveSlot() + "  [I]Inv [C]Char", rgb(170, 170, 190), -1);

        String hoverNames = getNamesAt(mouseTileX, mouseTileY);
        if (!hoverNames.isEmpty()) {
            printString(21, 44, hoverNames, C_WHITE, -1);
        }

        int total = state.messages.size();
        int row = 49;
        for (int i = total - 1; i >= 0 && row >= 45; i--) {
            Message msg = state.messages.get(i);
            String line = msg.count > 1 ? msg.text + " (x" + msg.count + ")" : msg.text;
            if (line.length() > 58) {
                line = line.substring(0, 58);
            }
            printString(21, row, line, msg.color, -1);
            row--;
        }
    }

    private void renderInventoryModal(String title) {
        int h = Math.max(3, state.inventory.size() + 2);
        int x = state.player.x <= 30 ? 40 : 0;
        int w = title.length() + 10;
        drawFrame(x, 0, w, h, title, C_WHITE, C_BLACK, true);
        if (state.inventory.isEmpty()) {
            printString(x + 1, 1, "(Empty)", C_WHITE, C_BLACK);
        } else {
            for (int i = 0; i < state.inventory.size(); i++) {
                ItemData item = state.inventory.get(i);
                char key = (char) ('a' + i);
                boolean eq = (i == state.equippedWeaponIndex || i == state.equippedArmorIndex);
                printString(x + 1, i + 1, "(" + key + ") " + item.name + (eq ? " (E)" : ""), C_WHITE, C_BLACK);
            }
        }
    }

    private void renderCharacterModal() {
        int x = state.player.x <= 30 ? 40 : 0;
        drawFrame(x, 0, 28, 7, "Character Information", C_WHITE, C_BLACK, true);
        printString(x + 1, 1, "Level: " + state.player.level, C_WHITE, C_BLACK);
        printString(x + 1, 2, "XP: " + state.player.xp, C_WHITE, C_BLACK);
        printString(x + 1, 3, "XP for next Level: " + xpToNextLevel(), C_WHITE, C_BLACK);
        printString(x + 1, 4, "Attack: " + playerPower(), C_WHITE, C_BLACK);
        printString(x + 1, 5, "Defense: " + playerDefense(), C_WHITE, C_BLACK);
    }

    private void renderLevelUpModal() {
        int x = state.player.x <= 30 ? 40 : 0;
        drawFrame(x, 0, 38, 8, "Level Up", C_WHITE, C_BLACK, true);
        printString(x + 1, 1, "Congratulations! You level up!", C_WHITE, C_BLACK);
        printString(x + 1, 2, "Select an attribute to increase.", C_WHITE, C_BLACK);
        printString(x + 1, 4, "a) Constitution (+20 HP, from " + state.player.maxHp + ")", C_WHITE, C_BLACK);
        printString(x + 1, 5, "b) Strength (+1 attack, from " + playerPower() + ")", C_WHITE, C_BLACK);
        printString(x + 1, 6, "c) Agility (+1 defense, from " + playerDefense() + ")", C_WHITE, C_BLACK);
    }

    private void renderHistoryModal() {
        drawFrame(3, 3, CONSOLE_W - 6, CONSOLE_H - 6, "Message history", C_WHITE, C_BLACK, true);
        int maxLines = CONSOLE_H - 8;
        int y = 4 + maxLines - 1;
        for (int i = historyCursor; i >= 0 && y >= 4; i--) {
            Message msg = state.messages.get(i);
            String line = msg.count > 1 ? msg.text + " (x" + msg.count + ")" : msg.text;
            if (line.length() > CONSOLE_W - 8) {
                line = line.substring(0, CONSOLE_W - 8);
            }
            printString(4, y, line, msg.color, C_BLACK);
            y--;
        }
    }

    // ==================== BUFFER & TILESET ====================

    private void clearConsole() {
        Arrays.fill(consoleCh, ' ');
        Arrays.fill(consoleFg, C_WHITE);
        Arrays.fill(consoleBg, C_BLACK);
    }

    private void setCell(int x, int y, int ch, int fg, int bg) {
        if (x < 0 || x >= CONSOLE_W || y < 0 || y >= CONSOLE_H) {
            return;
        }
        int i = y * CONSOLE_W + x;
        consoleCh[i] = ch;
        if (fg >= 0) consoleFg[i] = fg;
        if (bg >= 0) consoleBg[i] = bg;
    }

    private void printString(int x, int y, String s, int fg, int bg) {
        for (int i = 0; i < s.length(); i++) {
            setCell(x + i, y, s.charAt(i), fg, bg);
        }
    }

    private void printCentered(int cx, int y, String s, int fg, int bg) {
        printString(cx - s.length() / 2, y, s, fg, bg);
    }

    private void drawFrame(int x, int y, int w, int h, String title, int fg, int bg, boolean clear) {
        for (int ix = x; ix < x + w; ix++) {
            for (int iy = y; iy < y + h; iy++) {
                if (!clear && ix > x && ix < x + w - 1 && iy > y && iy < y + h - 1) {
                    continue;
                }
                int ch = ' ';
                if (ix == x && iy == y) ch = 0x250C;
                else if (ix == x + w - 1 && iy == y) ch = 0x2510;
                else if (ix == x && iy == y + h - 1) ch = 0x2514;
                else if (ix == x + w - 1 && iy == y + h - 1) ch = 0x2518;
                else if (iy == y || iy == y + h - 1) ch = 0x2500;
                else if (ix == x || ix == x + w - 1) ch = 0x2502;
                setCell(ix, iy, ch, fg, bg);
            }
        }
        if (title != null && !title.isEmpty()) {
            printCentered(x + w / 2, y, "┤" + title + "├", fg, bg);
        }
    }

    private void presentBuffer() {
        for (int cy = 0; cy < CONSOLE_H; cy++) {
            for (int cx = 0; cx < CONSOLE_W; cx++) {
                int i = cy * CONSOLE_W + cx;
                byte[] mask = glyphMasks.getOrDefault(consoleCh[i], glyphMasks.get((int) ' '));
                int fg = consoleFg[i];
                int bg = consoleBg[i];

                int baseX = cx * TILE_SIZE;
                int baseY = cy * TILE_SIZE;
                for (int py = 0; py < TILE_SIZE; py++) {
                    int rowOffset = (baseY + py) * NATIVE_W + baseX;
                    int maskRow = py * TILE_SIZE;
                    for (int px = 0; px < TILE_SIZE; px++) {
                        int alpha = mask != null ? (mask[maskRow + px] & 0xFF) : 0;
                        pixelBuffer[rowOffset + px] = alpha > 128 ? fg : bg;
                    }
                }
            }
        }

        nativeBuffer.getPixelWriter().setPixels(
                0, 0, NATIVE_W, NATIVE_H,
                PixelFormat.getIntArgbInstance(),
                pixelBuffer, 0, NATIVE_W
        );

        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);
        gc.drawImage(nativeBuffer, 0, 0, NATIVE_W, NATIVE_H, 0, 0, NATIVE_W * intScale, NATIVE_H * intScale);
    }

    private void updateCanvasScale() {
        intScale = Math.max(1, (int) Math.min(Math.floor(viewWidth / NATIVE_W), Math.floor(viewHeight / NATIVE_H)));
        double cw = NATIVE_W * intScale;
        double ch = NATIVE_H * intScale;
        canvas.setWidth(cw);
        canvas.setHeight(ch);
        canvas.setTranslateX((viewWidth - cw) / 2.0);
        canvas.setTranslateY((viewHeight - ch) / 2.0);
    }

    private void loadTileset() {
        try (InputStream s = getClass().getResourceAsStream("/assets/roguelike/pic.png")) {
            if (s == null) return;
            Image sheet = new Image(s);
            PixelReader reader = sheet.getPixelReader();
            for (int idx = 0; idx < CHARMAP_TCOD.length; idx++) {
                int ch = CHARMAP_TCOD[idx];
                if (ch == 0) continue;
                int col = idx % 32;
                int row = idx / 32;
                byte[] mask = new byte[TILE_SIZE * TILE_SIZE];
                for (int py = 0; py < TILE_SIZE; py++) {
                    for (int px = 0; px < TILE_SIZE; px++) {
                        Color c = reader.getColor(col * TILE_SIZE + px, row * TILE_SIZE + py);
                        int lum = (int) (Math.max(c.getRed(), Math.max(c.getGreen(), c.getBlue())) * c.getOpacity() * 255.0);
                        mask[py * TILE_SIZE + px] = (byte) lum;
                    }
                }
                glyphMasks.put(ch, mask);
            }
        } catch (Exception ignored) {
        }
    }

    private void loadMenuBackground() {
        try (InputStream s = getClass().getResourceAsStream("/assets/roguelike/menu_background.png")) {
            if (s == null) return;
            Image img = new Image(s);
            PixelReader reader = img.getPixelReader();
            int iw = (int) img.getWidth();
            int ih = (int) img.getHeight();
            for (int cy = 0; cy < CONSOLE_H; cy++) {
                for (int cx = 0; cx < CONSOLE_W; cx++) {
                    int sx = Math.min(iw - 1, (cx * iw) / CONSOLE_W);
                    int sy = Math.min(ih - 1, (cy * ih) / CONSOLE_H);
                    Color c = reader.getColor(sx, sy);
                    menuBgCells[cy * CONSOLE_W + cx] = rgb(
                            (int) (c.getRed() * 255),
                            (int) (c.getGreen() * 255),
                            (int) (c.getBlue() * 255)
                    );
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void wireMouse() {
        canvas.setOnMouseMoved(e -> {
            int tx = (int) (e.getX() / (TILE_SIZE * intScale));
            int ty = (int) (e.getY() / (TILE_SIZE * intScale));
            if (tx != mouseTileX || ty != mouseTileY) {
                mouseTileX = clamp(tx, 0, CONSOLE_W - 1);
                mouseTileY = clamp(ty, 0, CONSOLE_H - 1);
                if (mode == Mode.TARGET_SINGLE || mode == Mode.TARGET_AREA || mode == Mode.LOOK) {
                    targetX = clamp(mouseTileX, 0, MAP_W - 1);
                    targetY = clamp(mouseTileY, 0, MAP_H - 1);
                }
                if (mode != Mode.TITLE) {
                    render();
                }
            }
        });

        canvas.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && (mode == Mode.TARGET_SINGLE || mode == Mode.TARGET_AREA || mode == Mode.LOOK)) {
                int tx = clamp((int) (e.getX() / (TILE_SIZE * intScale)), 0, MAP_W - 1);
                int ty = clamp((int) (e.getY() / (TILE_SIZE * intScale)), 0, MAP_H - 1);
                confirmTarget(tx, ty);
                render();
            }
        });
    }

    private String getNamesAt(int x, int y) {
        if (state == null || !inBounds(x, y) || !state.visible[x][y]) return "";
        List<String> names = new ArrayList<>();
        if (state.player.x == x && state.player.y == y) names.add("Player");
        for (ActorData e : state.enemies) {
            if (e.hp > 0 && e.x == x && e.y == y) names.add(e.name);
        }
        for (ItemData item : state.floorItems) {
            if (item.x == x && item.y == y) names.add(item.name);
        }
        for (Corpse c : state.corpses) {
            if (c.x == x && c.y == y) names.add(c.name);
        }
        return String.join(", ", names);
    }

    private void addMessage(String text, int color) {
        if (!state.messages.isEmpty()) {
            Message last = state.messages.get(state.messages.size() - 1);
            if (last.text.equals(text)) {
                last.count++;
                return;
            }
        }
        state.messages.add(new Message(text, color));
    }

    private static int[] moveDelta(KeyCode code) {
        return switch (code) {
            case UP, NUMPAD8, K -> new int[]{0, -1};
            case DOWN, NUMPAD2, J -> new int[]{0, 1};
            case LEFT, NUMPAD4, H -> new int[]{-1, 0};
            case RIGHT, NUMPAD6, L -> new int[]{1, 0};
            case HOME, NUMPAD7, Y -> new int[]{-1, -1};
            case PAGE_UP, NUMPAD9, U -> new int[]{1, -1};
            case END, NUMPAD1, B -> new int[]{-1, 1};
            case PAGE_DOWN, NUMPAD3, N -> new int[]{1, 1};
            default -> null;
        };
    }

    private static boolean inBounds(int x, int y) {
        return x >= 0 && x < MAP_W && y >= 0 && y < MAP_H;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int idx(int x, int y) {
        return y * CONSOLE_W + x;
    }

    private static int rgb(int r, int g, int b) {
        return (0xFF << 24) | ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
    }

    private static int dimColor(int argb, int div) {
        int r = ((argb >> 16) & 0xFF) / div;
        int g = ((argb >> 8) & 0xFF) / div;
        int b = (argb & 0xFF) / div;
        return rgb(r, g, b);
    }

    // ==================== SERIALIZABLE GAME STATE ====================

    private enum ItemKind {
        HEALTH_POTION,
        CONFUSION_SCROLL,
        FIREBALL_SCROLL,
        LIGHTNING_SCROLL,
        DAGGER,
        SWORD,
        LEATHER_ARMOR,
        CHAIN_MAIL
    }

    private static final class GameState implements Serializable {
        private static final long serialVersionUID = 1L;
        int currentFloor;
        int downstairsX;
        int downstairsY;
        final boolean[][] walkable = new boolean[MAP_W][MAP_H];
        final boolean[][] transparent = new boolean[MAP_W][MAP_H];
        final boolean[][] visible = new boolean[MAP_W][MAP_H];
        final boolean[][] explored = new boolean[MAP_W][MAP_H];
        ActorData player;
        final List<ActorData> enemies = new ArrayList<>();
        final List<ItemData> floorItems = new ArrayList<>();
        final List<Corpse> corpses = new ArrayList<>();
        final List<ItemData> inventory = new ArrayList<>();
        int equippedWeaponIndex = -1;
        int equippedArmorIndex = -1;
        final List<Message> messages = new ArrayList<>();
    }

    private static final class ActorData implements Serializable {
        private static final long serialVersionUID = 1L;
        final String name;
        final char glyph;
        final int color;
        int maxHp;
        int hp;
        int baseDefense;
        int basePower;
        int xpGiven;
        int xp;
        int level;
        int x;
        int y;
        int confusedTurns;

        ActorData(String name, char glyph, int color, int hp, int def, int atk, int xpGiven) {
            this(name, glyph, color, hp, def, atk, xpGiven, 0, 0);
        }

        ActorData(String name, char glyph, int color, int hp, int def, int atk, int xpGiven, int x, int y) {
            this.name = name;
            this.glyph = glyph;
            this.color = color;
            this.maxHp = hp;
            this.hp = hp;
            this.baseDefense = def;
            this.basePower = atk;
            this.xpGiven = xpGiven;
            this.x = x;
            this.y = y;
        }
    }

    private static final class ItemData implements Serializable {
        private static final long serialVersionUID = 1L;
        final ItemKind kind;
        final String name;
        final char glyph;
        final int color;
        final int powerBonus;
        final int defenseBonus;
        int x;
        int y;

        private ItemData(ItemKind kind, String name, char glyph, int color, int powerBonus, int defenseBonus, int x, int y) {
            this.kind = kind;
            this.name = name;
            this.glyph = glyph;
            this.color = color;
            this.powerBonus = powerBonus;
            this.defenseBonus = defenseBonus;
            this.x = x;
            this.y = y;
        }

        static ItemData create(ItemKind kind, int x, int y) {
            return switch (kind) {
                case HEALTH_POTION -> new ItemData(kind, "Health Potion", '!', rgb(127, 0, 255), 0, 0, x, y);
                case CONFUSION_SCROLL -> new ItemData(kind, "Confusion Scroll", '~', rgb(207, 63, 255), 0, 0, x, y);
                case FIREBALL_SCROLL -> new ItemData(kind, "Fireball Scroll", '~', rgb(255, 0, 0), 0, 0, x, y);
                case LIGHTNING_SCROLL -> new ItemData(kind, "Lightning Scroll", '~', rgb(127, 0, 255), 0, 0, x, y);
                case DAGGER -> new ItemData(kind, "Dagger", '/', rgb(0, 191, 255), 2, 0, x, y);
                case SWORD -> new ItemData(kind, "Sword", '/', rgb(0, 191, 255), 4, 0, x, y);
                case LEATHER_ARMOR -> new ItemData(kind, "Leather Armor", '[', rgb(139, 69, 19), 0, 1, x, y);
                case CHAIN_MAIL -> new ItemData(kind, "Chain Mail", '[', rgb(139, 69, 19), 0, 3, x, y);
            };
        }
    }

    private static final class Corpse implements Serializable {
        private static final long serialVersionUID = 1L;
        final int x;
        final int y;
        final String name;

        Corpse(int x, int y, String name) {
            this.x = x;
            this.y = y;
            this.name = name;
        }
    }

    private static final class Message implements Serializable {
        private static final long serialVersionUID = 1L;
        final String text;
        final int color;
        int count = 1;

        Message(String text, int color) {
            this.text = text;
            this.color = color;
        }
    }
}
