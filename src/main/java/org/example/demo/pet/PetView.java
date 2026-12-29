package org.example.demo.pet;

import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.scene.Group;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.QuadCurve;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.util.Duration;
import org.example.demo.config.AppConfig;
import org.example.demo.config.Race;
import org.example.demo.util.AppLogger;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * 职责：宠物形象绘制与全部动画。形象优先使用种族立绘图片，缺图时回退纯 Shape 绘制。
 *
 * 立绘图片约定（放在 src/main/resources/images/pet/ 下，文件名由 config.json 的 races[].portrait 指定）：
 * - stage_01_residue_egg.png / stage_02_gray_fang.png / stage_04_data_devourer.png /
 *   stage_05_chapter_breaker.png / stage_06_void_recycle_lord.png
 * - 格式：PNG 透明背景，正方形，建议 256x256（显示时等比缩放到 120x120 逻辑像素）
 * - 构图：角色居中，脚底贴近图片底边（阴影固定画在角色下方 y≈48 处）
 * - 某个阶段缺图只影响该阶段（回退 Shape），不影响其他阶段
 *
 * 节点层级（避免动画互相打架的关键设计）：
 * PetView(Group)
 *  ├─ shadow   地面阴影
 *  ├─ mover    负责整体浮动/倾斜（bob、吞噬前倾）
 *  │   └─ scaler   负责进化体型缩放（stage.scale）
 *  │        └─ bodyGroup  负责呼吸/咀嚼挤压（scaleX/Y）
 *  │             ├─ shapeBody  Shape 绘制（身体/眼睛/嘴巴/饰品，回退模式显示）
 *  │             └─ portrait   立绘 ImageView（图片模式显示）
 *  └─ fxLayer  食物、飘字、粒子等一次性特效
 *
 * 关键方法：
 * - applyEvolution(stage)：优先加载立绘，失败回退 Shape；同时更新体型缩放。
 * - playEat(exp, onDone)：完整吞噬动画，结束后回调（经验入账在回调里做）。
 *   图片模式下没有可动的嘴巴，吞噬表现为"垃圾飞入 + 咀嚼挤压"，飘字照常。
 * - playLevelUp(level, stage, onDone)：升级粒子 + 发光 + 进化提示。
 * - playHappy() / setSleeping(bool)：开心蹦跳 / 睡觉。
 *
 * 注意：所有方法必须在 JavaFX Application Thread 调用（全部由 UI 层触发）。
 */
public class PetView extends Group {

    private final Random random = new Random();

    private final Ellipse shadow = new Ellipse(0, 48, 36, 8);
    private final Group mover = new Group();
    private final Group scaler = new Group();
    private final Group bodyGroup = new Group();
    private final Group fxLayer = new Group();

    private final Ellipse body = new Ellipse(0, 0, 46, 42);
    private final Ellipse belly = new Ellipse(0, 16, 27, 19);
    private final Group eyesOpen = new Group();
    private final Group eyesClosed = new Group();
    private final QuadCurve smile = new QuadCurve(-10, 12, 0, 20, 10, 12);
    private final Ellipse openMouth = new Ellipse(0, 15, 11, 13);
    private final Ellipse tongue = new Ellipse(0, 21, 6, 4);
    private final Group accessories = new Group();
    /** Shape 绘制的整体分组：与立绘二选一显示 */
    private final Group shapeBody = new Group();
    /** 进化立绘：显示尺寸固定 120x120 逻辑像素，等比缩放 */
    private final ImageView portrait = new ImageView();
    /** 立绘缓存：按文件名缓存，切换种族不重复读盘 */
    private final Map<String, Image> imageCache = new HashMap<>();

    private Timeline breatheTl;
    private Timeline bobTl;
    private Timeline blinkTl;
    private Timeline zzzTl;

    private PetState state = PetState.IDLE;
    private Race currentRace = AppConfig.defaultRaces().get(0);

