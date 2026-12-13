package game;

import java.util.ArrayList;
import java.util.List;

/** Shared settings for the Pocket Change library and every game. */
public final class AppSettings {

    public enum GraphicsQuality {
        LOW("Low"),
        MEDIUM("Medium"),
        HIGH("High");

        private final String label;

        GraphicsQuality(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public GraphicsQuality next() {
            return switch (this) {
                case LOW -> MEDIUM;
                case MEDIUM -> HIGH;
                case HIGH -> LOW;
            };
        }
    }

    private final List<Runnable> changeListeners = new ArrayList<>();
    private int masterVolume = 70;
    private int frameRate = 60;
    private GraphicsQuality graphicsQuality = GraphicsQuality.HIGH;
    private boolean reducedMotion;

    public int getMasterVolume() {
        return masterVolume;
    }

    public void adjustVolume(int amount) {
        masterVolume = Math.max(0, Math.min(100, masterVolume + amount));
        notifyChanged();
    }

    public int getFrameRate() {
        return frameRate;
    }

    public void cycleFrameRate() {
        frameRate = switch (frameRate) {
            case 30 -> 60;
            case 60 -> 120;
            default -> 30;
        };
        notifyChanged();
    }

    public GraphicsQuality getGraphicsQuality() {
        return graphicsQuality;
    }

    public void cycleGraphicsQuality() {
        graphicsQuality = graphicsQuality.next();
        notifyChanged();
    }

    public boolean isReducedMotion() {
        return reducedMotion;
    }

    public void toggleReducedMotion() {
        reducedMotion = !reducedMotion;
        notifyChanged();
    }

    public void addChangeListener(Runnable listener) {
        changeListeners.add(listener);
    }

    public String compactDescription() {
        return "VOL " + masterVolume + "%   |   " + frameRate + " FPS   |   " + graphicsQuality.label();
    }

    private void notifyChanged() {
        for (Runnable listener : List.copyOf(changeListeners)) {
            listener.run();
        }
    }
}
