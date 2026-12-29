package org.example.demo;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Rectangle;
import javafx.scene.Group;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;
import org.example.demo.config.AppConfig;
import org.example.demo.config.ConfigService;
import org.example.demo.config.Race;
import org.example.demo.model.CleanResult;
import org.example.demo.model.PetData;
import org.example.demo.pet.PetView;
import org.example.demo.recycle.RecycleBinService;
import org.example.demo.service.PetDataService;
import org.example.demo.service.ScanTask;
import org.example.demo.ui.Dialogs;
import org.example.demo.ui.RoadmapWindow;
import org.example.demo.ui.ScanWindow;
import org.example.demo.ui.SettingsWindow;
import org.example.demo.util.AppLogger;
import org.example.demo.util.FileUtil;

import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * 职责：程序入口与总装配。
 * - 创建透明、无边框、置顶的宠物窗口（StageStyle.TRANSPARENT + Color.TRANSPARENT）。
 * - 鼠标拖动、双击互动、右键菜单、系统托盘（隐藏/显示）。
 * - 信息气泡：等级、经验条、累计清理统计。
 * - feedResults(...)：吞噬闭环调度器——逐个播放"吃"动画，动画结束回调里加经验、
 *   判断升级/进化并播放特效，全部串行，保证游戏节奏。
 * - 自动提醒定时器（只提醒，绝不自动删除）。
 *
 * 线程注意：本类所有 UI 操作都在 JavaFX Application Thread；
 * 存档写盘走 saveAsync() 后台线程；扫描/删除由 ScanTask/CleanTask 承担。
 */
public class DesktopPetApp extends Application {

    private final PetDataService dataService = new PetDataService();
    private final ConfigService configService = new ConfigService();
    private PetData data;
    private AppConfig config;
    private PetView petView;
    private Stage petStage;
    private Pane rootPane;
    private javafx.scene.Node petBgNode;
    private VBox bubble;
    private Label nameLabel;
    private Label raceLabel;
    private Label levelBadge;
    private Label expLabel;
    private Label statsCleaned;
    private Label statsFreed;
    private Label statsCoins;
    private Pane expBarPane;
    private Region expFill;
    private ScanWindow scanWindow;
    private RecycleBinService recycleService;
    private Timeline autoRemindTl;
    private TrayIcon trayIcon;

    private double dragOffsetX;
    private double dragOffsetY;

    @Override
    public void start(Stage stage) {
        AppLogger.info("桌面宠物启动: " + System.getProperty("os.name") + " / Java " + System.getProperty("java.version"));
        data = dataService.load();
        config = configService.load();
        this.petStage = stage;

        petView = new PetView();
        petView.applyEvolution(config.raceForLevel(data.getLevel()));
        petView.setLayoutX(120);
        petView.setLayoutY(225);

        buildBubble();

        rootPane = new Pane();
        rebuildPetBackground();
        rootPane.getChildren().addAll(bubble, petView);
        rootPane.setPrefSize(240, 300);
        // 场景背景必须透明，配合 TRANSPARENT StageStyle 才能实现无边框悬浮；
        // 宠物背景卡片（若配置了预设）作为 root 的第一个子节点铺在底层
        Scene scene = new Scene(rootPane, 240, 300, Color.TRANSPARENT);
        installMouseHandlers(rootPane);
        installContextMenu(rootPane);

        stage.initStyle(StageStyle.TRANSPARENT);
        stage.setAlwaysOnTop(true);
        stage.setTitle("桌面宠物");
        stage.setScene(scene);
        positionStage(stage);
        stage.show();

        installTray();
        onSettingsChanged();
        refreshBubble();
        AppLogger.info("宠物就绪: " + config.getNickname() + " · "
                + config.raceForLevel(data.getLevel()).getRaceName() + " Lv." + data.getLevel());
    }

    // ---------------- 气泡 ----------------