    public PetView() {
        shadow.setFill(Color.rgb(0, 0, 0, 0.18));

        body.setStroke(Color.rgb(0, 0, 0, 0.15));
        body.setStrokeWidth(2);
        belly.setFill(Color.rgb(255, 255, 255, 0.55));

        buildEyes();

        smile.setFill(null);
        smile.setStroke(Color.web("#4E342E"));
        smile.setStrokeWidth(2.5);

        openMouth.setFill(Color.web("#5D4037"));
        openMouth.setVisible(false);
        tongue.setFill(Color.web("#EF9A9A"));
        tongue.visibleProperty().bind(openMouth.visibleProperty());
        tongue.scaleXProperty().bind(openMouth.scaleXProperty());
        tongue.scaleYProperty().bind(openMouth.scaleYProperty());

        Circle cheekL = new Circle(-27, 5, 6, Color.rgb(255, 138, 128, 0.5));
        Circle cheekR = new Circle(27, 5, 6, Color.rgb(255, 138, 128, 0.5));

        shapeBody.getChildren().addAll(body, belly, cheekL, cheekR,
                eyesOpen, eyesClosed, smile, openMouth, tongue, accessories);

        // 立绘中心对齐 Shape 身体中心(0,0)，底边落在阴影附近
        portrait.setFitWidth(120);
        portrait.setFitHeight(120);
        portrait.setPreserveRatio(true);
        portrait.setSmooth(true);
        portrait.setX(-60);
        portrait.setY(-64);
        portrait.setVisible(false);
        portrait.setMouseTransparent(true);

        bodyGroup.getChildren().addAll(shapeBody, portrait);
        scaler.getChildren().add(bodyGroup);
        mover.getChildren().add(scaler);
        getChildren().addAll(shadow, mover, fxLayer);

        applyEvolution(currentRace);
        startIdleAnimations();
    }

    private void buildEyes() {
        for (int side : new int[]{-1, 1}) {
            Circle white = new Circle(16 * side, -8, 8, Color.WHITE);
            white.setStroke(Color.rgb(0, 0, 0, 0.2));
            Circle pupil = new Circle(16 * side + 1.5 * side, -7, 3.6, Color.web("#37474F"));
            Circle spark = new Circle(16 * side + 3 * side, -10, 1.3, Color.WHITE);
            eyesOpen.getChildren().addAll(white, pupil, spark);
            // 闭眼：一条下弯的弧线
            QuadCurve closed = new QuadCurve(16 * side - 7, -8, 16 * side, -3, 16 * side + 7, -8);
            closed.setFill(null);
            closed.setStroke(Color.web("#4E342E"));
            closed.setStrokeWidth(2.5);
            eyesClosed.getChildren().add(closed);
        }
        eyesClosed.setVisible(false);
    }

    // ---------------- 外观 / 进化 ----------------

    /**
     * 按种族切换形象：优先加载 images/pet/ 下的立绘，缺图/损坏时回退 Shape 绘制。
     * 体型缩放两种模式通用；体色/饰品仅 Shape 模式生效。升级时由 UI 层调用。
     */
    public void applyEvolution(Race race) {
        this.currentRace = race;

        // 优先立绘模式
        Image img = loadPortrait(race);
        portrait.setImage(img);
        portrait.setVisible(img != null);
        shapeBody.setVisible(img == null);

        // 以下 Shape 外观照常更新，保证随时可回退；体型缩放对两种模式都生效
        Color c = race.fxColor();
        body.setFill(new RadialGradient(0, 0, 0.35, 0.3, 0.9, true, CycleMethod.NO_CYCLE,
                new Stop(0, c.interpolate(Color.WHITE, 0.45)),
                new Stop(1, c)));
        scaler.setScaleX(race.getScale());
        scaler.setScaleY(race.getScale());
        shadow.setRadiusX(36 * race.getScale());

        accessories.getChildren().clear();
        switch (race.getId()) {
            case "gray_fang" -> {
                // 垃圾桶盖小帽
                Rectangle lid = new Rectangle(-19, -52, 38, 10);
                lid.setArcWidth(6);
                lid.setArcHeight(6);
                lid.setFill(Color.web("#90A4AE"));
                Rectangle handle = new Rectangle(-6, -58, 12, 6);
                handle.setArcWidth(4);
                handle.setArcHeight(4);
                handle.setFill(Color.web("#78909C"));
                accessories.getChildren().addAll(lid, handle);
            }
            case "data_devourer" -> {
                // 头顶小嫩叶
                Ellipse leaf = new Ellipse(8, -47, 11, 5);
                leaf.setFill(Color.web("#66BB6A"));
                leaf.setRotate(-25);
                Line stem = new Line(0, -42, 6, -46);
                stem.setStroke(Color.web("#43A047"));
                stem.setStrokeWidth(2);
                accessories.getChildren().addAll(stem, leaf);
            }
            case "chapter_breaker", "void_lord" -> {
                // 守护王冠
                Polygon crown = new Polygon(-16, -40, -16, -54, -8, -45, 0, -58, 8, -45, 16, -54, 16, -40);
                crown.setFill(Color.web("#FFC107"));
                crown.setStroke(Color.web("#FF8F00"));
                accessories.getChildren().add(crown);
                if ("void_lord".equals(race.getId())) {
                    // 神兽光环
                    Circle halo = new Circle(0, -66, 13);
                    halo.setFill(null);
                    halo.setStroke(Color.web("#FFE082"));
                    halo.setStrokeWidth(3.5);
                    halo.setEffect(new DropShadow(12, Color.web("#FFD54F")));
                    accessories.getChildren().add(halo);
                }
            }
            default -> { /* 残渣卵无饰品 */ }
        }
    }

