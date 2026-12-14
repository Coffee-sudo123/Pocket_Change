package game;

import com.almasb.fxgl.app.GameApplication;
import com.almasb.fxgl.app.GameSettings;
import com.almasb.fxgl.dsl.FXGL;
import com.almasb.fxgl.input.UserAction;
import javafx.animation.FadeTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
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
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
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

    private enum GameId {
        SPACE_SHOOTER,
        PONG,
        ROGUELIKE
    }

    private static final Color INK = Color.web("#F4F0FF");
    private static final Color MUTED = Color.web("#9D95B8");
    private static final Color PANEL = Color.rgb(17, 13, 29, 0.88);
    private static final Color PANEL_HOVER = Color.rgb(34, 26, 56, 0.94);
    private static final Color PANEL_SOLID = Color.web("#161124");
    private static final Color BORDER_DIM = Color.web("#362B54");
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
    private GameId selectedGame = GameId.SPACE_SHOOTER;
    private GameId activeGameId = GameId.SPACE_SHOOTER;
    private boolean paused;
    private boolean optionsInPause;
    private Pane pauseOverlay;
    private Pane optionsOverlay;
    private double frameAccumulator;

    private SpaceShooterGame spaceShooter;
    private PongGame pongGame;
    private RoguelikeGame roguelikeGame;

    private final List<Button> mainMenuButtons = new ArrayList<>();
    private final List<Color> mainMenuAccents = new ArrayList<>();
    private final List<Runnable> mainMenuActions = new ArrayList<>();
    private int mainMenuIndex;

    private Image menuBgImage;
    private Image roguelikeBgImage;
    private Image playerPreviewImage;
    private Image meteorPreviewImage;
    private Image starPreviewImage;
    private String fontFamily = "System";

    private final List<MenuStar> menuStars = new ArrayList<>();
    private ImageView previewShip;
    private ImageView previewMeteor;
    private Circle previewBall;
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

        FXGL.getPrimaryStage().setOnCloseRequest(e -> exitApplication());

        FXGL.getGameScene().getRoot().widthProperty().addListener((obs, oldVal, newVal) ->
                onViewportResized(newVal.doubleValue(), FXGL.getGameScene().getRoot().getHeight()));
        FXGL.getGameScene().getRoot().heightProperty().addListener((obs, oldVal, newVal) ->
                onViewportResized(FXGL.getGameScene().getRoot().getWidth(), newVal.doubleValue()));

        FXGL.getGameScene().getRoot().addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            KeyCode code = event.getCode();
            if (screenState == ScreenState.PLAYING && !paused) {
                if (activeGameId == GameId.SPACE_SHOOTER && spaceShooter != null && isSpaceShooterKey(code)) {
                    spaceShooter.onKeyPressed(code);
                    event.consume();
                } else if (activeGameId == GameId.PONG && pongGame != null && isPongKey(code)) {
                    pongGame.onKeyPressed(code);
                    event.consume();
                } else if (activeGameId == GameId.ROGUELIKE && roguelikeGame != null && code != KeyCode.ESCAPE && code != KeyCode.F1) {
                    roguelikeGame.onKeyPressed(event);
                    event.consume();
                }
            } else if (screenState == ScreenState.GAME_SELECTOR) {
                if (code == KeyCode.UP || code == KeyCode.W) {
                    GameId[] ids = GameId.values();
                    selectedGame = ids[(selectedGame.ordinal() - 1 + ids.length) % ids.length];
                    showGameSelector();
                    event.consume();
                } else if (code == KeyCode.DOWN || code == KeyCode.S) {
                    GameId[] ids = GameId.values();
                    selectedGame = ids[(selectedGame.ordinal() + 1) % ids.length];
                    showGameSelector();
                    event.consume();
                } else if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
                    launchSelectedGame();
                    event.consume();
                }
            } else if (screenState == ScreenState.MAIN_MENU && !mainMenuButtons.isEmpty()) {
                if (code == KeyCode.UP || code == KeyCode.W) {
                    setMainMenuSelection((mainMenuIndex - 1 + mainMenuButtons.size()) % mainMenuButtons.size());
                    event.consume();
                } else if (code == KeyCode.DOWN || code == KeyCode.S) {
                    setMainMenuSelection((mainMenuIndex + 1) % mainMenuButtons.size());
                    event.consume();
                } else if (code == KeyCode.ENTER || code == KeyCode.SPACE) {
                    mainMenuActions.get(mainMenuIndex).run();
                    event.consume();
                }
            }
        });

        FXGL.getGameScene().getRoot().addEventFilter(KeyEvent.KEY_RELEASED, event -> {
            if (screenState == ScreenState.PLAYING && !paused) {
                KeyCode code = event.getCode();
                if (activeGameId == GameId.SPACE_SHOOTER && spaceShooter != null && isSpaceShooterKey(code)) {
                    spaceShooter.onKeyReleased(code);
                    event.consume();
                } else if (activeGameId == GameId.PONG && pongGame != null && isPongKey(code)) {
                    pongGame.onKeyReleased(code);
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
                    if (!paused && spaceShooter != null && !spaceShooter.isGameOver()) {
                        openPauseMenu();
                    }
                    if (paused && !optionsInPause) {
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
            if (!paused) {
                if (activeGameId == GameId.SPACE_SHOOTER && spaceShooter != null) {
                    spaceShooter.update(dt);
                    root.setCursor(spaceShooter.isGameOver() ? Cursor.DEFAULT : Cursor.NONE);
                } else if (activeGameId == GameId.PONG && pongGame != null) {
                    pongGame.update(dt);
                    root.setCursor(Cursor.NONE);
                }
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
            if (spaceShooter != null && spaceShooter.isGameOver()) {
                showGameSelector();
                return;
            }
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

        if (screenState == ScreenState.PLAYING && (spaceShooter != null || pongGame != null || roguelikeGame != null)) {
            if (spaceShooter != null) {
                spaceShooter.resize(viewWidth, viewHeight);
            }
            if (pongGame != null) {
                pongGame.resize(viewWidth, viewHeight);
            }
            if (roguelikeGame != null) {
                roguelikeGame.resize(viewWidth, viewHeight);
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
        root.setCursor(Cursor.DEFAULT);
        root.getChildren().clear();
        installMenuBackdrop();

        mainMenuButtons.clear();
        mainMenuAccents.clear();
        mainMenuActions.clear();
        mainMenuIndex = 0;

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

        addMainMenuItem(menuList, "PLAY", MINT, this::showGameSelector);
        addMainMenuItem(menuList, "SAVES", ACCENT, this::showSavesScreen);
        addMainMenuItem(menuList, "OPTIONS", GOLD, this::showOptionsScreen);
        addMainMenuItem(menuList, "QUIT", CORAL, this::exitApplication);
        setMainMenuSelection(0);

        Label footer = pixelLabel("W/S OR ARROWS TO SELECT   •   ENTER TO CONFIRM   •   F1 OPTIONS", MUTED, 12, false);
        VBox.setMargin(footer, new Insets(16, 0, 0, 0));

        container.getChildren().addAll(tag, titleStack, subtitle, menuList, footer);
        root.getChildren().add(container);
        fadeInNode(container);
    }

    private void addMainMenuItem(VBox menuList, String label, Color accent, Runnable action) {
        int index = mainMenuButtons.size();
        Button btn = arcadeMenuButton(label, accent, 290, 48, action);
        btn.setOnMouseEntered(e -> setMainMenuSelection(index));
        mainMenuButtons.add(btn);
        mainMenuAccents.add(accent);
        mainMenuActions.add(action);
        menuList.getChildren().add(btn);
    }

    private void setMainMenuSelection(int selected) {
        mainMenuIndex = selected;
        for (int i = 0; i < mainMenuButtons.size(); i++) {
            Button btn = mainMenuButtons.get(i);
            Color accent = mainMenuAccents.get(i);
            boolean active = i == selected;
            btn.setBorder(pixelBorder(active ? accent : BORDER_DIM, 2));
            btn.setTextFill(active ? accent : INK);
            btn.setBackground(new Background(new BackgroundFill(active ? PANEL_HOVER : PANEL, CornerRadii.EMPTY, Insets.EMPTY)));
        }
    }

    // ==================== GAME SELECTOR ====================

    private void showGameSelector() {
        cleanupGame();
        screenState = ScreenState.GAME_SELECTOR;
        root.setCursor(Cursor.DEFAULT);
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
        backBtn.setFocusTraversable(false);
        backBtn.setOnAction(e -> showMainMenu());
        Label heading = pixelLabel("SELECT GAME", INK, 28, true);
        topBar.getChildren().addAll(backBtn, heading);

        HBox body = new HBox(24);
        body.setTranslateX(leftX);
        body.setTranslateY(topY + 64);
        body.setPrefSize(contentW, 430);

        VBox gameList = new VBox(10);
        gameList.setPrefWidth(310);
        gameList.setPadding(new Insets(18));
        gameList.setBackground(new Background(new BackgroundFill(PANEL, CornerRadii.EMPTY, Insets.EMPTY)));
        gameList.setBorder(pixelBorder(ACCENT, 2));

        Label listLabel = pixelLabel("INSTALLED CARTRIDGES", MUTED, 12, true);
        boolean spaceSelected = selectedGame == GameId.SPACE_SHOOTER;
        boolean pongSelected = selectedGame == GameId.PONG;
        boolean rogueSelected = selectedGame == GameId.ROGUELIKE;

        Button spaceBtn = arcadeMenuButton("SPACE SHOOTER", MINT, 270, 48, () -> {
            if (selectedGame == GameId.SPACE_SHOOTER) {
                launchSpaceShooter();
            } else {
                selectedGame = GameId.SPACE_SHOOTER;
                showGameSelector();
            }
        });
        if (spaceSelected) {
            spaceBtn.setBorder(pixelBorder(MINT, 2));
            spaceBtn.setTextFill(MINT);
            spaceBtn.setBackground(new Background(new BackgroundFill(PANEL_HOVER, CornerRadii.EMPTY, Insets.EMPTY)));
        }

        Button pongBtn = arcadeMenuButton("PONG", CORAL, 270, 48, () -> {
            if (selectedGame == GameId.PONG) {
                launchPong();
            } else {
                selectedGame = GameId.PONG;
                showGameSelector();
            }
        });
        if (pongSelected) {
            pongBtn.setBorder(pixelBorder(CORAL, 2));
            pongBtn.setTextFill(CORAL);
            pongBtn.setBackground(new Background(new BackgroundFill(PANEL_HOVER, CornerRadii.EMPTY, Insets.EMPTY)));
        }

        Button rogueBtn = arcadeMenuButton("ROGUELIKE", GOLD, 270, 48, () -> {
            if (selectedGame == GameId.ROGUELIKE) {
                launchRoguelike();
            } else {
                selectedGame = GameId.ROGUELIKE;
                showGameSelector();
            }
        });
        if (rogueSelected) {
            rogueBtn.setBorder(pixelBorder(GOLD, 2));
            rogueBtn.setTextFill(GOLD);
            rogueBtn.setBackground(new Background(new BackgroundFill(PANEL_HOVER, CornerRadii.EMPTY, Insets.EMPTY)));
        }

        Label moreHint = pixelLabel("W/S TO SWITCH   •   ENTER TO LAUNCH", MUTED, 11, false);
        VBox.setMargin(moreHint, new Insets(18, 0, 0, 0));
        gameList.getChildren().addAll(listLabel, spaceBtn, pongBtn, rogueBtn, moreHint);

        VBox detailPane = new VBox(16);
        detailPane.setPrefWidth(contentW - 334);
        detailPane.setPadding(new Insets(22));
        detailPane.setBackground(new Background(new BackgroundFill(PANEL, CornerRadii.EMPTY, Insets.EMPTY)));
        Color detailBorder = spaceSelected ? MINT : (pongSelected ? CORAL : GOLD);
        detailPane.setBorder(pixelBorder(detailBorder, 2));

        double previewW = contentW - 378;
        Pane previewBox = new Pane();
        previewBox.setPrefSize(previewW, 200);
        previewBox.setClip(new Rectangle(previewW, 200));

        SaveManager.SaveSlot slot = saveManager.getSlot(saveManager.getActiveSlot());
        Label gameTitle;
        Label stats;
        Label desc;
        Label controls;
        Button launch;

        if (spaceSelected) {
            previewBox.setBackground(new Background(new BackgroundFill(Color.web("#3a2e3f"), CornerRadii.EMPTY, Insets.EMPTY)));
            previewBox.setBorder(pixelBorder(Color.web("#5B4A68"), 2));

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
                previewShip.setTranslateX(previewW * 0.28);
                previewShip.setTranslateY(65);
                previewBox.getChildren().add(previewShip);
            }
            if (meteorPreviewImage != null) {
                previewMeteor = new ImageView(meteorPreviewImage);
                previewMeteor.setTranslateX(previewW * 0.66);
                previewMeteor.setTranslateY(55);
                previewBox.getChildren().add(previewMeteor);
            }

            gameTitle = pixelLabel("SPACE SHOOTER", INK, 26, true);
            stats = pixelLabel("SLOT " + slot.slotNumber() + "   •   HIGH SCORE: " + slot.highScore() + "   •   RUNS: " + slot.runs(), GOLD, 13, true);
            desc = pixelLabel("Pilot your starfighter through an endless meteor storm. Blast rocks, rack up survival points, and chase a new high score.", MUTED, 13, false);
            controls = pixelLabel("CONTROLS:   WASD / ARROWS TO FLY   •   SPACE TO FIRE   •   ESC TO PAUSE", INK, 12, true);
            launch = pixelButton("LAUNCH SPACE SHOOTER", MINT, Color.web("#111D1A"), MINT, 260, 44);
        } else if (pongSelected) {
            previewBox.setBackground(new Background(new BackgroundFill(Color.web("#002633"), CornerRadii.EMPTY, Insets.EMPTY)));
            previewBox.setBorder(pixelBorder(Color.web("#004a63"), 2));

            Line midLine = new Line(previewW / 2.0, 0, previewW / 2.0, 200);
            midLine.setStroke(Color.web("#004a63"));
            midLine.setStrokeWidth(6);

            Rectangle leftPad = new Rectangle(18, 64, Color.web("#ee322c"));
            leftPad.setArcWidth(10);
            leftPad.setArcHeight(10);
            leftPad.setTranslateX(26);
            leftPad.setTranslateY(68);

            Rectangle rightPad = new Rectangle(18, 64, Color.web("#ee322c"));
            rightPad.setArcWidth(10);
            rightPad.setArcHeight(10);
            rightPad.setTranslateX(previewW - 44);
            rightPad.setTranslateY(68);

            previewBall = new Circle(11, Color.web("#ee622c"));
            previewBall.setTranslateX(previewW / 2.0);
            previewBall.setTranslateY(100);

            previewBox.getChildren().addAll(midLine, leftPad, rightPad, previewBall);

            int pScore = saveManager.getPongPlayerScore();
            int oScore = saveManager.getPongOpponentScore();
            gameTitle = pixelLabel("PONG", INK, 26, true);
            stats = pixelLabel("SLOT " + slot.slotNumber() + "   •   PLAYER " + pScore + "  —  " + oScore + " CPU", GOLD, 13, true);
            desc = pixelLabel("Classic arcade table tennis. Defend your right-hand goal against a relentless AI paddle and build your match tally.", MUTED, 13, false);
            controls = pixelLabel("CONTROLS:   W / S OR UP / DOWN TO MOVE   •   ESC TO PAUSE", INK, 12, true);
            launch = pixelButton("LAUNCH PONG", CORAL, Color.web("#1E0C14"), CORAL, 260, 44);
        } else {
            previewBox.setBackground(new Background(new BackgroundFill(Color.web("#140E1C"), CornerRadii.EMPTY, Insets.EMPTY)));
            previewBox.setBorder(pixelBorder(Color.web("#4D3E6B"), 2));

            if (roguelikeBgImage != null) {
                ImageView bg = new ImageView(roguelikeBgImage);
                bg.setFitWidth(previewW);
                bg.setFitHeight(200);
                bg.setPreserveRatio(false);
                bg.setOpacity(0.85);
                previewBox.getChildren().add(bg);
            }
            Label rogueTitle = pixelLabel("TOMBS OF THE ANCIENT KINGS", GOLD, 20, true);
            rogueTitle.setTranslateX(24);
            rogueTitle.setTranslateY(86);
            previewBox.getChildren().add(rogueTitle);

            int bestFloor = saveManager.getRoguelikeBestFloor();
            String savedRun = saveManager.hasRoguelikeSave() ? "SAVED: FLOOR " + saveManager.getRoguelikeCurrentFloor() : "NO ACTIVE RUN";
            gameTitle = pixelLabel("ROGUELIKE", INK, 26, true);
            stats = pixelLabel("SLOT " + slot.slotNumber() + "   •   BEST FLOOR: " + bestFloor + "   •   " + savedRun, GOLD, 13, true);
            desc = pixelLabel("Turn-based dungeon crawler. Explore procedural floors, battle orcs & trolls, wield scrolls and gear, and descend deeper.", MUTED, 13, false);
            controls = pixelLabel("CONTROLS:   ARROWS / NUMPAD / HJKL   •   G PICKUP   •   I INV   •   > STAIRS", INK, 12, true);
            launch = pixelButton("LAUNCH ROGUELIKE", GOLD, Color.web("#1F1807"), GOLD, 260, 44);
        }

        desc.setWrapText(true);
        launch.setOnAction(e -> launchSelectedGame());

        detailPane.getChildren().addAll(previewBox, gameTitle, stats, desc, controls, launch);
        body.getChildren().addAll(gameList, detailPane);
        root.getChildren().addAll(topBar, body);
        fadeInNode(body);
        launch.requestFocus();
    }

    private void launchSelectedGame() {
        switch (selectedGame) {
            case SPACE_SHOOTER -> launchSpaceShooter();
            case PONG -> launchPong();
            case ROGUELIKE -> launchRoguelike();
        }
    }

    // ==================== SAVES SCREEN ====================

    private void showSavesScreen() {
        cleanupGame();
        screenState = ScreenState.SAVES;
        root.setCursor(Cursor.DEFAULT);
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
        back.setFocusTraversable(false);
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
        root.setCursor(Cursor.DEFAULT);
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
        back.setFocusTraversable(false);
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
            close.setFocusTraversable(false);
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
        activeGameId = GameId.SPACE_SHOOTER;
        paused = false;
        optionsInPause = false;
        root.setCursor(Cursor.NONE);
        root.getChildren().clear();

        int best = saveManager.getActiveHighScore();
        spaceShooter = new SpaceShooterGame(
                viewWidth,
                viewHeight,
                sharedSettings,
                best,
                saveManager::recordSpaceShooterRun,
                this::showGameSelector
        );
        Pane view = spaceShooter.getView();
        root.getChildren().add(view);
        view.requestFocus();
    }

    private void launchPong() {
        cleanupGame();
        screenState = ScreenState.PLAYING;
        activeGameId = GameId.PONG;
        paused = false;
        optionsInPause = false;
        root.setCursor(Cursor.NONE);
        root.getChildren().clear();

        int playerScore = saveManager.getPongPlayerScore();
        int opponentScore = saveManager.getPongOpponentScore();
        pongGame = new PongGame(
                viewWidth,
                viewHeight,
                sharedSettings,
                playerScore,
                opponentScore,
                saveManager::savePongScore
        );
        Pane view = pongGame.getView();
        root.getChildren().add(view);
        view.requestFocus();
    }

    private void launchRoguelike() {
        cleanupGame();
        screenState = ScreenState.PLAYING;
        activeGameId = GameId.ROGUELIKE;
        paused = false;
        optionsInPause = false;
        root.setCursor(Cursor.DEFAULT);
        root.getChildren().clear();

        roguelikeGame = new RoguelikeGame(viewWidth, viewHeight, saveManager);
        Pane view = roguelikeGame.getView();
        root.getChildren().add(view);
        view.requestFocus();
    }

    private void openPauseMenu() {
        if (paused || (spaceShooter == null && pongGame == null && roguelikeGame == null)) {
            return;
        }
        paused = true;
        if (spaceShooter != null) {
            spaceShooter.setPaused(true);
        }
        if (pongGame != null) {
            pongGame.setPaused(true);
        }
        root.setCursor(Cursor.DEFAULT);

        Pane shade = new Pane();
        shade.setPrefSize(viewWidth, viewHeight);
        shade.setBackground(new Background(new BackgroundFill(Color.rgb(8, 6, 16, 0.78), CornerRadii.EMPTY, Insets.EMPTY)));

        VBox card = new VBox(10);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPrefWidth(360);
        card.setPadding(new Insets(28));
        card.setBackground(new Background(new BackgroundFill(PANEL_SOLID, CornerRadii.EMPTY, Insets.EMPTY)));
        card.setBorder(pixelBorder(MINT, 2));
        card.setTranslateX((viewWidth - 360) / 2.0);
        card.setTranslateY((viewHeight - 330) / 2.0);

        Label title = pixelLabel("PAUSED", INK, 28, true);
        String scoreSummary = switch (activeGameId) {
            case PONG -> "SLOT " + saveManager.getActiveSlot() + "  •  " + (pongGame != null ? pongGame.getPlayerScore() + " - " + pongGame.getOpponentScore() : "0 - 0");
            case ROGUELIKE -> "SLOT " + saveManager.getActiveSlot() + "  •  FLOOR " + (roguelikeGame != null ? roguelikeGame.getCurrentFloor() : 0);
            case SPACE_SHOOTER -> "SLOT " + saveManager.getActiveSlot() + "  •  SCORE " + (spaceShooter != null ? spaceShooter.getScore() : 0);
        };
        Label runInfo = pixelLabel(scoreSummary, MUTED, 12, true);
        VBox.setMargin(runInfo, new Insets(0, 0, 8, 0));

        Button resume = arcadeMenuButton("RESUME", MINT, 304, 44, this::closePauseMenu);
        Button restart = arcadeMenuButton("RESTART", ACCENT, 304, 44, () -> {
            autoSaveActiveRun();
            closePauseMenu();
            if (spaceShooter != null) {
                spaceShooter.restart();
            }
            if (pongGame != null) {
                pongGame.restart();
            }
            if (roguelikeGame != null) {
                roguelikeGame.restartRun();
            }
        });
        Button options = arcadeMenuButton("OPTIONS", GOLD, 304, 44, this::openOptionsOverlay);
        Button menu = arcadeMenuButton("MENU", CORAL, 304, 44, () -> {
            autoSaveActiveRun();
            showGameSelector();
        });

        card.getChildren().addAll(title, runInfo, resume, restart, options, menu);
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
            root.setCursor(spaceShooter.isGameOver() ? Cursor.DEFAULT : Cursor.NONE);
            spaceShooter.getView().requestFocus();
        } else if (pongGame != null) {
            pongGame.setPaused(false);
            root.setCursor(Cursor.NONE);
            pongGame.getView().requestFocus();
        } else if (roguelikeGame != null) {
            root.setCursor(Cursor.DEFAULT);
            roguelikeGame.getView().requestFocus();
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

    private void autoSaveActiveRun() {
        if (spaceShooter != null && !spaceShooter.isGameOver() && spaceShooter.getScore() > 0) {
            saveManager.recordSpaceShooterRun(spaceShooter.getScore());
        }
        if (pongGame != null) {
            saveManager.savePongScore(pongGame.getPlayerScore(), pongGame.getOpponentScore());
        }
        if (roguelikeGame != null && !roguelikeGame.isInTitle()) {
            roguelikeGame.saveToActiveSlot();
        }
    }

    private void exitApplication() {
        autoSaveActiveRun();
        cleanupGame();
        saveManager.saveSettings(sharedSettings);
        Platform.exit();
        System.exit(0);
    }

    private void cleanupGame() {
        if (spaceShooter != null) {
            spaceShooter.dispose();
            spaceShooter = null;
        }
        if (pongGame != null) {
            pongGame.dispose();
            pongGame = null;
        }
        if (roguelikeGame != null) {
            roguelikeGame.dispose();
            roguelikeGame = null;
        }
        paused = false;
        optionsInPause = false;
        pauseOverlay = null;
        optionsOverlay = null;
        previewShip = null;
        previewMeteor = null;
        previewBall = null;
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
        roguelikeBgImage = loadImageSafe("/assets/roguelike/menu_background.png");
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
        if (previewBall != null) {
            previewTime += dt;
            previewBall.setTranslateY(100 + Math.sin(previewTime * 3.0) * 55);
        }
    }

    private Button arcadeMenuButton(String text, Color accent, double width, double height, Runnable action) {
        Button btn = pixelButton("▶  " + text, PANEL, INK, BORDER_DIM, width, height);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setFont(Font.font(fontFamily, FontWeight.BOLD, 16));
        btn.setFocusTraversable(false);
        btn.setOnMouseEntered(e -> {
            btn.setBorder(pixelBorder(accent, 2));
            btn.setTextFill(accent);
            btn.setBackground(new Background(new BackgroundFill(PANEL_HOVER, CornerRadii.EMPTY, Insets.EMPTY)));
        });
        btn.setOnMouseExited(e -> {
            btn.setBorder(pixelBorder(BORDER_DIM, 2));
            btn.setTextFill(INK);
            btn.setBackground(new Background(new BackgroundFill(PANEL, CornerRadii.EMPTY, Insets.EMPTY)));
        });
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

    private boolean isPongKey(KeyCode code) {
        return switch (code) {
            case W, S, UP, DOWN -> true;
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
