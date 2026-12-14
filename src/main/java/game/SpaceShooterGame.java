package game;

import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.AudioClip;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.IntConsumer;

/**
 * Self-contained Space Shooter mini-game cloned into Java/JavaFX for Pocket Change.
 * Uses assets under {@code /assets/space_shooter/} and respects {@link AppSettings}.
 */
public final class SpaceShooterGame {

    private static final String ASSET_BASE = "/assets/space_shooter/";
    private static final Color SPACE_BG = Color.web("#3a2e3f");
    private static final Color SCORE_COLOR = Color.web("#F4F0FF");
    private static final Color PANEL_BG = Color.web("#161124");
    private static final Color BTN_BG = Color.rgb(17, 13, 29, 0.92);
    private static final Color ACCENT = Color.web("#7B61FF");
    private static final Color MINT = Color.web("#5CE6C4");
    private static final Color CORAL = Color.web("#FF6E9C");
    private static final Color GOLD = Color.web("#FFD166");
    private static final Color MUTED = Color.web("#9D95B8");

    private static final double REF_WIDTH = 1100.0;
    private static final double REF_HEIGHT = 640.0;

    private static final double BASE_PLAYER_SPEED = 390.0;
    private static final double MAX_PLAYER_SPEED = 560.0;
    private static final double LASER_SPEED = 900.0;
    private static final double LASER_COOLDOWN_SECONDS = 0.23;
    private static final double EXPLOSION_FPS = 24.0;
    private static final int STAR_COUNT = 28;

    private double playWidth;
    private double playHeight;
    private final AppSettings settings;
    private final IntConsumer onRunFinished;
    private final Runnable onBackToMenu;
    private int highScore;
    private int initialHighScore;
    private final Random random = new Random();

    private final Pane container;
    private final Pane worldLayer;
    private final Pane hudLayer;
    private final Rectangle clipRect;
    private final Set<KeyCode> heldKeys = new HashSet<>();

    private Image playerImage;
    private Image laserImage;
    private Image meteorImage;
    private Image starImage;
    private final List<Image> explosionFrames = new ArrayList<>();
    private Font scoreFont;
    private String fontFamily = "System";

    private AudioClip laserSound;
    private AudioClip explosionSound;
    private AudioClip musicLoop;

    private ImageView playerView;
    private double playerX;
    private double playerY;
    private double playerSpeed = BASE_PLAYER_SPEED;
    private double velX;
    private double velY;
    private double laserCooldown;
    private boolean shootRequested;

    private final List<ImageView> stars = new ArrayList<>();
    private final List<Laser> lasers = new ArrayList<>();
    private final List<Meteor> meteors = new ArrayList<>();
    private final List<Explosion> explosions = new ArrayList<>();

    private double meteorSpawnTimer;
    private double elapsedSeconds;
    private int score;
    private boolean gameOver;
    private boolean disposed;

    private Label scoreLabel;
    private Label bestLabel;
    private StackPane scoreContainer;
    private Pane gameOverOverlay;
    private VBox gameOverCard;

    public SpaceShooterGame(
            double width,
            double height,
            AppSettings settings,
            int highScore,
            IntConsumer onRunFinished,
            Runnable onBackToMenu
    ) {
        this.playWidth = Math.max(320, width);
        this.playHeight = Math.max(240, height);
        this.settings = settings;
        this.highScore = highScore;
        this.initialHighScore = highScore;
        this.onRunFinished = onRunFinished;
        this.onBackToMenu = onBackToMenu;

        this.container = new Pane();
        this.container.setPrefSize(this.playWidth, this.playHeight);
        this.container.setBackground(new Background(new BackgroundFill(SPACE_BG, CornerRadii.EMPTY, Insets.EMPTY)));
        this.container.setCursor(Cursor.NONE);

        this.clipRect = new Rectangle(this.playWidth, this.playHeight);
        this.container.setClip(clipRect);

        this.worldLayer = new Pane();
        this.worldLayer.setPrefSize(this.playWidth, this.playHeight);
        this.hudLayer = new Pane();
        this.hudLayer.setPrefSize(this.playWidth, this.playHeight);
        this.hudLayer.setPickOnBounds(false);

        this.container.getChildren().addAll(worldLayer, hudLayer);

        loadAssets();
        initHud();
        resetGame();
        startMusic();
    }

    public Pane getView() {
        return container;
    }