    /**
     * 加载指定种族的立绘（按文件名缓存）。
     * 资源不存在返回 null（正常回退，不打日志刷屏）；文件存在但解码失败记 WARN 后回退。
     * 注意：Image(InputStream) 是同步加载，图片很小(≤256x256)且在种族切换时才发生，
     * 不会造成可感知的 UI 卡顿；若以后引入大图应改为后台预加载。
     */
    private Image loadPortrait(Race race) {
        Image cached = imageCache.get(race.getPortrait());
        if (cached != null) {
            return cached;
        }
        String path = "/images/pet/" + race.getPortrait();
        var url = PetView.class.getResource(path);
        if (url == null) {
            return null; // 该种族未提供立绘，回退 Shape
        }
        try (InputStream in = url.openStream()) {
            Image img = new Image(in);
            if (img.isError() || img.getWidth() <= 0) {
                AppLogger.warn("立绘解码失败，回退 Shape 绘制: " + path, img.getException());
                return null;
            }
            imageCache.put(race.getPortrait(), img);
            AppLogger.info("已加载进化立绘: " + path + " (" + (int) img.getWidth() + "x" + (int) img.getHeight() + ")");
            return img;
        } catch (Exception e) {
            AppLogger.warn("立绘读取失败，回退 Shape 绘制: " + path, e);
            return null;
        }
    }

    // ---------------- 待机动画 ----------------

