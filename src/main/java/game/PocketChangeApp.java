package game;

import com.almasb.fxgl.app.GameApplication;
import com.almasb.fxgl.app.GameSettings;
import com.almasb.fxgl.dsl.FXGL;
import com.almasb.fxgl.input.UserAction;
import javafx.animation.FadeTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.util.Duration;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pocket Change arcade launcher with pixel-art menus, save slots, options,
 * game selector, and an in-game ESC pause menu for Space Shooter.
 */
public final class PocketChangeApp extends GameApplication {

    private enum ScreenState {
        MAIN_MENU,
        GAME_SELECTOR,
        SAVES,
        OPTIONS,
        PLAYING
    }

    private static final Color INK = Color.web("#F4F0FF");
    private static final Color MUTED = Color.web("#9D95B8");
    private static final Color PANEL = Color.rgb(17, 13, 29, 0.88);
    private static final Color PANEL_SOLID = Color.web("#161124");
    private static final Color ACCENT = Color.web("#7B61FF");
    private static final Color MINT = Color.web("#5CE6C4");
    private static final Color CORAL = Color.web("#FF6E9C");
    private static final Color GOLD = Color.web("#FFD166");

    private final AppSettings sharedSettings = new AppSettings();
    private final SaveManager saveManager = new SaveManager();
    private final Random random = new Random();

    private double viewWidth = 1280;
    private double viewHeight = 720;
    private Pane root;

    private ScreenState screenState = ScreenState.MAIN_MENU;
    private boolean paused;
    private boolean optionsInPause;
    private Pane pauseOverlay;
    private Pane optionsOverlay;
    private double frameAccumulator;

    private SpaceShooterGame spaceShooter;
    private Button pauseCornerButton;

    private Image menuBgImage;
    private Image playerPreviewImage;
    private Image meteorPreviewImage;
    private Image starPreviewImage;
    private String fontFamily = "System";

    private final List<MenuStar> menuStars = new ArrayList<>();
    private ImageView previewShip;
    private ImageView previewMeteor;
    private double previewTime;

    @Override
    protected void initSettings(GameSettings settings) {
        settings.setTitle("Pocket Change");
        settings.setVersion("0.2.0");
        settings.setWidth(1280);
        settings.setHeight(720);
        settings.setFullScreenAllowed(true);
        settings.setFullScreenFromStart(true);
        settings.setManualResizeEnabled(true);
        settings.setPreserveResizeRatio(false);
        settings.setScaleAffectedOnResize(false);
        settings.setIntroEnabled(false);
        settings.setMainMenuEnabled(false);
        settings.setGameMenuEnabled(false);
    }