    public void resize(double width, double height) {
        double nextW = Math.max(320, width);
        double nextH = Math.max(240, height);
        if (Math.abs(nextW - playWidth) < 1 && Math.abs(nextH - playHeight) < 1) {
            return;
        }
        double scaleX = nextW / playWidth;
        double scaleY = nextH / playHeight;
        playWidth = nextW;
        playHeight = nextH;

        container.setPrefSize(playWidth, playHeight);
        worldLayer.setPrefSize(playWidth, playHeight);
        hudLayer.setPrefSize(playWidth, playHeight);
        clipRect.setWidth(playWidth);
        clipRect.setHeight(playHeight);

        for (ImageView star : stars) {
            star.setTranslateX(star.getTranslateX() * scaleX);
            star.setTranslateY(star.getTranslateY() * scaleY);
        }

        playerX = clamp(playerX * scaleX, playerImage.getWidth() / 2.0, playWidth - playerImage.getWidth() / 2.0);
        playerY = clamp(playerY * scaleY, playerImage.getHeight() / 2.0, playHeight - playerImage.getHeight() / 2.0);
        syncPlayerView();

        scoreContainer.setPrefWidth(playWidth);
        scoreContainer.setLayoutY(playHeight - 76);

        if (gameOverOverlay != null && gameOverCard != null) {
            gameOverOverlay.setPrefSize(playWidth, playHeight);
            gameOverCard.setTranslateX((playWidth - gameOverCard.getPrefWidth()) / 2.0);
            gameOverCard.setTranslateY((playHeight - gameOverCard.getPrefHeight()) / 2.0);
        }
    }

    public void onKeyPressed(KeyCode code) {
        if (disposed) {
            return;
        }
        if (code == KeyCode.SPACE) {
            if (!heldKeys.contains(KeyCode.SPACE)) {
                shootRequested = true;
            }
            if (gameOver) {
                resetGame();
                return;
            }
        } else if (code == KeyCode.ENTER && gameOver) {
            resetGame();
            return;
        }
        heldKeys.add(code);
    }

    public void onKeyReleased(KeyCode code) {
        if (disposed) {
            return;
        }
        heldKeys.remove(code);
    }

    public void clearHeldKeys() {
        heldKeys.clear();
        shootRequested = false;
    }

    public int getScore() {
        return score;
    }

    public boolean isGameOver() {
        return gameOver;
    }

    public void restart() {
        resetGame();
    }

    public void setPaused(boolean paused) {
        if (paused) {
            clearHeldKeys();
            container.setCursor(Cursor.DEFAULT);
        } else if (!gameOver) {
            container.setCursor(Cursor.NONE);
        }
        if (musicLoop != null) {
            double vol = (settings.getMasterVolume() / 100.0) * (paused ? 0.05 : 0.16);
            if (vol <= 0.001) {
                musicLoop.stop();
            } else {
                musicLoop.setVolume(vol);
            }
        }
    }

    public void onSettingsChanged() {
        if (musicLoop != null) {
            double vol = (settings.getMasterVolume() / 100.0) * 0.16;
            if (vol <= 0.001) {
                musicLoop.stop();
            } else {
                musicLoop.setVolume(vol);
                if (!musicLoop.isPlaying() && !disposed) {
                    musicLoop.play();
                }
            }
        }
    }

    public void update(double dt) {
        if (disposed || gameOver) {
            return;
        }

        elapsedSeconds += dt;
        int nextScore = (int) ((elapsedSeconds * 1000.0) / 180.0);
        if (nextScore != score) {
            score = nextScore;
            scoreLabel.setText(String.valueOf(score));
            if (score > highScore) {
                highScore = score;
                bestLabel.setText("BEST  " + highScore);
            }
        }

        updatePlayer(dt);
        updateSpawning(dt);
        updateLasers(dt);
        updateMeteors(dt);
        updateExplosions(dt);
        checkCollisions();
    }

    public void dispose() {
        disposed = true;
        heldKeys.clear();
        stopMusic();
    }

    private double speedScale() {
        return Math.max(1.0, Math.min(playWidth / REF_WIDTH, playHeight / REF_HEIGHT));
    }