    /** 按配置重建宠物背景卡片（none 预设时移除，保持透明悬浮）。 */
    private void rebuildPetBackground() {
        if (petBgNode != null) {
            rootPane.getChildren().remove(petBgNode);
            petBgNode = null;
        }
        var preset = config.getBackground().preset(config.getBackground().getPet());
        petBgNode = org.example.demo.ui.Theme.petBackground(preset);
        if (petBgNode != null) {
            rootPane.getChildren().add(0, petBgNode);
        }
    }

    private void buildBubble() {
        // 暗黑西幻地狱卡牌风信息面板：深色半透圆角 + 暗金细边框，文字分层独立展示
        nameLabel = new Label();
        nameLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 20px; -fx-text-fill: #F5D9A8;");
        raceLabel = new Label();
        raceLabel.setStyle("-fx-font-size: 13px; -fx-text-fill: #E8C9B0;");
        levelBadge = new Label();
        levelBadge.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: white;"
                + "-fx-background-color: #1F8A5B; -fx-background-radius: 6; -fx-padding: 1 8 1 8;");
        HBox raceLine = new HBox(8, raceLabel, levelBadge);
        raceLine.setAlignment(Pos.CENTER_LEFT);

        expLabel = new Label();
        expLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #F0E6D2;");
        // 自绘经验条：暗色轨道 + 绿色填充（宽度=进度比例），不依赖 ProgressBar 皮肤，
        // 避免透明场景无样式表时 modena 间接取色/内边距导致填充不渲染
        expBarPane = new Pane();
        expBarPane.setPrefSize(196, 6);
        Region track = new Region();
        track.setPrefSize(196, 6);
        track.setStyle("-fx-background-color: #241109; -fx-background-radius: 3;"
                + "-fx-border-color: #5a2d1a; -fx-border-radius: 3;");
        expFill = new Region();
        expFill.setLayoutX(1);
        expFill.setLayoutY(1);
        expFill.setPrefHeight(4);
        expFill.setPrefWidth(0);
        expFill.setStyle("-fx-background-color: linear-gradient(to right, #2E7D32, #4CAF50, #66BB6A);"
                + "-fx-background-radius: 2;");
        expBarPane.getChildren().addAll(track, expFill);

