package game;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Properties;

/**
 * Persists user settings and 3 arcade save slots under {@code ~/.pocket-change/save.properties}.
 */
public final class SaveManager {

    public static final int SLOT_COUNT = 3;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Path saveFile;
    private final Properties props = new Properties();
    private int activeSlot = 1;

    public SaveManager() {
        this.saveFile = Path.of(System.getProperty("user.home"), ".pocket-change", "save.properties");
        load();
    }

    public int getActiveSlot() {
        return activeSlot;
    }

    public void setActiveSlot(int slot) {
        if (slot >= 1 && slot <= SLOT_COUNT) {
            this.activeSlot = slot;
            props.setProperty("activeSlot", String.valueOf(slot));
            save();
        }
    }

    public SaveSlot getSlot(int slot) {
        String prefix = "slot" + slot + ".";
        boolean used = Boolean.parseBoolean(props.getProperty(prefix + "used", "false"));
        int highScore = parseInt(props.getProperty(prefix + "highScore"), 0);
        int lastScore = parseInt(props.getProperty(prefix + "lastScore"), 0);
        int runs = parseInt(props.getProperty(prefix + "runs"), 0);
        String updatedAt = props.getProperty(prefix + "updatedAt", "—");
        return new SaveSlot(slot, used, highScore, lastScore, runs, updatedAt);
    }

    public void recordSpaceShooterRun(int score) {
        String prefix = "slot" + activeSlot + ".";
        int prevHigh = parseInt(props.getProperty(prefix + "highScore"), 0);
        int prevRuns = parseInt(props.getProperty(prefix + "runs"), 0);

        props.setProperty(prefix + "used", "true");
        props.setProperty(prefix + "highScore", String.valueOf(Math.max(prevHigh, score)));
        props.setProperty(prefix + "lastScore", String.valueOf(score));
        props.setProperty(prefix + "runs", String.valueOf(prevRuns + 1));
        props.setProperty(prefix + "updatedAt", LocalDateTime.now().format(DATE_FORMAT));
        save();
    }

    public void clearSlot(int slot) {
        String prefix = "slot" + slot + ".";
        props.remove(prefix + "used");
        props.remove(prefix + "highScore");
        props.remove(prefix + "lastScore");
        props.remove(prefix + "runs");
        props.remove(prefix + "updatedAt");
        props.remove(prefix + "pong.player");
        props.remove(prefix + "pong.opponent");
        props.remove(prefix + "roguelike.data");
        props.remove(prefix + "roguelike.floor");
        props.remove(prefix + "roguelike.bestFloor");
        save();
    }

    public int getActiveHighScore() {
        return getSlot(activeSlot).highScore();
    }

    public int getPongPlayerScore() {
        return parseInt(props.getProperty("slot" + activeSlot + ".pong.player"), 0);
    }

    public int getPongOpponentScore() {
        return parseInt(props.getProperty("slot" + activeSlot + ".pong.opponent"), 0);
    }

    public void savePongScore(int playerScore, int opponentScore) {
        String prefix = "slot" + activeSlot + ".";
        props.setProperty(prefix + "used", "true");
        props.setProperty(prefix + "pong.player", String.valueOf(playerScore));
        props.setProperty(prefix + "pong.opponent", String.valueOf(opponentScore));
        props.setProperty(prefix + "updatedAt", LocalDateTime.now().format(DATE_FORMAT));
        save();
    }

    public boolean hasRoguelikeSave() {
        String data = props.getProperty("slot" + activeSlot + ".roguelike.data", "");
        return !data.isEmpty();
    }

    public String getRoguelikeSaveData() {
        return props.getProperty("slot" + activeSlot + ".roguelike.data", "");
    }

    public int getRoguelikeBestFloor() {
        return parseInt(props.getProperty("slot" + activeSlot + ".roguelike.bestFloor"), 0);
    }

    public int getRoguelikeCurrentFloor() {
        return parseInt(props.getProperty("slot" + activeSlot + ".roguelike.floor"), 0);
    }

    public void saveRoguelikeState(String encodedState, int currentFloor) {
        String prefix = "slot" + activeSlot + ".";
        int prevBest = parseInt(props.getProperty(prefix + "roguelike.bestFloor"), 0);
        props.setProperty(prefix + "used", "true");
        props.setProperty(prefix + "roguelike.data", encodedState);
        props.setProperty(prefix + "roguelike.floor", String.valueOf(currentFloor));
        props.setProperty(prefix + "roguelike.bestFloor", String.valueOf(Math.max(prevBest, currentFloor)));
        props.setProperty(prefix + "updatedAt", LocalDateTime.now().format(DATE_FORMAT));
        save();
    }

    public void clearRoguelikeRun() {
        String prefix = "slot" + activeSlot + ".";
        props.remove(prefix + "roguelike.data");
        props.remove(prefix + "roguelike.floor");
        save();
    }

    public void applySavedSettings(AppSettings settings) {
        int volume = parseInt(props.getProperty("settings.volume"), settings.getMasterVolume());
        int fps = parseInt(props.getProperty("settings.fps"), settings.getFrameRate());
        String gfx = props.getProperty("settings.graphics", settings.getGraphicsQuality().name());
        boolean reduced = Boolean.parseBoolean(props.getProperty("settings.reducedMotion", String.valueOf(settings.isReducedMotion())));

        settings.adjustVolume(volume - settings.getMasterVolume());
        while (settings.getFrameRate() != fps && (fps == 30 || fps == 60 || fps == 120)) {
            settings.cycleFrameRate();
        }
        try {
            AppSettings.GraphicsQuality target = AppSettings.GraphicsQuality.valueOf(gfx);
            while (settings.getGraphicsQuality() != target) {
                settings.cycleGraphicsQuality();
            }
        } catch (IllegalArgumentException ignored) {
        }
        if (settings.isReducedMotion() != reduced) {
            settings.toggleReducedMotion();
        }
    }

    public void saveSettings(AppSettings settings) {
        props.setProperty("settings.volume", String.valueOf(settings.getMasterVolume()));
        props.setProperty("settings.fps", String.valueOf(settings.getFrameRate()));
        props.setProperty("settings.graphics", settings.getGraphicsQuality().name());
        props.setProperty("settings.reducedMotion", String.valueOf(settings.isReducedMotion()));
        save();
    }

    private void load() {
        if (!Files.exists(saveFile)) {
            return;
        }
        try (InputStream in = Files.newInputStream(saveFile)) {
            props.load(in);
            activeSlot = Math.max(1, Math.min(SLOT_COUNT, parseInt(props.getProperty("activeSlot"), 1)));
        } catch (IOException ignored) {
        }
    }

    private void save() {
        try {
            Files.createDirectories(saveFile.getParent());
            try (OutputStream out = Files.newOutputStream(saveFile)) {
                props.store(out, "Pocket Change Save Data");
            }
        } catch (IOException ignored) {
        }
    }

    private static int parseInt(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    public record SaveSlot(int slotNumber, boolean used, int highScore, int lastScore, int runs, String updatedAt) {
    }
}
