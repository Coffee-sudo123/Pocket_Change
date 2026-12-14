package game;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.io.InputStream;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Faithful Java/JavaFX clone of the Pong game for Pocket Change.
 * Respects {@link AppSettings} and dynamically adapts to screen dimensions.
 */
public final class PongGame {

    private static final Color BG_COLOR = Color.web("#002633");
    private static final Color DETAIL_COLOR = Color.web("#004a63");
    private static final Color PADDLE_COLOR = Color.web("#ee322c");
    private static final Color PADDLE_SHADOW = Color.web("#b12521");
    private static final Color BALL_COLOR = Color.web("#ee622c");
    private static final Color BALL_SHADOW = Color.web("#c14f24");

    private static final double REF_WIDTH = 1280.0;
    private static final double REF_HEIGHT = 720.0;
    private static final double PADDLE_W = 40.0;
    private static final double PADDLE_H = 100.0;
    private static final double BALL_SIZE = 30.0;
    private static final double PADDLE_SPEED = 540.0;
    private static final double BALL_SPEED = 500.0;

    private double playWidth;
    private double playHeight;
    private final AppSettings settings;
    private final ScoreListener onScoreChanged;
    private final Random random = new Random();
    private final Set<KeyCode> heldKeys = new HashSet<>();

    private final Pane container;
    private final Rectangle clipRect;
    private final Line centerLine;
    private final Label opponentScoreLabel;
    private final Label playerScoreLabel;

    private final Rectangle[] opponentShadows = new Rectangle[4];
    private final Rectangle[] playerShadows = new Rectangle[4];
    private final Circle[] ballShadows = new Circle[4];

    private final Rectangle opponentPaddle;
    private final Rectangle playerPaddle;
    private final Circle ballShape;

    private double playerX;
    private double playerY;
    private double oldPlayerY;

    private double opponentX;
    private double opponentY;
    private double oldOpponentY;

    private double ballX;
    private double ballY;
    private double oldBallX;
    private double oldBallY;
    private double ballDirX;
    private double ballDirY;
    private double kickoffTimer;

    private int playerScore;
    private int opponentScore;
    private boolean disposed;
    private String fontFamily = "System";

    @FunctionalInterface
    public interface ScoreListener {
        void onScore(int playerScore, int opponentScore);
    }

    public PongGame(
            double width,
            double height,
            AppSettings settings,
            int initialPlayerScore,
            int initialOpponentScore,
            ScoreListener onScoreChanged
    ) {
        this.playWidth = Math.max(320, width);
        this.playHeight = Math.max(240, height);
        this.settings = settings;
        this.playerScore = initialPlayerScore;
        this.opponentScore = initialOpponentScore;
        this.onScoreChanged = onScoreChanged;

        loadFont();

        this.container = new Pane();
        this.container.setPrefSize(this.playWidth, this.playHeight);
        this.container.setBackground(new Background(new BackgroundFill(BG_COLOR, CornerRadii.EMPTY, Insets.EMPTY)));
        this.container.setCursor(Cursor.NONE);

        this.clipRect = new Rectangle(this.playWidth, this.playHeight);
        this.container.setClip(clipRect);

        this.centerLine = new Line();
        this.centerLine.setStroke(DETAIL_COLOR);
        this.centerLine.setStrokeWidth(10);

        Font bigScoreFont = Font.font(fontFamily, FontWeight.BOLD, 140);
        this.opponentScoreLabel = new Label(String.valueOf(opponentScore));
        this.opponentScoreLabel.setTextFill(DETAIL_COLOR);
        this.opponentScoreLabel.setFont(bigScoreFont);
        this.opponentScoreLabel.setAlignment(Pos.CENTER);
        this.opponentScoreLabel.setPrefWidth(220);

        this.playerScoreLabel = new Label(String.valueOf(playerScore));
        this.playerScoreLabel.setTextFill(DETAIL_COLOR);
        this.playerScoreLabel.setFont(bigScoreFont);
        this.playerScoreLabel.setAlignment(Pos.CENTER);
        this.playerScoreLabel.setPrefWidth(220);

        this.container.getChildren().addAll(centerLine, opponentScoreLabel, playerScoreLabel);

        for (int i = 0; i < 4; i++) {
            opponentShadows[i] = createPaddleRect(PADDLE_SHADOW);
            playerShadows[i] = createPaddleRect(PADDLE_SHADOW);
            ballShadows[i] = createBallCircle(BALL_SHADOW);
            container.getChildren().addAll(opponentShadows[i], playerShadows[i], ballShadows[i]);
        }

        this.opponentPaddle = createPaddleRect(PADDLE_COLOR);
        this.playerPaddle = createPaddleRect(PADDLE_COLOR);
        this.ballShape = createBallCircle(BALL_COLOR);
        this.container.getChildren().addAll(opponentPaddle, playerPaddle, ballShape);

        layoutStaticElements();
        initPositions();
    }