        statsCleaned = statLabel();
        statsFreed = statLabel();
        statsCoins = statLabel();
        HBox statsLine = new HBox(3,
                statGroup(bagIcon(), statsCleaned),
                statGroup(bagIcon(), statsFreed),
                statGroup(coinIcon(), statsCoins));
        statsLine.setAlignment(Pos.CENTER_LEFT);
        bubble = new VBox(4, nameLabel, raceLine, divider(), expLabel, expBarPane, divider(), statsLine);
        bubble.setAlignment(Pos.CENTER_LEFT);
        bubble.setLayoutX(10);
        bubble.setLayoutY(8);
        bubble.setPrefWidth(220);
        // 面板只占卡牌顶部，不遮挡中部宠物主体
        bubble.setStyle("-fx-background-color: rgba(18,9,7,0.78);"
                + "-fx-background-radius: 12; -fx-padding: 10 12 10 12;"
                + "-fx-border-color: rgba(196,154,82,0.65); -fx-border-radius: 12; -fx-border-width: 1;");
    }

    /** 暗金细分隔线。 */
    private static Region divider() {
        Region r = new Region();
        r.setPrefHeight(1);
        r.setMaxWidth(Double.MAX_VALUE);
        r.setStyle("-fx-background-color: rgba(196,154,82,0.35);");
        return r;
    }

    private static Label statLabel() {
        Label l = new Label();
        l.setStyle("-fx-font-size: 10px; -fx-text-fill: #D8C7AE;");
        return l;
    }

    private static HBox statGroup(javafx.scene.Node icon, Label label) {
        HBox g = new HBox(2, icon, label);
        g.setAlignment(Pos.CENTER_LEFT);
        return g;
    }

    /** 矢量小钱袋图标（与设计稿统计行图标对应，不依赖 emoji 字体）。 */
    private static javafx.scene.Node bagIcon() {
        Rectangle knot = new Rectangle(2.6, 0.5, 2.8, 2);
        knot.setFill(Color.web("#8a6a3a"));
        Ellipse body = new Ellipse(4, 5.2, 3.5, 3.2);
        body.setFill(Color.web("#C9B08A"));
        body.setStroke(Color.web("#6b5230"));
        return new Group(knot, body);
    }

    /** 矢量小金币图标。 */
    private static javafx.scene.Node coinIcon() {
        Circle c = new Circle(4, 4.5, 3.6, Color.web("#E4C579"));
        c.setStroke(Color.web("#8a6a3a"));
        Circle inner = new Circle(4, 4.5, 1.6, Color.web("#8a6a3a"));
        return new Group(c, inner);
    }

    /** 刷新昵称/种族/等级/经验条/统计（只在 FX 线程调用）。 */
    public void refreshBubble() {
        Race race = config.raceForLevel(data.getLevel());
        nameLabel.setText(config.getNickname());
        raceLabel.setText(race.getRaceName());
        levelBadge.setText("Lv." + data.getLevel());
        int need = config.expToNext(data.getLevel());
        double ratio = Math.min(1.0, data.getExp() / (double) need);
        // 绿色填充宽度随进度变化；有经验时至少 2px 保证可见
        expFill.setPrefWidth(ratio > 0 ? Math.max(2, 194 * ratio) : 0);
        expLabel.setText("EXP " + data.getExp() + " / " + need
                + " · " + String.format("%.1f", ratio * 100) + "%");
        // 中文与数字间不留空格，控制统计行总宽在面板内宽(196px)以内，避免 HBox 压缩截断
        statsCleaned.setText("已清理" + data.getTotalCleaned() + "件");
        statsFreed.setText("释放" + FileUtil.formatSize(data.getTotalFreedBytes()));
        statsCoins.setText("金币" + data.getCoins());
        Tooltip.install(expBarPane, new Tooltip("距离下一级还需 " + Math.max(0, need - data.getExp()) + " 经验"));
    }

    // ---------------- 鼠标交互 ----------------

    private void installMouseHandlers(Pane root) {
        // 拖动：记录按下点与窗口左上角的偏移，拖动时同步移动 Stage
        root.setOnMousePressed(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                dragOffsetX = e.getScreenX() - petStage.getX();
                dragOffsetY = e.getScreenY() - petStage.getY();
            }
        });
        root.setOnMouseDragged(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                petStage.setX(e.getScreenX() - dragOffsetX);
                petStage.setY(e.getScreenY() - dragOffsetY);
            }
        });
        root.setOnMouseReleased(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                data.setStageX(petStage.getX());
                data.setStageY(petStage.getY());
                saveAsync();
            }
        });
        // 双击逗宠物
        root.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                petView.playHappy();
            }
        });
    }

    private void installContextMenu(Pane root) {
        MenuItem scanItem = new MenuItem("扫描回收站 / 投喂");
        scanItem.setOnAction(e -> showScanWindow());
        MenuItem quickItem = new MenuItem("一键清空回收站");
        quickItem.setOnAction(e -> {
            showScanWindow();
            scanWindow.quickClean();
        });
        MenuItem roadmapItem = new MenuItem("进化路线图");
        roadmapItem.setOnAction(e -> new RoadmapWindow(this).show());
        MenuItem settingsItem = new MenuItem("设置");
        settingsItem.setOnAction(e -> new SettingsWindow(this).show());
        MenuItem sleepItem = new MenuItem("睡觉 / 唤醒");
        sleepItem.setOnAction(e -> petView.setSleeping(!petView.isSleeping()));
        MenuItem bubbleItem = new MenuItem("显示 / 隐藏信息气泡");
        bubbleItem.setOnAction(e -> {
            config.getUi().setBubbleVisible(!config.getUi().isBubbleVisible());
            onSettingsChanged();
            configService.save(config);
        });
        MenuItem hideItem = new MenuItem("隐藏宠物（托盘可找回）");
        hideItem.setOnAction(e -> petStage.hide());
        MenuItem exitItem = new MenuItem("退出");
        exitItem.setOnAction(e -> exitApp());

        ContextMenu menu = new ContextMenu(scanItem, quickItem, roadmapItem, settingsItem, new SeparatorMenuItem(),
                sleepItem, bubbleItem, hideItem, new SeparatorMenuItem(), exitItem);
        // 右键菜单弹层也套地狱主题（Popup 的 Scene 独立于主场景）
        menu.showingProperty().addListener((obs, was, showing) -> {
            if (showing && menu.getScene() != null) {
                org.example.demo.ui.Theme.apply(menu.getScene());
            }
        });
        root.setOnContextMenuRequested(e -> menu.show(root, e.getScreenX(), e.getScreenY()));
        // 点击别处时收起菜单
        root.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> {
            if (e.getButton() != MouseButton.SECONDARY) {
                menu.hide();
            }
        });
    }

    private void positionStage(Stage stage) {
        if (data.getStageX() >= 0 && data.getStageY() >= 0) {
            stage.setX(data.getStageX());
            stage.setY(data.getStageY());
        } else {
            var bounds = Screen.getPrimary().getVisualBounds();
            stage.setX(bounds.getMaxX() - 270);
            stage.setY(bounds.getMaxY() - 330);
        }
    }

    // ---------------- 系统托盘 ----------------

    private void installTray() {
        if (!SystemTray.isSupported()) {
            AppLogger.info("系统托盘不可用，隐藏功能受限");
            return;
        }
        try {
            // 画一个 16x16 的宠物头像作为托盘图标
            BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            var g = img.createGraphics();
            g.setColor(new java.awt.Color(142, 208, 129));
            g.fillOval(1, 1, 14, 14);
            g.setColor(java.awt.Color.DARK_GRAY);
            g.fillOval(5, 6, 2, 2);
            g.fillOval(9, 6, 2, 2);
            g.dispose();

            java.awt.PopupMenu popup = new java.awt.PopupMenu();
            java.awt.MenuItem showItem = new java.awt.MenuItem("Show Pet");
            showItem.addActionListener(e -> Platform.runLater(() -> {
                petStage.show();
                petStage.toFront();
            }));
            java.awt.MenuItem scanItem = new java.awt.MenuItem("Scan Recycle Bin");
            scanItem.addActionListener(e -> Platform.runLater(this::showScanWindow));
            java.awt.MenuItem exitItem = new java.awt.MenuItem("Exit");
            exitItem.addActionListener(e -> Platform.runLater(this::exitApp));
            popup.add(showItem);
            popup.add(scanItem);
            popup.addSeparator();
            popup.add(exitItem);

            trayIcon = new TrayIcon(img, "桌面宠物", popup);
            trayIcon.setImageAutoSize(true);
            trayIcon.addActionListener(e -> Platform.runLater(() -> {
                petStage.show();
                petStage.toFront();
            }));
            SystemTray.getSystemTray().add(trayIcon);
            // 有托盘时隐藏窗口不退出程序
            Platform.setImplicitExit(false);
        } catch (Exception e) {
            AppLogger.warn("托盘初始化失败", e);
        }
    }

    // ---------------- 吞噬闭环 ----------------

    /**
     * 串行投喂：每个成功清理的文件播放一次吞噬动画，动画结束才加经验，
     * 若升级则先播升级特效再继续下一个。onFinished 在全部结束后回调。
     */
    public void feedResults(List<CleanResult> okResults, Runnable onFinished) {
        feedNext(okResults, 0, onFinished);
    }

    private void feedNext(List<CleanResult> results, int index, Runnable onFinished) {
        if (index >= results.size()) {
            if (!results.isEmpty()) {
                petView.playHappy();
            }
            if (onFinished != null) {
                onFinished.run();
            }
            return;
        }
        CleanResult r = results.get(index);
        petView.playEat(r.expGained(), () -> {
            Race before = config.raceForLevel(data.getLevel());
            data.recordClean(r.freedBytes());
            int levelUps = data.gainExp(r.expGained(), config);
            Race after = config.raceForLevel(data.getLevel());
            refreshBubble();
            saveAsync();
            if (levelUps > 0) {
                boolean evolved = after != before;
                if (evolved) {
                    petView.applyEvolution(after);
                }
                petView.playLevelUp(data.getLevel(), after, evolved,
                        () -> feedNext(results, index + 1, onFinished));
            } else {
                feedNext(results, index + 1, onFinished);
            }
        });
    }

    // ---------------- 自动提醒（不自动删除） ----------------

    private void restartAutoRemind() {
        if (autoRemindTl != null) {
            autoRemindTl.stop();
            autoRemindTl = null;
        }
        if (!config.getSafety().isAutoRemind()) {
            return;
        }
        int minutes = config.getSafety().getAutoRemindMinutes();
        autoRemindTl = new Timeline(new KeyFrame(Duration.minutes(minutes), e -> remindOnce()));
        autoRemindTl.setCycleCount(Timeline.INDEFINITE);
        autoRemindTl.play();
        AppLogger.info("自动提醒已开启（每 " + minutes + " 分钟扫描提醒，删除仍需确认）");
    }

    private void remindOnce() {
        try {
            RecycleBinService service = recycleService();
            ScanTask task = new ScanTask(service);
            task.setOnSucceeded(ev -> {
                int n = task.getValue().size();
                if (n > 0 && (scanWindow == null || !scanWindow.stage().isShowing())) {
                    Dialogs.info(petStage, "投喂提醒",
                            "回收站里有 " + n + " 件垃圾，右键宠物 → 扫描回收站，去投喂吧！");
                }
            });
            Thread t = new Thread(task, "auto-remind-scan");
            t.setDaemon(true);
            t.start();
        } catch (UnsupportedOperationException ex) {
            AppLogger.warn("自动提醒跳过：平台不支持", ex);
        }
    }

    // ---------------- 供 UI 层使用的访问器 ----------------

    public PetData data() {
        return data;
    }

    public PetDataService dataService() {
        return dataService;
    }

    public AppConfig config() {
        return config;
    }

    public ConfigService configService() {
        return configService;
    }

    public Stage petStage() {
        return petStage;
    }

    /** 懒加载平台回收站服务；不支持的平台抛 UnsupportedOperationException。 */
    public RecycleBinService recycleService() {
        if (recycleService == null) {
            recycleService = RecycleBinService.forCurrentOs();
        }
        return recycleService;
    }

    public void showScanWindow() {
        if (scanWindow == null) {
            scanWindow = new ScanWindow(this);
        }
        petStage.show();
        scanWindow.show();
    }

    /** 设置变更后的统一刷新入口。 */
    public void onSettingsChanged() {
        bubble.setVisible(config.getUi().isBubbleVisible());
        rebuildPetBackground();
        petView.applyEvolution(config.raceForLevel(data.getLevel()));
        refreshBubble();
        restartAutoRemind();
    }

    /** 存档写盘放后台线程，避免阻塞 FX 线程。 */
    public void saveAsync() {
        Thread t = new Thread(() -> dataService.save(data), "pet-save");
        t.setDaemon(true);
        t.start();
    }

    private void exitApp() {
        AppLogger.info("程序退出，保存存档");
        dataService.save(data); // 退出时同步保存，确保落盘
        if (trayIcon != null && SystemTray.isSupported()) {
            SystemTray.getSystemTray().remove(trayIcon);
        }
        Platform.exit();
        System.exit(0); // 同时结束 AWT 托盘线程
    }

    @Override
    public void stop() {
        dataService.save(data);
    }

    public static void main(String[] args) {
        launch(args);
    }
}