    private void loadAssets() {
        playerImage = loadImage("images/player.png");
        laserImage = loadImage("images/laser.png");
        meteorImage = loadImage("images/meteor.png");
        starImage = loadImage("images/star.png");

        for (int i = 0; i <= 20; i++) {
            explosionFrames.add(loadImage("images/explosion/" + i + ".png"));
        }

        try (InputStream fontStream = getClass().getResourceAsStream(ASSET_BASE + "images/Oxanium-Bold.ttf")) {
            Font loaded = fontStream != null ? Font.loadFont(fontStream, 32) : null;
            if (loaded != null) {
                scoreFont = loaded;
                fontFamily = loaded.getFamily();
            } else {
                scoreFont = Font.font("System", FontWeight.BOLD, 32);
            }
        } catch (Exception ignored) {
            scoreFont = Font.font("System", FontWeight.BOLD, 32);
        }

        laserSound = loadAudioClip("audio/laser.wav");
        explosionSound = loadAudioClip("audio/explosion.wav");
        musicLoop = loadAudioClip("audio/game_music.wav");
        if (musicLoop != null) {
            musicLoop.setCycleCount(AudioClip.INDEFINITE);
        }
    }

    private Image loadImage(String relativePath) {
        try (InputStream stream = getClass().getResourceAsStream(ASSET_BASE + relativePath)) {
            if (stream == null) {
                throw new IllegalStateException("Missing Space Shooter asset: " + ASSET_BASE + relativePath);
            }
            return new Image(stream);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load Space Shooter asset: " + relativePath, e);
        }
    }