    public Pane getView() {
        return container;
    }

    public int getPlayerScore() {
        return playerScore;
    }

    public int getOpponentScore() {
        return opponentScore;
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
        clipRect.setWidth(playWidth);
        clipRect.setHeight(playHeight);

        playerX = playWidth - 50.0;
        playerY = clamp(playerY * scaleY, PADDLE_H / 2.0, playHeight - PADDLE_H / 2.0);
        opponentX = 50.0;
        opponentY = clamp(opponentY * scaleY, PADDLE_H / 2.0, playHeight - PADDLE_H / 2.0);
        ballX = clamp(ballX * scaleX, BALL_SIZE / 2.0, playWidth - BALL_SIZE / 2.0);
        ballY = clamp(ballY * scaleY, BALL_SIZE / 2.0, playHeight - BALL_SIZE / 2.0);

        layoutStaticElements();
        syncVisuals();
    }

    public void onKeyPressed(KeyCode code) {
        if (!disposed) {
            heldKeys.add(code);
        }
    }

    public void onKeyReleased(KeyCode code) {
        if (!disposed) {
            heldKeys.remove(code);
        }
    }

    public void clearHeldKeys() {
        heldKeys.clear();
    }

    public void setPaused(boolean paused) {
        if (paused) {
            clearHeldKeys();
            container.setCursor(Cursor.DEFAULT);
        } else {
            container.setCursor(Cursor.NONE);
        }
    }

    public void restart() {
        playerScore = 0;
        opponentScore = 0;
        opponentScoreLabel.setText("0");
        playerScoreLabel.setText("0");
        if (onScoreChanged != null) {
            onScoreChanged.onScore(playerScore, opponentScore);
        }
        initPositions();
    }

    public void update(double dt) {
        if (disposed) {
            return;
        }

        oldPlayerY = playerY;
        oldOpponentY = opponentY;
        oldBallX = ballX;
        oldBallY = ballY;

        double scale = speedScale();
        updatePlayer(dt, scale);
        updateOpponent(dt, scale);

        if (kickoffTimer > 0) {
            kickoffTimer = Math.max(0, kickoffTimer - dt);
        } else {
            updateBall(dt, scale);
        }

        syncVisuals();
    }

    public void dispose() {
        disposed = true;
        heldKeys.clear();
    }

    private void loadFont() {
        try (InputStream fontStream = getClass().getResourceAsStream("/assets/space_shooter/images/Oxanium-Bold.ttf")) {
            if (fontStream != null) {
                Font loaded = Font.loadFont(fontStream, 24);
                if (loaded != null) {
                    fontFamily = loaded.getFamily();
                }
            }
        } catch (Exception ignored) {
        }
    }

    private Rectangle createPaddleRect(Color color) {
        Rectangle r = new Rectangle(PADDLE_W, PADDLE_H, color);
        r.setArcWidth(20);
        r.setArcHeight(20);
        r.setManaged(false);
        return r;
    }

