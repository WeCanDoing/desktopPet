package org.example.demo.ui;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Stage;
import org.example.demo.DesktopPetApp;
import org.example.demo.config.AppConfig;
import org.example.demo.config.BackgroundPreset;
import org.example.demo.config.Race;
import org.example.demo.model.PetData;
import org.example.demo.util.AppLogger;
import org.example.demo.util.FileUtil;

import java.awt.Desktop;
import java.util.stream.Collectors;

/**
 * 职责：设置面板（读写 config.json）。
 * 昵称自定义、经验曲线（基数/指数/单文件基础经验）、安全模式、自动提醒间隔、
 * 一键清空开关、信息气泡开关、种族表预览、重置宠物数据、打开配置/日志。
 *
 * 注意：
 * - "自动提醒"只后台扫描并弹窗提醒，删除仍需人工确认，绝不自动删除。
 * - 重置数据需要二次确认。
 * - 保存即写 config.json 并热生效（app.onSettingsChanged）。
 */
public class SettingsWindow {

    private final DesktopPetApp app;
    private final Stage stage = new Stage();

    public SettingsWindow(DesktopPetApp app) {
        this.app = app;
        AppConfig cfg = app.config();
        PetData d = app.data();

        TextField nicknameField = new TextField(cfg.getNickname());
        nicknameField.setPromptText("宠物昵称");
        nicknameField.setPrefWidth(180);

        Spinner<Integer> baseExpSpinner = new Spinner<>(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 100, cfg.getCurve().getBaseExpPerFile()));
        Spinner<Integer> curveBaseSpinner = new Spinner<>(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(10, 100000, cfg.getCurve().getBase(), 10));
        Spinner<Double> curveGrowthSpinner = new Spinner<>(
                new SpinnerValueFactory.DoubleSpinnerValueFactory(1.0, 3.0, cfg.getCurve().getGrowth(), 0.1));
        Spinner<Integer> remindMinutesSpinner = new Spinner<>(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 1440, cfg.getSafety().getAutoRemindMinutes(), 5));
        baseExpSpinner.setEditable(true);
        curveBaseSpinner.setEditable(true);
        curveGrowthSpinner.setEditable(true);
        remindMinutesSpinner.setEditable(true);
        remindMinutesSpinner.setPrefWidth(90);

        CheckBox safeModeBox = new CheckBox("安全模式（仅扫描，不删除）");
        safeModeBox.setSelected(cfg.getSafety().isSafeMode());
        CheckBox autoRemindBox = new CheckBox("自动提醒（定时扫描并提醒，删除仍需确认）");
        autoRemindBox.setSelected(cfg.getSafety().isAutoRemind());
        CheckBox quickCleanBox = new CheckBox("启用一键清空回收站入口（仍需二次确认）");
        quickCleanBox.setSelected(cfg.getSafety().isQuickCleanEnabled());
        CheckBox bubbleBox = new CheckBox("显示宠物信息气泡（昵称/种族/经验条）");
        bubbleBox.setSelected(cfg.getUi().isBubbleVisible());

        // 背景预设切换（宠物立即生效；功能窗口下次打开生效）
        ComboBox<String> petBgBox = new ComboBox<>();
        ComboBox<String> winBgBox = new ComboBox<>();
        for (BackgroundPreset p : cfg.getBackground().getPresets()) {
            petBgBox.getItems().add(p.getLabel());
            winBgBox.getItems().add(p.getLabel());
        }
        petBgBox.getSelectionModel().select(labelOf(cfg, cfg.getBackground().getPet()));
        winBgBox.getSelectionModel().select(labelOf(cfg, cfg.getBackground().getWindow()));
        Label bgHint = new Label("宠物背景保存后立即生效；窗口背景于下次打开窗口时生效");
        bgHint.getStyleClass().add("hell-hint");

        Label racesLabel = new Label("种族表: " + cfg.getRaces().stream()
                .map(r -> r.getRaceName() + "(Lv." + r.getMinLevel() + ")")
                .collect(Collectors.joining(" → ")));
        racesLabel.getStyleClass().add("hell-stats");
        racesLabel.setWrapText(true);

        Label statsLabel = new Label("当前: " + cfg.getNickname() + " · "
                + cfg.raceForLevel(d.getLevel()).getRaceName() + " Lv." + d.getLevel()
                + " · 累计清理 " + d.getTotalCleaned() + " 件"
                + " · 累计释放 " + FileUtil.formatSize(d.getTotalFreedBytes())
                + " · 金币 " + d.getCoins());
        Label pathLabel = new Label("配置: " + app.configService().getConfigFile()
                + "\n存档: " + app.dataService().getSaveFile()
                + "\n日志: " + AppLogger.getLogDir());
        pathLabel.getStyleClass().add("hell-hint");

        Button saveBtn = new Button("保存设置");
        saveBtn.getStyleClass().add("feed-button");
        saveBtn.setOnAction(e -> {
            commitSpinner(baseExpSpinner);
            commitSpinner(curveBaseSpinner);
            commitSpinner(curveGrowthSpinner);
            commitSpinner(remindMinutesSpinner);
            String nick = nicknameField.getText() == null ? "" : nicknameField.getText().trim();
            if (!nick.isEmpty()) {
                cfg.setNickname(nick);
            }
            cfg.getCurve().setBaseExpPerFile(baseExpSpinner.getValue());
            cfg.getCurve().setBase(curveBaseSpinner.getValue());
            cfg.getCurve().setGrowth(curveGrowthSpinner.getValue());
            cfg.getSafety().setSafeMode(safeModeBox.isSelected());
            cfg.getSafety().setAutoRemind(autoRemindBox.isSelected());
            cfg.getSafety().setAutoRemindMinutes(remindMinutesSpinner.getValue());
            cfg.getSafety().setQuickCleanEnabled(quickCleanBox.isSelected());
            cfg.getUi().setBubbleVisible(bubbleBox.isSelected());
            cfg.getBackground().setPet(idOf(cfg, petBgBox.getValue()));
            cfg.getBackground().setWindow(idOf(cfg, winBgBox.getValue()));
            app.configService().save(cfg);
            app.onSettingsChanged();
            stage.close();
        });

        Button resetBtn = new Button("重置宠物数据");
        resetBtn.getStyleClass().add("danger-button");
        resetBtn.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "等级、经验、累计清理记录将全部清零，确定重置吗？", ButtonType.YES, ButtonType.NO);
            confirm.initOwner(stage);
            confirm.setHeaderText("重置宠物");
            Theme.styleDialog(confirm.getDialogPane());
            if (confirm.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) {
                d.reset();
                app.saveAsync();
                app.onSettingsChanged();
                statsLabel.setText("已重置：Lv.1 · " + cfg.raceForLevel(1).getRaceName());
            }
        });

        Button configBtn = new Button("打开配置文件");
        configBtn.setOnAction(e -> openInExplorer(app.configService().getConfigFile().toFile()));
        Button logBtn = new Button("打开日志目录");
        logBtn.setOnAction(e -> openInExplorer(AppLogger.getLogDir().toFile()));

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(16));
        grid.addRow(0, new Label("宠物昵称:"), nicknameField);
        grid.addRow(1, new Label("单文件基础经验:"), baseExpSpinner);
        grid.addRow(2, new Label("升级曲线基数:"), curveBaseSpinner);
        grid.addRow(3, new Label("升级曲线指数:"), curveGrowthSpinner);
        Label formula = new Label("升级所需经验 = 基数 × 等级^指数");
        formula.getStyleClass().add("hell-hint");
        grid.add(formula, 1, 4);
        grid.add(safeModeBox, 0, 5, 2, 1);
        grid.add(new HBox(10, autoRemindBox, new Label("间隔(分钟):"), remindMinutesSpinner), 0, 6, 2, 1);
        grid.add(quickCleanBox, 0, 7, 2, 1);
        grid.add(bubbleBox, 0, 8, 2, 1);
        grid.addRow(9, new Label("宠物背景:"), petBgBox);
        grid.addRow(10, new Label("窗口背景:"), winBgBox);
        grid.add(bgHint, 0, 11, 2, 1);
        grid.add(racesLabel, 0, 12, 2, 1);
        grid.add(statsLabel, 0, 13, 2, 1);
        grid.add(pathLabel, 0, 14, 2, 1);
        grid.add(new HBox(10, saveBtn, resetBtn, configBtn, logBtn), 0, 15, 2, 1);

        stage.setTitle("熔核配置 · 宠物设置");
        stage.initOwner(app.petStage());
        Scene scene = new Scene(Theme.withBackground(grid, app.config()), 640, 720);
        Theme.apply(scene);
        stage.setScene(scene);
    }

    private static String labelOf(AppConfig cfg, String id) {
        BackgroundPreset p = cfg.getBackground().preset(id);
        return p != null ? p.getLabel() : cfg.getBackground().getPresets().get(0).getLabel();
    }

    private static String idOf(AppConfig cfg, String label) {
        for (BackgroundPreset p : cfg.getBackground().getPresets()) {
            if (p.getLabel().equals(label)) {
                return p.getId();
            }
        }
        return cfg.getBackground().getPet();
    }

    private static void openInExplorer(java.io.File file) {
        try {
            // 用系统文件管理器打开（AWT Desktop，需 java.desktop 模块）
            Desktop.getDesktop().open(file);
        } catch (Exception ex) {
            AppLogger.warn("打开失败: " + file, ex);
        }
    }

    /** 可编辑 Spinner 手动输入后失焦不会自动提交，这里强制把文本提交为值。 */
    private static <T> void commitSpinner(Spinner<T> spinner) {
        if (spinner.isEditable()) {
            String text = spinner.getEditor().getText();
            SpinnerValueFactory<T> vf = spinner.getValueFactory();
            if (vf != null && text != null) {
                try {
                    @SuppressWarnings("unchecked")
                    T value = (T) vf.getConverter().fromString(text);
                    vf.setValue(value);
                } catch (Exception ignore) {
                    // 非法输入保持原值
                }
            }
        }
    }

    public void show() {
        stage.show();
        stage.toFront();
    }
}