    private void startIdleAnimations() {
        // 呼吸：身体轻微胀缩（Timeline 循环，作用于 bodyGroup，与其他层动画互不干扰）
        breatheTl = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(bodyGroup.scaleXProperty(), 1.0),
                        new KeyValue(bodyGroup.scaleYProperty(), 1.0)),
                new KeyFrame(Duration.millis(1400),
                        new KeyValue(bodyGroup.scaleXProperty(), 1.045),
                        new KeyValue(bodyGroup.scaleYProperty(), 0.96)));
        breatheTl.setAutoReverse(true);
        breatheTl.setCycleCount(Timeline.INDEFINITE);
        breatheTl.play();

        // 上下轻浮
        bobTl = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(mover.translateYProperty(), 0)),
                new KeyFrame(Duration.millis(1900), new KeyValue(mover.translateYProperty(), -5)));
        bobTl.setAutoReverse(true);
        bobTl.setCycleCount(Timeline.INDEFINITE);
        bobTl.play();

        // 眨眼：每 3.6s 快速闭合一次
        blinkTl = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(eyesOpen.scaleYProperty(), 1)),
                new KeyFrame(Duration.millis(3400), new KeyValue(eyesOpen.scaleYProperty(), 1)),
                new KeyFrame(Duration.millis(3500), new KeyValue(eyesOpen.scaleYProperty(), 0.08)),
                new KeyFrame(Duration.millis(3620), new KeyValue(eyesOpen.scaleYProperty(), 1)));
        blinkTl.setCycleCount(Timeline.INDEFINITE);
        blinkTl.play();
    }

    // ---------------- 吞噬动画 ----------------

    /**
     * 完整吞噬流程：靠近(前倾) → 张嘴 → 垃圾飞入 → 咀嚼 → 咽下 → 飘经验字。
     * onDone 在动画结束后回调（JavaFX 线程），经验入账/升级判断放在回调里，
     * 保证"先看到吃，再看到涨经验"的游戏节奏。
     */
    public void playEat(int exp, Runnable onDone) {
        if (state == PetState.SLEEP) {
            setSleeping(false);
        }
        state = PetState.EATING;

        // 垃圾球：灰色纸团 + 两片"垃圾叶"
        Group food = new Group();
        Circle ball = new Circle(0, 0, 9, Color.web("#B0BEC5"));
        ball.setStroke(Color.web("#78909C"));
        Line crack1 = new Line(-4, -3, 2, 1);
        crack1.setStroke(Color.web("#78909C"));
        Line crack2 = new Line(1, -5, 4, 3);
        crack2.setStroke(Color.web("#78909C"));
        food.getChildren().addAll(ball, crack1, crack2);
        food.setTranslateX(75);
        food.setTranslateY(-70);
        fxLayer.getChildren().add(food);

        smile.setVisible(false);
        openMouth.setVisible(true);
        openMouth.setScaleX(0.1);
        openMouth.setScaleY(0.1);

        // 1. 靠近：身体向垃圾方向前倾 + 张嘴
        RotateTransition lean = new RotateTransition(Duration.millis(180), mover);
        lean.setToAngle(8);
        ScaleTransition open = new ScaleTransition(Duration.millis(180), openMouth);
        open.setToX(1);
        open.setToY(1);

        // 2. 垃圾飞进嘴里并缩小
        TranslateTransition fly = new TranslateTransition(Duration.millis(320), food);
        fly.setToX(0);
        fly.setToY(12);
        ScaleTransition shrink = new ScaleTransition(Duration.millis(320), food);
        shrink.setToX(0.1);
        shrink.setToY(0.1);

        // 3. 咀嚼：闭嘴 + 身体挤压两次
        ScaleTransition close = new ScaleTransition(Duration.millis(110), openMouth);
        close.setToY(0.12);
        Timeline chew = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(bodyGroup.scaleXProperty(), 1.0),
                        new KeyValue(bodyGroup.scaleYProperty(), 1.0)),
                new KeyFrame(Duration.millis(110),
                        new KeyValue(bodyGroup.scaleXProperty(), 1.09),
                        new KeyValue(bodyGroup.scaleYProperty(), 0.9)),
                new KeyFrame(Duration.millis(220),
                        new KeyValue(bodyGroup.scaleXProperty(), 0.96),
                        new KeyValue(bodyGroup.scaleYProperty(), 1.06)),
                new KeyFrame(Duration.millis(330),
                        new KeyValue(bodyGroup.scaleXProperty(), 1.08),
                        new KeyValue(bodyGroup.scaleYProperty(), 0.92)),
                new KeyFrame(Duration.millis(440),
                        new KeyValue(bodyGroup.scaleXProperty(), 1.0),
                        new KeyValue(bodyGroup.scaleYProperty(), 1.0)));

        // 4. 咽下：满足地弹一下 + 回正
        ScaleTransition gulp = new ScaleTransition(Duration.millis(160), bodyGroup);
        gulp.setToX(1.08);
        gulp.setToY(1.08);
        gulp.setAutoReverse(true);
        gulp.setCycleCount(2);
        RotateTransition back = new RotateTransition(Duration.millis(160), mover);
        back.setToAngle(0);

        SequentialTransition seq = new SequentialTransition(
                new ParallelTransition(lean, open),
                new ParallelTransition(fly, shrink),
                new ParallelTransition(close, chew),
                new ParallelTransition(gulp, back));
        seq.setOnFinished(e -> {
            fxLayer.getChildren().remove(food);
            openMouth.setVisible(false);
            smile.setVisible(true);
            showFloatingText("+" + exp + " EXP", Color.web("#FFB300"), -30, -55);
            state = PetState.IDLE;
            if (onDone != null) {
                onDone.run();
            }
        });
        seq.play();
    }

    // ---------------- 开心 / 睡觉 ----------------

    /** 开心蹦跳两下（双击宠物、清理完成时触发）。 */
    public void playHappy() {
        if (state == PetState.EATING || state == PetState.LEVEL_UP) {
            return; // 重要动画播放中不打断
        }
        if (state == PetState.SLEEP) {
            setSleeping(false);
        }
        state = PetState.HAPPY;
        TranslateTransition jump = new TranslateTransition(Duration.millis(220), mover);
        jump.setByY(-22);
        jump.setAutoReverse(true);
        jump.setCycleCount(4);
        jump.setOnFinished(e -> {
            mover.setTranslateY(0);
            state = PetState.IDLE;
        });
        jump.play();
        showFloatingText("♪", Color.web("#F06292"), 35, -50);
    }

    /** 睡觉：闭眼、呼吸放慢、周期性冒 Zzz。 */
    public void setSleeping(boolean sleeping) {
        if (sleeping) {
            state = PetState.SLEEP;
            eyesOpen.setVisible(false);
            eyesClosed.setVisible(true);
            blinkTl.pause();
            breatheTl.setRate(0.45);
            zzzTl = new Timeline(new KeyFrame(Duration.seconds(1.8), e ->
                    showFloatingText("Z z", Color.web("#90CAF9"), 30 + random.nextInt(15), -45)));
            zzzTl.setCycleCount(Timeline.INDEFINITE);
            zzzTl.play();
        } else {
            state = PetState.IDLE;
            eyesOpen.setVisible(true);
            eyesClosed.setVisible(false);
            blinkTl.play();
            breatheTl.setRate(1.0);
            if (zzzTl != null) {
                zzzTl.stop();
                zzzTl = null;
            }
        }
    }

    public boolean isSleeping() {
        return state == PetState.SLEEP;
    }

    // ---------------- 升级特效 ----------------

    /**
     * 升级特效：粒子四散 + 身体金光 + 弹跳 + 提示飘字。
     * evolved 为 true 表示跨入了新种族，提示文案会带上新种族名。
     */
    public void playLevelUp(int newLevel, Race race, boolean evolved, Runnable onDone) {
        state = PetState.LEVEL_UP;

        // 粒子爆发：24 颗小星星向四周飞散并淡出
        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2 * i / 24 + random.nextDouble() * 0.3;
            double dist = 70 + random.nextDouble() * 50;
            Circle p = new Circle(0, -5, 3 + random.nextDouble() * 3,
                    i % 2 == 0 ? Color.web("#FFD54F") : race.fxColor());
            fxLayer.getChildren().add(p);
            TranslateTransition t = new TranslateTransition(Duration.millis(900 + random.nextInt(400)), p);
            t.setToX(Math.cos(angle) * dist);
            t.setToY(Math.sin(angle) * dist - 20);
            FadeTransition f = new FadeTransition(Duration.millis(1100), p);
            f.setToValue(0);
            ParallelTransition pt = new ParallelTransition(t, f);
            pt.setOnFinished(e -> fxLayer.getChildren().remove(p));
            pt.play();
        }

        // 身体发光 2 秒
        DropShadow glow = new DropShadow(28, Color.web("#FFD54F"));
        bodyGroup.setEffect(glow);
        Timeline clearGlow = new Timeline(new KeyFrame(Duration.seconds(2), e -> bodyGroup.setEffect(null)));
        clearGlow.play();

        // 升级弹跳
        ScaleTransition pulse = new ScaleTransition(Duration.millis(260), bodyGroup);
        pulse.setToX(1.18);
        pulse.setToY(1.18);
        pulse.setAutoReverse(true);
        pulse.setCycleCount(2);
        pulse.play();

        showFloatingText("LEVEL UP!  Lv." + newLevel, Color.web("#FF6F00"), 0, -75);
        if (evolved) {
            PauseTransition delay = new PauseTransition(Duration.millis(500));
            delay.setOnFinished(e -> showFloatingText("进化 → " + race.getRaceName(), Color.web("#AB47BC"), 0, -95));
            delay.play();
        }

        PauseTransition finish = new PauseTransition(Duration.millis(1600));
        finish.setOnFinished(e -> {
            state = PetState.IDLE;
            if (onDone != null) {
                onDone.run();
            }
        });
        finish.play();
    }

    // ---------------- 工具 ----------------

    /** 飘字：上升 + 淡出后自动移除，避免节点泄漏。 */
    private void showFloatingText(String msg, Color color, double x, double y) {
        Text text = new Text(msg);
        text.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 15));
        text.setFill(color);
        text.setStroke(Color.WHITE);
        text.setStrokeWidth(0.6);
        text.setX(x - msg.length() * 4);
        text.setY(y);
        fxLayer.getChildren().add(text);
        TranslateTransition rise = new TranslateTransition(Duration.millis(1100), text);
        rise.setByY(-38);
        FadeTransition fade = new FadeTransition(Duration.millis(1100), text);
        fade.setFromValue(1);
        fade.setToValue(0);
        ParallelTransition pt = new ParallelTransition(rise, fade);
        pt.setOnFinished(e -> fxLayer.getChildren().remove(text));
        pt.play();
    }

    public PetState getState() {
        return state;
    }

    public Race getCurrentRace() {
        return currentRace;
    }
}