    private Circle createBallCircle(Color color) {
        Circle c = new Circle(BALL_SIZE / 2.0, color);
        c.setManaged(false);
        return c;
    }

    private void layoutStaticElements() {
        centerLine.setStartX(playWidth / 2.0);
        centerLine.setStartY(0);
        centerLine.setEndX(playWidth / 2.0);
        centerLine.setEndY(playHeight);

        opponentScoreLabel.setLayoutX(playWidth / 2.0 - 230);
        opponentScoreLabel.setLayoutY(playHeight / 2.0 - 95);

        playerScoreLabel.setLayoutX(playWidth / 2.0 + 10);
        playerScoreLabel.setLayoutY(playHeight / 2.0 - 95);
    }

    private void initPositions() {
        playerX = playWidth - 50.0;
        playerY = playHeight / 2.0;
        oldPlayerY = playerY;

        opponentX = 50.0;
        opponentY = playHeight / 2.0;
        oldOpponentY = opponentY;

        resetBall();
        syncVisuals();
    }

    private void resetBall() {
        ballX = playWidth / 2.0;
        ballY = playHeight / 2.0;
        oldBallX = ballX;
        oldBallY = ballY;

        ballDirX = random.nextBoolean() ? 1.0 : -1.0;
        ballDirY = (0.7 + random.nextDouble() * 0.1) * (random.nextBoolean() ? 1.0 : -1.0);
        kickoffTimer = settings.isReducedMotion() ? 0.25 : 1.0;
    }

    private void updatePlayer(double dt, double scale) {
        boolean down = heldKeys.contains(KeyCode.DOWN) || heldKeys.contains(KeyCode.S);
        boolean up = heldKeys.contains(KeyCode.UP) || heldKeys.contains(KeyCode.W);
        double dir = (down ? 1.0 : 0.0) - (up ? 1.0 : 0.0);

        playerY = clamp(playerY + dir * PADDLE_SPEED * scale * dt, PADDLE_H / 2.0, playHeight - PADDLE_H / 2.0);
    }

    private void updateOpponent(double dt, double scale) {
        double diff = ballY - opponentY;
        if (Math.abs(diff) > 6.0) {
            double dir = diff > 0 ? 1.0 : -1.0;
            opponentY = clamp(opponentY + dir * PADDLE_SPEED * 0.92 * scale * dt, PADDLE_H / 2.0, playHeight - PADDLE_H / 2.0);
        }
    }

    private void updateBall(double dt, double scale) {
        double step = BALL_SPEED * scale * dt;

        ballX += ballDirX * step;
        resolveHorizontalPaddleCollision(playerX, playerY, oldPlayerY);
        resolveHorizontalPaddleCollision(opponentX, opponentY, oldOpponentY);

        ballY += ballDirY * step;
        resolveVerticalPaddleCollision(playerX, playerY, oldPlayerY);
        resolveVerticalPaddleCollision(opponentX, opponentY, oldOpponentY);

        double halfBall = BALL_SIZE / 2.0;
        if (ballY - halfBall <= 0) {
            ballY = halfBall;
            ballDirY *= -1;
        } else if (ballY + halfBall >= playHeight) {
            ballY = playHeight - halfBall;
            ballDirY *= -1;
        }

        if (ballX - halfBall <= 0) {
            playerScore++;
            playerScoreLabel.setText(String.valueOf(playerScore));
            if (onScoreChanged != null) {
                onScoreChanged.onScore(playerScore, opponentScore);
            }
            resetBall();
        } else if (ballX + halfBall >= playWidth) {
            opponentScore++;
            opponentScoreLabel.setText(String.valueOf(opponentScore));
            if (onScoreChanged != null) {
                onScoreChanged.onScore(playerScore, opponentScore);
            }
            resetBall();
        }
    }