    @Override
    protected void initGame() {
        saveManager.applySavedSettings(sharedSettings);
        sharedSettings.addChangeListener(() -> {
            saveManager.saveSettings(sharedSettings);
            if (spaceShooter != null) {
                spaceShooter.onSettingsChanged();
            }
        });

        loadUiAssets();

        double sceneW = FXGL.getGameScene().getRoot().getWidth();
        double sceneH = FXGL.getGameScene().getRoot().getHeight();
        viewWidth = sceneW > 100 ? sceneW : FXGL.getAppWidth();
        viewHeight = sceneH > 100 ? sceneH : FXGL.getAppHeight();

        root = new Pane();
        root.setPrefSize(viewWidth, viewHeight);
        FXGL.getGameScene().addUINode(root);

        FXGL.getGameScene().getRoot().widthProperty().addListener((obs, oldVal, newVal) ->
                onViewportResized(newVal.doubleValue(), FXGL.getGameScene().getRoot().getHeight()));
        FXGL.getGameScene().getRoot().heightProperty().addListener((obs, oldVal, newVal) ->
                onViewportResized(FXGL.getGameScene().getRoot().getWidth(), newVal.doubleValue()));

        FXGL.getGameScene().getRoot().addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (screenState == ScreenState.PLAYING && spaceShooter != null && !paused) {
                KeyCode code = event.getCode();
                if (isSpaceShooterKey(code)) {
                    spaceShooter.onKeyPressed(code);
                    event.consume();
                }
            }
        });

        FXGL.getGameScene().getRoot().addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if (screenState == ScreenState.PLAYING && spaceShooter != null && !paused) {
                KeyCode code = event.getCode();
                if (isSpaceShooterKey(code)) {
                    spaceShooter.onKeyReleased(code);
                    event.consume();
                }
            }
        });
    }

    @Override
    protected void initUI() {
        showMainMenu();
    }

    @Override
    protected void initInput() {
        FXGL.getInput().addAction(new UserAction("Toggle Pause / Back") {
            @Override
            protected void onActionBegin() {
                handleEscape();
            }
        }, KeyCode.ESCAPE);

        FXGL.getInput().addAction(new UserAction("Quick Options") {
            @Override
            protected void onActionBegin() {
                if (screenState == ScreenState.PLAYING) {
                    if (!paused) {
                        openPauseMenu();
                    }
                    if (!optionsInPause) {
                        openOptionsOverlay();
                    }
                } else if (screenState != ScreenState.OPTIONS) {
                    showOptionsScreen();
                }
            }
        }, KeyCode.F1);
    }

    @Override
    protected void onUpdate(double tpf) {
        double dt;
        if (sharedSettings.getFrameRate() <= 30) {
            frameAccumulator += tpf;
            double frameInterval = 1.0 / 30.0;
            if (frameAccumulator < frameInterval) {
                return;
            }
            dt = Math.min(frameAccumulator, 0.1);
            frameAccumulator = 0;
        } else {
            frameAccumulator = 0;
            dt = Math.min(tpf, 0.05);
        }

        if (screenState == ScreenState.PLAYING) {
            if (spaceShooter != null && !paused) {
                spaceShooter.update(dt);
            }
        } else {
            animateMenuBackdrop(dt);
        }
    }

    private void handleEscape() {
        if (optionsInPause) {
            closeOptionsOverlay();
            return;
        }
        if (screenState == ScreenState.PLAYING) {
            if (paused) {
                closePauseMenu();
            } else {
                openPauseMenu();
            }
        } else if (screenState != ScreenState.MAIN_MENU) {
            showMainMenu();
        }
    }

    private void onViewportResized(double newWidth, double newHeight) {
        if (newWidth <= 100 || newHeight <= 100) {
            return;
        }
        if (Math.abs(newWidth - viewWidth) < 1 && Math.abs(newHeight - viewHeight) < 1) {
            return;
        }
        viewWidth = newWidth;
        viewHeight = newHeight;
        if (root == null) {
            return;
        }
        root.setPrefSize(viewWidth, viewHeight);

        if (screenState == ScreenState.PLAYING && spaceShooter != null) {
            spaceShooter.resize(viewWidth, viewHeight);
            if (pauseCornerButton != null) {
                pauseCornerButton.setTranslateX(viewWidth - 134);
            }
            if (paused) {
                boolean hadOptions = optionsInPause;
                closePauseMenu();
                openPauseMenu();
                if (hadOptions) {
                    openOptionsOverlay();
                }
            }
            return;
        }

        switch (screenState) {
            case MAIN_MENU -> showMainMenu();
            case GAME_SELECTOR -> showGameSelector();
            case SAVES -> showSavesScreen();
            case OPTIONS -> showOptionsScreen();
            case PLAYING -> { }
        }
    }

    // ==================== MAIN MENU ====================

    private void showMainMenu() {
        cleanupGame();
        screenState = ScreenState.MAIN_MENU;
        root.getChildren().clear();
        installMenuBackdrop();

        SaveManager.SaveSlot active = saveManager.getSlot(saveManager.getActiveSlot());

        VBox container = new VBox(28);
        container.setAlignment(Pos.CENTER_LEFT);
        container.setPrefWidth(540);
        container.setTranslateX(Math.max(64, viewWidth * 0.10));
        container.setTranslateY(Math.max(60, (viewHeight - 470) / 2.0));

        Label tag = pixelLabel("ARCADE SYSTEM  •  SLOT " + active.slotNumber() + "  •  BEST " + active.highScore(), MINT, 13, true);

        StackPane titleStack = new StackPane();
        titleStack.setAlignment(Pos.CENTER_LEFT);
        Label shadow = pixelLabel("POCKET CHANGE", Color.web("#2B1E4A"), 56, true);
        shadow.setTranslateX(4);
        shadow.setTranslateY(4);
        Label title = pixelLabel("POCKET CHANGE", INK, 56, true);
        titleStack.getChildren().addAll(shadow, title);

        Label subtitle = pixelLabel("PIXEL ARCADE COLLECTION", MUTED, 15, false);

        VBox menuList = new VBox(10);
        menuList.setPadding(new Insets(12, 0, 0, 0));
        menuList.getChildren().addAll(
                arcadeMenuButton("PLAY", MINT, this::showGameSelector),
                arcadeMenuButton("SAVES", ACCENT, this::showSavesScreen),
                arcadeMenuButton("OPTIONS", GOLD, this::showOptionsScreen),
                arcadeMenuButton("QUIT", CORAL, () -> FXGL.getGameController().exit())
        );

        Label footer = pixelLabel("F1 OPTIONS   •   ESC BACK / PAUSE", MUTED, 12, false);
        VBox.setMargin(footer, new Insets(16, 0, 0, 0));

        container.getChildren().addAll(tag, titleStack, subtitle, menuList, footer);
        root.getChildren().add(container);
        fadeInNode(container);
    }

    // ==================== GAME SELECTOR ====================

    private void showGameSelector() {
        cleanupGame();
        screenState = ScreenState.GAME_SELECTOR;
        root.getChildren().clear();
        installMenuBackdrop();

        double contentW = Math.min(1040, viewWidth - 96);
        double leftX = (viewWidth - contentW) / 2.0;
        double topY = Math.max(48, (viewHeight - 540) / 2.0);

        HBox topBar = new HBox(16);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPrefWidth(contentW);
        topBar.setTranslateX(leftX);
        topBar.setTranslateY(topY);

        Button backBtn = pixelButton("← MENU", PANEL_SOLID, INK, ACCENT, 120, 36);
        backBtn.setOnAction(e -> showMainMenu());
        Label heading = pixelLabel("SELECT GAME", INK, 28, true);
        topBar.getChildren().addAll(backBtn, heading);

        HBox body = new HBox(24);
        body.setTranslateX(leftX);
        body.setTranslateY(topY + 64);
        body.setPrefSize(contentW, 430);

        // Left: Game List
        VBox gameList = new VBox(10);
        gameList.setPrefWidth(310);
        gameList.setPadding(new Insets(18));
        gameList.setBackground(new Background(new BackgroundFill(PANEL, CornerRadii.EMPTY, Insets.EMPTY)));
        gameList.setBorder(pixelBorder(ACCENT, 2));

        Label listLabel = pixelLabel("INSTALLED CARTRIDGES", MUTED, 12, true);
        Button spaceBtn = pixelButton("▶  SPACE SHOOTER", Color.web("#261D42"), MINT, MINT, 270, 48);
        spaceBtn.setAlignment(Pos.CENTER_LEFT);
        spaceBtn.setOnAction(e -> launchSpaceShooter());

        Label moreHint = pixelLabel("MORE GAMES COMING SOON...", Color.rgb(157, 149, 184, 0.55), 11, false);
        VBox.setMargin(moreHint, new Insets(18, 0, 0, 0));
        gameList.getChildren().addAll(listLabel, spaceBtn, moreHint);

        // Right: Cartridge Preview & Details
        VBox detailPane = new VBox(16);
        detailPane.setPrefWidth(contentW - 334);
        detailPane.setPadding(new Insets(22));
        detailPane.setBackground(new Background(new BackgroundFill(PANEL, CornerRadii.EMPTY, Insets.EMPTY)));
        detailPane.setBorder(pixelBorder(MINT, 2));

        Pane previewBox = new Pane();
        previewBox.setPrefSize(contentW - 378, 200);
        previewBox.setBackground(new Background(new BackgroundFill(Color.web("#3a2e3f"), CornerRadii.EMPTY, Insets.EMPTY)));
        previewBox.setBorder(pixelBorder(Color.web("#5B4A68"), 2));
        Rectangle previewClip = new Rectangle(contentW - 378, 200);
        previewBox.setClip(previewClip);

        if (starPreviewImage != null) {
            for (int i = 0; i < 10; i++) {
                ImageView s = new ImageView(starPreviewImage);
                s.setTranslateX(24 + ((i * 89) % Math.max(80, (int) (contentW - 430))));
                s.setTranslateY(16 + ((i * 53) % 150));
                s.setOpacity(0.75);
                previewBox.getChildren().add(s);
            }
        }
        if (playerPreviewImage != null) {
            previewShip = new ImageView(playerPreviewImage);
            previewShip.setTranslateX((contentW - 378) * 0.28);
            previewShip.setTranslateY(65);
            previewBox.getChildren().add(previewShip);
        }
        if (meteorPreviewImage != null) {
            previewMeteor = new ImageView(meteorPreviewImage);
            previewMeteor.setTranslateX((contentW - 378) * 0.66);
            previewMeteor.setTranslateY(55);
            previewBox.getChildren().add(previewMeteor);
        }

        SaveManager.SaveSlot slot = saveManager.getSlot(saveManager.getActiveSlot());
        Label gameTitle = pixelLabel("SPACE SHOOTER", INK, 26, true);
        Label stats = pixelLabel("SLOT " + slot.slotNumber() + "   •   HIGH SCORE: " + slot.highScore() + "   •   RUNS: " + slot.runs(), GOLD, 13, true);
        Label desc = pixelLabel("Pilot your starfighter through an endless meteor storm. Blast rocks, rack up survival points, and chase a new high score.", MUTED, 13, false);
        desc.setWrapText(true);
        Label controls = pixelLabel("CONTROLS:   WASD / ARROWS TO FLY   •   SPACE TO FIRE   •   ESC TO PAUSE", INK, 12, true);

        Button launch = pixelButton("LAUNCH SPACE SHOOTER", MINT, Color.web("#111D1A"), MINT, 260, 44);
        launch.setOnAction(e -> launchSpaceShooter());

        detailPane.getChildren().addAll(previewBox, gameTitle, stats, desc, controls, launch);
        body.getChildren().addAll(gameList, detailPane);
        root.getChildren().addAll(topBar, body);
        fadeInNode(body);
    }

    // ==================== SAVES SCREEN ====================

    private void showSavesScreen() {
        cleanupGame();
        screenState = ScreenState.SAVES;
        root.getChildren().clear();
        installMenuBackdrop();

        double contentW = Math.min(860, viewWidth - 96);
        double leftX = (viewWidth - contentW) / 2.0;
        double topY = Math.max(48, (viewHeight - 500) / 2.0);

        HBox topBar = new HBox(16);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setTranslateX(leftX);
        topBar.setTranslateY(topY);

        Button back = pixelButton("← MENU", PANEL_SOLID, INK, ACCENT, 120, 36);
        back.setOnAction(e -> showMainMenu());
        Label heading = pixelLabel("SAVE SLOTS", INK, 28, true);
        topBar.getChildren().addAll(back, heading);

        VBox slotList = new VBox(14);
        slotList.setPrefWidth(contentW);
        slotList.setTranslateX(leftX);
        slotList.setTranslateY(topY + 66);

        for (int i = 1; i <= SaveManager.SLOT_COUNT; i++) {
            final int slotIndex = i;
            SaveManager.SaveSlot slot = saveManager.getSlot(i);
            boolean isActive = saveManager.getActiveSlot() == i;

            HBox row = new HBox(16);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(18, 22, 18, 22));
            row.setBackground(new Background(new BackgroundFill(PANEL, CornerRadii.EMPTY, Insets.EMPTY)));
            row.setBorder(pixelBorder(isActive ? MINT : ACCENT, isActive ? 2 : 1));

            VBox info = new VBox(4);
            info.setPrefWidth(contentW - 310);
            String titleText = "SLOT " + slotIndex + (isActive ? "   [ACTIVE]" : "");
            Label slotTitle = pixelLabel(titleText, isActive ? MINT : INK, 18, true);
            String details = slot.used()
                    ? "HIGH SCORE: " + slot.highScore() + "   •   LAST: " + slot.lastScore() + "   •   RUNS: " + slot.runs() + "   •   " + slot.updatedAt()
                    : "EMPTY SLOT — READY FOR NEW RUNS";
            Label slotMeta = pixelLabel(details, MUTED, 12, false);
            info.getChildren().addAll(slotTitle, slotMeta);

            Button selectBtn = pixelButton(isActive ? "SELECTED" : "LOAD SLOT", isActive ? MINT : PANEL_SOLID, isActive ? Color.web("#111D1A") : INK, MINT, 130, 36);
            selectBtn.setDisable(isActive);
            selectBtn.setOnAction(e -> {
                saveManager.setActiveSlot(slotIndex);
                showSavesScreen();
            });

            Button clearBtn = pixelButton("CLEAR", PANEL_SOLID, CORAL, CORAL, 96, 36);
            clearBtn.setDisable(!slot.used());
            clearBtn.setOnAction(e -> {
                saveManager.clearSlot(slotIndex);
                showSavesScreen();
            });

            row.getChildren().addAll(info, selectBtn, clearBtn);
            slotList.getChildren().add(row);
        }

        root.getChildren().addAll(topBar, slotList);
        fadeInNode(slotList);
    }

    // ==================== OPTIONS SCREEN ====================

    private void showOptionsScreen() {
        cleanupGame();
        screenState = ScreenState.OPTIONS;
        root.getChildren().clear();
        installMenuBackdrop();

        double contentW = Math.min(620, viewWidth - 96);
        double leftX = (viewWidth - contentW) / 2.0;
        double topY = Math.max(48, (viewHeight - 480) / 2.0);

        HBox topBar = new HBox(16);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setTranslateX(leftX);
        topBar.setTranslateY(topY);

        Button back = pixelButton("← MENU", PANEL_SOLID, INK, ACCENT, 120, 36);
        back.setOnAction(e -> showMainMenu());
        Label heading = pixelLabel("OPTIONS", INK, 28, true);
        topBar.getChildren().addAll(back, heading);

        VBox panel = buildOptionsPanel(contentW, false);
        panel.setTranslateX(leftX);
        panel.setTranslateY(topY + 66);

        root.getChildren().addAll(topBar, panel);
        fadeInNode(panel);
    }

    private VBox buildOptionsPanel(double width, boolean inOverlay) {
        VBox panel = new VBox(12);
        panel.setPrefWidth(width);
        panel.setPadding(new Insets(24));
        panel.setBackground(new Background(new BackgroundFill(PANEL_SOLID, CornerRadii.EMPTY, Insets.EMPTY)));
        panel.setBorder(pixelBorder(ACCENT, 2));

        if (inOverlay) {
            HBox header = new HBox();
            header.setAlignment(Pos.CENTER_LEFT);
            Label title = pixelLabel("OPTIONS", INK, 22, true);
            Pane spacer = new Pane();
            spacer.setPrefWidth(Math.max(20, width - 250));
            Button close = pixelButton("BACK", PANEL, INK, CORAL, 96, 32);
            close.setOnAction(e -> closeOptionsOverlay());
            header.getChildren().addAll(title, spacer, close);
            panel.getChildren().add(header);
        }

        double btnW = width - 48;
        Button volume = pixelButton("MASTER VOLUME      " + sharedSettings.getMasterVolume() + "%", PANEL, INK, ACCENT, btnW, 44);
        Button fps = pixelButton("FRAME LIMIT          " + sharedSettings.getFrameRate() + " FPS", PANEL, INK, ACCENT, btnW, 44);
        Button graphics = pixelButton("GRAPHICS               " + sharedSettings.getGraphicsQuality().label().toUpperCase(), PANEL, INK, ACCENT, btnW, 44);
        Button motion = pixelButton("REDUCED MOTION    " + (sharedSettings.isReducedMotion() ? "ON" : "OFF"), PANEL, INK, ACCENT, btnW, 44);
        Button fullscreen = pixelButton("FULLSCREEN           " + (FXGL.getPrimaryStage().isFullScreen() ? "ON" : "OFF"), PANEL, INK, MINT, btnW, 44);

        for (Button b : List.of(volume, fps, graphics, motion, fullscreen)) {
            b.setAlignment(Pos.CENTER_LEFT);
        }

        volume.setOnAction(e -> {
            sharedSettings.adjustVolume(sharedSettings.getMasterVolume() >= 100 ? -100 : 10);
            volume.setText("MASTER VOLUME      " + sharedSettings.getMasterVolume() + "%");
        });
        fps.setOnAction(e -> {
            sharedSettings.cycleFrameRate();
            fps.setText("FRAME LIMIT          " + sharedSettings.getFrameRate() + " FPS");
        });
        graphics.setOnAction(e -> {
            sharedSettings.cycleGraphicsQuality();
            graphics.setText("GRAPHICS               " + sharedSettings.getGraphicsQuality().label().toUpperCase());
        });
        motion.setOnAction(e -> {
            sharedSettings.toggleReducedMotion();
            motion.setText("REDUCED MOTION    " + (sharedSettings.isReducedMotion() ? "ON" : "OFF"));
        });
        fullscreen.setOnAction(e -> {
            boolean next = !FXGL.getPrimaryStage().isFullScreen();
            FXGL.getPrimaryStage().setFullScreen(next);
            fullscreen.setText("FULLSCREEN           " + (next ? "ON" : "OFF"));
        });

        panel.getChildren().addAll(volume, fps, graphics, motion, fullscreen);
        return panel;
    }

    // ==================== GAMEPLAY & ESC PAUSE MENU ====================

    private void launchSpaceShooter() {
        cleanupGame();
        screenState = ScreenState.PLAYING;
        paused = false;
        optionsInPause = false;
        root.getChildren().clear();

        int best = saveManager.getActiveHighScore();
        spaceShooter = new SpaceShooterGame(viewWidth, viewHeight, sharedSettings, best, saveManager::recordSpaceShooterRun);
        Pane view = spaceShooter.getView();

        pauseCornerButton = pixelButton("ESC  PAUSE", Color.rgb(17, 13, 29, 0.75), INK, ACCENT, 118, 30);
        pauseCornerButton.setTranslateX(viewWidth - 134);
        pauseCornerButton.setTranslateY(14);
        pauseCornerButton.setFocusTraversable(false);
        pauseCornerButton.setOnAction(e -> {
            if (!paused) {
                openPauseMenu();
            }
        });

        root.getChildren().addAll(view, pauseCornerButton);
        view.requestFocus();
    }

    private void openPauseMenu() {
        if (paused || spaceShooter == null) {
            return;
        }
        paused = true;
        spaceShooter.setPaused(true);

        Pane shade = new Pane();
        shade.setPrefSize(viewWidth, viewHeight);
        shade.setBackground(new Background(new BackgroundFill(Color.rgb(8, 6, 16, 0.78), CornerRadii.EMPTY, Insets.EMPTY)));

        VBox card = new VBox(10);
        card.setAlignment(Pos.CENTER);
        card.setPrefWidth(360);
        card.setPadding(new Insets(28));
        card.setBackground(new Background(new BackgroundFill(PANEL_SOLID, CornerRadii.EMPTY, Insets.EMPTY)));
        card.setBorder(pixelBorder(MINT, 2));
        card.setTranslateX((viewWidth - 360) / 2.0);
        card.setTranslateY((viewHeight - 390) / 2.0);

        Label title = pixelLabel("PAUSED", INK, 28, true);
        Label saveStatus = pixelLabel("SLOT " + saveManager.getActiveSlot() + "  •  SCORE " + spaceShooter.getScore(), MUTED, 12, true);
        VBox.setMargin(saveStatus, new Insets(0, 0, 8, 0));

        Button resume = pixelButton("RESUME", MINT, Color.web("#111D1A"), MINT, 300, 42);
        Button restart = pixelButton("RESTART", PANEL, INK, ACCENT, 300, 42);
        Button saveRun = pixelButton("SAVE SCORE", PANEL, GOLD, GOLD, 300, 42);
        Button options = pixelButton("OPTIONS", PANEL, INK, ACCENT, 300, 42);
        Button mainMenu = pixelButton("MAIN MENU", PANEL, INK, ACCENT, 300, 42);
        Button quit = pixelButton("QUIT TO DESKTOP", PANEL, CORAL, CORAL, 300, 42);

        resume.setOnAction(e -> closePauseMenu());
        restart.setOnAction(e -> {
            closePauseMenu();
            if (spaceShooter != null) {
                spaceShooter.restart();
            }
        });
        saveRun.setOnAction(e -> {
            if (spaceShooter != null) {
                saveManager.recordSpaceShooterRun(spaceShooter.getScore());
                saveStatus.setText("SAVED TO SLOT " + saveManager.getActiveSlot() + "!");
                saveStatus.setTextFill(MINT);
            }
        });
        options.setOnAction(e -> openOptionsOverlay());
        mainMenu.setOnAction(e -> showMainMenu());
        quit.setOnAction(e -> FXGL.getGameController().exit());

        card.getChildren().addAll(title, saveStatus, resume, restart, saveRun, options, mainMenu, quit);
        shade.getChildren().add(card);
        pauseOverlay = shade;
        root.getChildren().add(shade);
    }

    private void closePauseMenu() {
        closeOptionsOverlay();
        if (pauseOverlay != null) {
            root.getChildren().remove(pauseOverlay);
            pauseOverlay = null;
        }
        paused = false;
        if (spaceShooter != null) {
            spaceShooter.setPaused(false);
            spaceShooter.getView().requestFocus();
        }
    }

    private void openOptionsOverlay() {
        if (optionsInPause) {
            return;
        }
        optionsInPause = true;
        Pane shade = new Pane();
        shade.setPrefSize(viewWidth, viewHeight);
        shade.setBackground(new Background(new BackgroundFill(Color.rgb(5, 4, 12, 0.72), CornerRadii.EMPTY, Insets.EMPTY)));

        VBox panel = buildOptionsPanel(500, true);
        panel.setTranslateX((viewWidth - 500) / 2.0);
        panel.setTranslateY((viewHeight - 380) / 2.0);
        shade.getChildren().add(panel);

        optionsOverlay = shade;
        root.getChildren().add(shade);
    }

    private void closeOptionsOverlay() {
        if (optionsOverlay != null) {
            root.getChildren().remove(optionsOverlay);
            optionsOverlay = null;
        }
        optionsInPause = false;
    }

    // ==================== HELPERS & ASSETS ====================

    private void cleanupGame() {
        if (spaceShooter != null) {
            spaceShooter.dispose();
            spaceShooter = null;
        }
        paused = false;
        optionsInPause = false;
        pauseOverlay = null;
        optionsOverlay = null;
        pauseCornerButton = null;
        previewShip = null;
        previewMeteor = null;
    }

    private void loadUiAssets() {
        try (InputStream fontStream = getClass().getResourceAsStream("/assets/space_shooter/images/Oxanium-Bold.ttf")) {
            if (fontStream != null) {
                Font loaded = Font.loadFont(fontStream, 20);
                if (loaded != null) {
                    fontFamily = loaded.getFamily();
                }
            }
        } catch (Exception ignored) {
        }

        menuBgImage = loadImageSafe("/assets/ui/menu_bg.png");
        playerPreviewImage = loadImageSafe("/assets/space_shooter/images/player.png");
        meteorPreviewImage = loadImageSafe("/assets/space_shooter/images/meteor.png");
        starPreviewImage = loadImageSafe("/assets/space_shooter/images/star.png");
    }

    private Image loadImageSafe(String path) {
        try (InputStream s = getClass().getResourceAsStream(path)) {
            return s != null ? new Image(s) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void installMenuBackdrop() {
        menuStars.clear();
        if (menuBgImage != null) {
            ImageView bg = new ImageView(menuBgImage);
            bg.setFitWidth(viewWidth);
            bg.setFitHeight(viewHeight);
            bg.setPreserveRatio(false);
            root.getChildren().add(bg);
        } else {
            Rectangle fallback = new Rectangle(viewWidth, viewHeight, Color.web("#110d1b"));
            root.getChildren().add(fallback);
        }

        Rectangle tint = new Rectangle(viewWidth, viewHeight, Color.rgb(10, 8, 18, 0.42));
        root.getChildren().add(tint);

        if (sharedSettings.getGraphicsQuality() != AppSettings.GraphicsQuality.LOW) {
            int count = sharedSettings.getGraphicsQuality() == AppSettings.GraphicsQuality.HIGH ? 32 : 16;
            for (int i = 0; i < count; i++) {
                double size = (i % 3 == 0) ? 3.0 : 2.0;
                Rectangle pixelStar = new Rectangle(size, size, i % 4 == 0 ? MINT : INK);
                pixelStar.setOpacity(0.35 + random.nextDouble() * 0.55);
                double x = random.nextDouble() * viewWidth;
                double y = random.nextDouble() * viewHeight;
                double speed = 10.0 + random.nextDouble() * 24.0;
                pixelStar.setTranslateX(x);
                pixelStar.setTranslateY(y);
                menuStars.add(new MenuStar(pixelStar, speed));
                root.getChildren().add(pixelStar);
            }
        }
    }

    private void animateMenuBackdrop(double dt) {
        if (sharedSettings.isReducedMotion()) {
            return;
        }
        for (MenuStar star : menuStars) {
            double nextY = star.node.getTranslateY() + star.speed * dt;
            if (nextY > viewHeight + 4) {
                nextY = -4;
                star.node.setTranslateX(random.nextDouble() * viewWidth);
            }
            star.node.setTranslateY(nextY);
        }
        if (previewShip != null && previewMeteor != null) {
            previewTime += dt;
            previewShip.setTranslateY(65 + Math.sin(previewTime * 2.5) * 10);
            previewMeteor.setRotate(previewTime * 35.0);
        }
    }

    private Button arcadeMenuButton(String text, Color accent, Runnable action) {
        Button btn = pixelButton("▶  " + text, PANEL, INK, accent, 290, 48);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setFont(Font.font(fontFamily, FontWeight.BOLD, 18));
        btn.setOnMouseEntered(e -> {
            btn.setBorder(pixelBorder(accent, 2));
            btn.setTextFill(accent);
            if (!sharedSettings.isReducedMotion()) {
                TranslateTransition tt = new TranslateTransition(Duration.millis(90), btn);
                tt.setToX(10);
                tt.play();
            }
        });
        btn.setOnMouseExited(e -> {
            btn.setBorder(pixelBorder(Color.web("#362B54"), 2));
            btn.setTextFill(INK);
            if (!sharedSettings.isReducedMotion()) {
                TranslateTransition tt = new TranslateTransition(Duration.millis(90), btn);
                tt.setToX(0);
                tt.play();
            }
        });
        btn.setBorder(pixelBorder(Color.web("#362B54"), 2));
        btn.setOnAction(e -> action.run());
        return btn;
    }

    private Button pixelButton(String text, Color bg, Color fg, Color borderColor, double width, double height) {
        Button button = new Button(text);
        button.setPrefSize(width, height);
        button.setFont(Font.font(fontFamily, FontWeight.BOLD, 13));
        button.setTextFill(fg);
        button.setBackground(new Background(new BackgroundFill(bg, CornerRadii.EMPTY, Insets.EMPTY)));
        button.setBorder(pixelBorder(borderColor, 2));
        button.setStyle("-fx-cursor: hand;");
        return button;
    }

    private Label pixelLabel(String text, Color color, double size, boolean bold) {
        Label label = new Label(text);
        label.setTextFill(color);
        label.setFont(Font.font(fontFamily, bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        return label;
    }

    private Border pixelBorder(Color color, double width) {
        return new Border(new BorderStroke(color, BorderStrokeStyle.SOLID, CornerRadii.EMPTY, new BorderWidths(width)));
    }

    private void fadeInNode(Node node) {
        if (sharedSettings.isReducedMotion()) {
            return;
        }
        node.setOpacity(0);
        FadeTransition ft = new FadeTransition(Duration.millis(180), node);
        ft.setFromValue(0);
        ft.setToValue(1);
        ft.play();
    }

    private boolean isSpaceShooterKey(KeyCode code) {
        return switch (code) {
            case W, A, S, D, UP, DOWN, LEFT, RIGHT, SPACE, ENTER -> true;
            default -> false;
        };
    }

    private static final class MenuStar {
        final Rectangle node;
        final double speed;

        MenuStar(Rectangle node, double speed) {
            this.node = node;
            this.speed = speed;
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