    private AudioClip loadAudioClip(String relativePath) {
        try {
            URL url = getClass().getResource(ASSET_BASE + relativePath);
            return url != null ? new AudioClip(url.toExternalForm()) : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void initHud() {
        scoreLabel = new Label("0");
        scoreLabel.setTextFill(SCORE_COLOR);
        scoreLabel.setFont(scoreFont);
        scoreLabel.setAlignment(Pos.CENTER);

        StackPane scoreBadge = new StackPane(scoreLabel);
        scoreBadge.setMaxWidth(Region.USE_PREF_SIZE);
        scoreBadge.setMaxHeight(Region.USE_PREF_SIZE);
        scoreBadge.setPadding(new Insets(2, 12, 2, 12));
        scoreBadge.setBorder(new Border(new BorderStroke(
                SCORE_COLOR,
                BorderStrokeStyle.SOLID,
                new CornerRadii(10),
                new BorderWidths(4)
        )));

        scoreContainer = new StackPane(scoreBadge);
        scoreContainer.setPrefWidth(playWidth);
        scoreContainer.setLayoutY(playHeight - 76);
        scoreContainer.setAlignment(Pos.CENTER);
        scoreContainer.setMouseTransparent(true);

        bestLabel = new Label("BEST  " + highScore);
        bestLabel.setTextFill(Color.rgb(244, 240, 255, 0.80));
        bestLabel.setFont(Font.font(fontFamily, FontWeight.BOLD, 16));
        bestLabel.setLayoutX(22);
        bestLabel.setLayoutY(16);
        bestLabel.setMouseTransparent(true);

        hudLayer.getChildren().addAll(scoreContainer, bestLabel);
    }

    private void resetGame() {
        worldLayer.getChildren().clear();
        stars.clear();
        lasers.clear();
        meteors.clear();
        explosions.clear();
        heldKeys.clear();

        if (gameOverOverlay != null) {
            hudLayer.getChildren().remove(gameOverOverlay);
            gameOverOverlay = null;
            gameOverCard = null;
        }

        container.setCursor(Cursor.NONE);
        initialHighScore = highScore;

        int starTotal = settings.getGraphicsQuality() == AppSettings.GraphicsQuality.LOW ? 12 : STAR_COUNT;
        for (int i = 0; i < starTotal; i++) {
            ImageView star = new ImageView(starImage);
            star.setManaged(false);
            double cx = 20 + random.nextDouble() * Math.max(1, playWidth - 40);
            double cy = 20 + random.nextDouble() * Math.max(1, playHeight - 40);
            star.setTranslateX(cx - starImage.getWidth() / 2.0);
            star.setTranslateY(cy - starImage.getHeight() / 2.0);
            stars.add(star);
            worldLayer.getChildren().add(star);
        }

        playerView = new ImageView(playerImage);
        playerView.setManaged(false);
        playerX = playWidth / 2.0;
        playerY = playHeight / 2.0;
        playerSpeed = BASE_PLAYER_SPEED * speedScale();
        velX = 0;
        velY = 0;
        laserCooldown = 0;
        shootRequested = false;
        syncPlayerView();
        worldLayer.getChildren().add(playerView);

        meteorSpawnTimer = 0;
        elapsedSeconds = 0;
        score = 0;
        gameOver = false;
        scoreLabel.setText("0");
    }

    private void updatePlayer(double dt) {
        boolean right = heldKeys.contains(KeyCode.RIGHT) || heldKeys.contains(KeyCode.D);
        boolean left = heldKeys.contains(KeyCode.LEFT) || heldKeys.contains(KeyCode.A);
        boolean down = heldKeys.contains(KeyCode.DOWN) || heldKeys.contains(KeyCode.S);
        boolean up = heldKeys.contains(KeyCode.UP) || heldKeys.contains(KeyCode.W);

        double dx = (right ? 1 : 0) - (left ? 1 : 0);
        double dy = (down ? 1 : 0) - (up ? 1 : 0);

        double scale = speedScale();
        double baseSpeed = BASE_PLAYER_SPEED * scale;
        double maxSpeed = MAX_PLAYER_SPEED * scale;

        if (dx != 0 || dy != 0) {
            double len = Math.hypot(dx, dy);
            dx /= len;
            dy /= len;
            playerSpeed = Math.min(maxSpeed, Math.max(baseSpeed, playerSpeed) + 340.0 * scale * dt);
            velX = dx * playerSpeed;
            velY = dy * playerSpeed;
        } else {
            playerSpeed = baseSpeed;
            double damping = Math.exp(-20.0 * dt);
            velX *= damping;
            velY *= damping;
            if (Math.abs(velX) < 1.0) velX = 0;
            if (Math.abs(velY) < 1.0) velY = 0;
        }

        playerX = clamp(playerX + velX * dt, playerImage.getWidth() / 2.0, playWidth - playerImage.getWidth() / 2.0);
        playerY = clamp(playerY + velY * dt, playerImage.getHeight() / 2.0, playHeight - playerImage.getHeight() / 2.0);
        syncPlayerView();

        if (laserCooldown > 0) {
            laserCooldown = Math.max(0, laserCooldown - dt);
        }
        if (shootRequested && laserCooldown <= 0) {
            spawnLaser();
            laserCooldown = LASER_COOLDOWN_SECONDS;
        }
        shootRequested = false;
    }

    private void syncPlayerView() {
        playerView.setTranslateX(playerX - playerImage.getWidth() / 2.0);
        playerView.setTranslateY(playerY - playerImage.getHeight() / 2.0);
    }

    private void spawnLaser() {
        ImageView view = new ImageView(laserImage);
        view.setManaged(false);
        double x = playerX - laserImage.getWidth() / 2.0;
        double y = (playerY - playerImage.getHeight() / 2.0) - laserImage.getHeight();
        view.setTranslateX(x);
        view.setTranslateY(y);
        worldLayer.getChildren().add(view);
        lasers.add(new Laser(view, x, y));
        playSfx(laserSound, 0.25);
    }

    private void updateSpawning(double dt) {
        double spawnInterval = clamp(0.38 * (REF_WIDTH / Math.max(900.0, playWidth)), 0.22, 0.38);
        meteorSpawnTimer += dt;
        while (meteorSpawnTimer >= spawnInterval) {
            meteorSpawnTimer -= spawnInterval;
            spawnMeteor();
        }
    }

    private void spawnMeteor() {
        ImageView view = new ImageView(meteorImage);
        view.setManaged(false);
        double x = random.nextDouble() * playWidth - meteorImage.getWidth() / 2.0;
        double y = -100.0;
        view.setTranslateX(x);
        view.setTranslateY(y);
        worldLayer.getChildren().add(view);

        double speed = (480.0 + random.nextInt(241)) * speedScale();
        double vx = -0.5 + random.nextDouble();
        double vy = 1.0;
        double rotSpeed = 24.0 + random.nextInt(36);
        meteors.add(new Meteor(view, x, y, speed, vx, vy, rotSpeed));
    }

    private void updateLasers(double dt) {
        double laserSpeed = LASER_SPEED * speedScale();
        Iterator<Laser> iterator = lasers.iterator();
        while (iterator.hasNext()) {
            Laser laser = iterator.next();
            laser.y -= laserSpeed * dt;
            laser.view.setTranslateY(laser.y);
            if (laser.y + laserImage.getHeight() < -10) {
                worldLayer.getChildren().remove(laser.view);
                iterator.remove();
            }
        }
    }

    private void updateMeteors(double dt) {
        Iterator<Meteor> iterator = meteors.iterator();
        while (iterator.hasNext()) {
            Meteor meteor = iterator.next();
            meteor.x += meteor.vx * meteor.speed * dt;
            meteor.y += meteor.vy * meteor.speed * dt;
            meteor.rotation += meteor.rotationSpeed * dt;
            meteor.view.setTranslateX(meteor.x);
            meteor.view.setTranslateY(meteor.y);
            meteor.view.setRotate(meteor.rotation);

            if (meteor.y > playHeight + 20) {
                worldLayer.getChildren().remove(meteor.view);
                iterator.remove();
            }
        }
    }

    private void updateExplosions(double dt) {
        double speedMultiplier = settings.isReducedMotion() ? 3.5 : 1.0;
        Iterator<Explosion> iterator = explosions.iterator();
        while (iterator.hasNext()) {
            Explosion explosion = iterator.next();
            explosion.frameIndex += EXPLOSION_FPS * speedMultiplier * dt;
            int idx = (int) explosion.frameIndex;
            if (idx >= explosionFrames.size()) {
                worldLayer.getChildren().remove(explosion.view);
                iterator.remove();
            } else {
                explosion.view.setImage(explosionFrames.get(idx));
            }
        }
    }

    private void checkCollisions() {
        double playerRadius = Math.min(playerImage.getWidth(), playerImage.getHeight()) * 0.36;
        double meteorRadius = Math.min(meteorImage.getWidth(), meteorImage.getHeight()) * 0.40;
        double hitDist = playerRadius + meteorRadius;

        for (Meteor meteor : meteors) {
            double mx = meteor.x + meteorImage.getWidth() / 2.0;
            double my = meteor.y + meteorImage.getHeight() / 2.0;
            if (Math.hypot(playerX - mx, playerY - my) < hitDist) {
                triggerGameOver();
                return;
            }
        }

        Iterator<Laser> laserIter = lasers.iterator();
        while (laserIter.hasNext()) {
            Laser laser = laserIter.next();
            Bounds laserBounds = laser.view.getBoundsInParent();
            boolean hit = false;

            Iterator<Meteor> meteorIter = meteors.iterator();
            while (meteorIter.hasNext()) {
                Meteor meteor = meteorIter.next();
                if (laserBounds.intersects(meteor.view.getBoundsInParent())) {
                    spawnExplosion(laser.x + laserImage.getWidth() / 2.0, laser.y);
                    playSfx(explosionSound, 0.40);

                    worldLayer.getChildren().remove(meteor.view);
                    meteorIter.remove();
                    hit = true;
                    break;
                }
            }

            if (hit) {
                worldLayer.getChildren().remove(laser.view);
                laserIter.remove();
            }
        }
    }

    private void spawnExplosion(double centerX, double centerY) {
        Image first = explosionFrames.get(0);
        ImageView view = new ImageView(first);
        view.setManaged(false);
        view.setTranslateX(centerX - first.getWidth() / 2.0);
        view.setTranslateY(centerY - first.getHeight() / 2.0);
        worldLayer.getChildren().add(view);
        explosions.add(new Explosion(view));
    }

    private void triggerGameOver() {
        gameOver = true;
        heldKeys.clear();
        container.setCursor(Cursor.DEFAULT);
        spawnExplosion(playerX, playerY);
        playSfx(explosionSound, 0.48);
        playerView.setVisible(false);
        if (onRunFinished != null) {
            onRunFinished.accept(score);
        }

        boolean newRecord = score > 0 && score > initialHighScore;

        Pane shade = new Pane();
        shade.setPrefSize(playWidth, playHeight);
        shade.setBackground(new Background(new BackgroundFill(Color.rgb(8, 6, 16, 0.78), CornerRadii.EMPTY, Insets.EMPTY)));

        VBox card = new VBox(14);
        card.setAlignment(Pos.CENTER);
        card.setPrefSize(420, 270);
        card.setPadding(new Insets(28));
        card.setBackground(new Background(new BackgroundFill(PANEL_BG, CornerRadii.EMPTY, Insets.EMPTY)));
        card.setBorder(new Border(new BorderStroke(CORAL, BorderStrokeStyle.SOLID, CornerRadii.EMPTY, new BorderWidths(2))));
        card.setTranslateX((playWidth - 420) / 2.0);
        card.setTranslateY((playHeight - 270) / 2.0);

        StackPane titleStack = new StackPane();
        Label shadow = new Label("SHIP DESTROYED");
        shadow.setTextFill(Color.web("#3A152B"));
        shadow.setFont(Font.font(fontFamily, FontWeight.BOLD, 30));
        shadow.setTranslateX(3);
        shadow.setTranslateY(3);
        Label overTitle = new Label("SHIP DESTROYED");
        overTitle.setTextFill(CORAL);
        overTitle.setFont(Font.font(fontFamily, FontWeight.BOLD, 30));
        titleStack.getChildren().addAll(shadow, overTitle);

        Label scoreLine = new Label("SCORE  " + score + "     •     BEST  " + highScore);
        scoreLine.setTextFill(newRecord ? GOLD : SCORE_COLOR);
        scoreLine.setFont(Font.font(fontFamily, FontWeight.BOLD, 17));

        Label statusLine = new Label(newRecord ? "★  NEW HIGH SCORE SAVED  ★" : "PRESS SPACE TO RETRY   •   ESC FOR MENU");
        statusLine.setTextFill(newRecord ? GOLD : MUTED);
        statusLine.setFont(Font.font(fontFamily, FontWeight.BOLD, 12));

        HBox buttons = new HBox(12);
        buttons.setAlignment(Pos.CENTER);
        VBox.setMargin(buttons, new Insets(10, 0, 0, 0));

        Button retry = deathButton("▶  PLAY AGAIN", MINT, Color.web("#111D1A"), MINT, 172);
        retry.setOnAction(e -> resetGame());

        Button back = deathButton("←  BACK", BTN_BG, SCORE_COLOR, ACCENT, 148);
        back.setOnAction(e -> {
            if (onBackToMenu != null) {
                onBackToMenu.run();
            }
        });

        buttons.getChildren().addAll(retry, back);
        card.getChildren().addAll(titleStack, scoreLine, statusLine, buttons);
        shade.getChildren().add(card);
        gameOverOverlay = shade;
        gameOverCard = card;
        hudLayer.getChildren().add(shade);
    }

    private Button deathButton(String text, Color bg, Color fg, Color border, double width) {
        Button button = new Button(text);
        button.setPrefSize(width, 42);
        button.setFont(Font.font(fontFamily, FontWeight.BOLD, 13));
        button.setTextFill(fg);
        button.setBackground(new Background(new BackgroundFill(bg, CornerRadii.EMPTY, Insets.EMPTY)));
        button.setBorder(new Border(new BorderStroke(border, BorderStrokeStyle.SOLID, CornerRadii.EMPTY, new BorderWidths(2))));
        button.setStyle("-fx-cursor: hand;");
        button.setFocusTraversable(false);
        return button;
    }

    private void startMusic() {
        if (musicLoop == null) {
            return;
        }
        double vol = (settings.getMasterVolume() / 100.0) * 0.16;
        if (vol > 0.001) {
            musicLoop.setVolume(vol);
            musicLoop.play();
        }
    }

    private void stopMusic() {
        if (musicLoop != null) {
            musicLoop.stop();
        }
    }

    private void playSfx(AudioClip clip, double relativeGain) {
        if (clip == null || settings.getMasterVolume() <= 0) {
            return;
        }
        double vol = (settings.getMasterVolume() / 100.0) * relativeGain;
        clip.play(vol);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static final class Laser {
        final ImageView view;
        final double x;
        double y;

        Laser(ImageView view, double x, double y) {
            this.view = view;
            this.x = x;
            this.y = y;
        }
    }

    private static final class Meteor {
        final ImageView view;
        double x;
        double y;
        final double speed;
        final double vx;
        final double vy;
        final double rotationSpeed;
        double rotation;

        Meteor(ImageView view, double x, double y, double speed, double vx, double vy, double rotationSpeed) {
            this.view = view;
            this.x = x;
            this.y = y;
            this.speed = speed;
            this.vx = vx;
            this.vy = vy;
            this.rotationSpeed = rotationSpeed;
        }
    }

    private static final class Explosion {
        final ImageView view;
        double frameIndex;

        Explosion(ImageView view) {
            this.view = view;
        }
    }
}