    private void resolveHorizontalPaddleCollision(double padX, double padY, double oldPadY) {
        double halfBall = BALL_SIZE / 2.0;
        double halfPadW = PADDLE_W / 2.0;
        double halfPadH = PADDLE_H / 2.0;

        if (!overlaps(ballX, ballY, halfBall, halfBall, padX, padY, halfPadW, halfPadH)) {
            return;
        }

        double ballRight = ballX + halfBall;
        double ballLeft = ballX - halfBall;
        double oldBallRight = oldBallX + halfBall;
        double oldBallLeft = oldBallX - halfBall;
        double padLeft = padX - halfPadW;
        double padRight = padX + halfPadW;

        if (ballRight > padLeft && oldBallRight <= padLeft) {
            ballX = padLeft - halfBall;
            ballDirX = -Math.abs(ballDirX);
        } else if (ballLeft <= padRight && oldBallLeft >= padRight) {
            ballX = padRight + halfBall;
            ballDirX = Math.abs(ballDirX);
        }
    }

    private void resolveVerticalPaddleCollision(double padX, double padY, double oldPadY) {
        double halfBall = BALL_SIZE / 2.0;
        double halfPadW = PADDLE_W / 2.0;
        double halfPadH = PADDLE_H / 2.0;

        if (!overlaps(ballX, ballY, halfBall, halfBall, padX, padY, halfPadW, halfPadH)) {
            return;
        }

        double ballBottom = ballY + halfBall;
        double ballTop = ballY - halfBall;
        double oldBallBottom = oldBallY + halfBall;
        double oldBallTop = oldBallY - halfBall;
        double padTop = padY - halfPadH;
        double padBottom = padY + halfPadH;
        double oldPadTop = oldPadY - halfPadH;
        double oldPadBottom = oldPadY + halfPadH;

        if (ballBottom >= padTop && oldBallBottom < oldPadTop) {
            ballY = padTop - halfBall;
            ballDirY = -Math.abs(ballDirY);
        } else if (ballTop <= padBottom && oldBallTop >= oldPadBottom) {
            ballY = padBottom + halfBall;
            ballDirY = Math.abs(ballDirY);
        }
    }

    private static boolean overlaps(double ax, double ay, double ahw, double ahh, double bx, double by, double bhw, double bhh) {
        return Math.abs(ax - bx) < (ahw + bhw) && Math.abs(ay - by) < (ahh + bhh);
    }

    private void syncVisuals() {
        double ox = opponentX - PADDLE_W / 2.0;
        double oy = opponentY - PADDLE_H / 2.0;
        opponentPaddle.setTranslateX(ox);
        opponentPaddle.setTranslateY(oy);

        double px = playerX - PADDLE_W / 2.0;
        double py = playerY - PADDLE_H / 2.0;
        playerPaddle.setTranslateX(px);
        playerPaddle.setTranslateY(py);

        ballShape.setTranslateX(ballX);
        ballShape.setTranslateY(ballY);

        boolean showShadows = settings.getGraphicsQuality() != AppSettings.GraphicsQuality.LOW;
        for (int i = 0; i < 4; i++) {
            double offset = i + 1.0;
            opponentShadows[i].setVisible(showShadows);
            playerShadows[i].setVisible(showShadows);
            ballShadows[i].setVisible(showShadows);
            if (showShadows) {
                opponentShadows[i].setTranslateX(ox + offset);
                opponentShadows[i].setTranslateY(oy + offset);
                playerShadows[i].setTranslateX(px + offset);
                playerShadows[i].setTranslateY(py + offset);
                ballShadows[i].setTranslateX(ballX + offset);
                ballShadows[i].setTranslateY(ballY + offset);
            }
        }
    }

    private double speedScale() {
        return Math.max(1.0, Math.min(playWidth / REF_WIDTH, playHeight / REF_HEIGHT));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
