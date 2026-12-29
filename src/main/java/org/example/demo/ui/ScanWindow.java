package org.example.demo.ui;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.example.demo.DesktopPetApp;
import org.example.demo.model.CleanResult;
import org.example.demo.model.TrashItem;
import org.example.demo.recycle.TrashCleaner;
import org.example.demo.service.CleanTask;
import org.example.demo.service.ScanTask;
import org.example.demo.util.AppLogger;
import org.example.demo.util.FileUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 职责：回收站扫描窗口。文件清单展示（名称/类型/大小/删除时间/来源路径）、
 * 筛选（类型/最小大小/关键字）、全选/单选、扫描进度与取消、安全模式、
 * 二次确认后发起清理并把结果交给宠物播放吞噬动画。
 *
 * 线程模型：
 * - 扫描/删除全部走 ScanTask / CleanTask 后台线程；
 * - 表格与按钮状态只在 JavaFX 线程更新（Task 回调天然在 FX 线程）。
 *
 * 注意：安全模式勾选时"喂给宠物"按钮禁用，只能看不能删。
 */
public class ScanWindow {

    private final DesktopPetApp app;
    private final Stage stage = new Stage();

    private final ObservableList<TrashItem> allItems = FXCollections.observableArrayList();
    private final FilteredList<TrashItem> filtered = new FilteredList<>(allItems, i -> true);

    private final Button scanBtn = new Button("扫描回收站");
    private final Button stopBtn = new Button("紧急停止");
    private final Button feedBtn = new Button("喂给宠物");
    private final Button quickBtn = new Button("一键清空回收站");
    private final CheckBox safeModeBox = new CheckBox("安全模式（仅扫描，不删除）");
    private final ComboBox<String> categoryBox = new ComboBox<>();
    private final TextField minSizeField = new TextField();
    private final TextField keywordField = new TextField();
    private final Label summaryLabel = new Label("已选 0 项，共 0 B");
    private final Label statusLabel = new Label("就绪");
    private final ProgressBar progressBar = new ProgressBar(0);
    private final TableView<TrashItem> table = new TableView<>();

    private ScanTask scanTask;
    private CleanTask cleanTask;
    private boolean busy = false;
    /** 一键清空：扫描完成后自动全选并进入确认流程 */
    private boolean pendingQuickClean = false;

    public ScanWindow(DesktopPetApp app) {
        this.app = app;
        stage.setTitle("地狱熔炉 · 回收站净化");
        stage.initOwner(app.petStage());
        Scene scene = new Scene(Theme.withBackground(buildRoot(), app.config()), 980, 620);
        Theme.apply(scene);
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> emergencyStop());
    }

    private BorderPane buildRoot() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(10));
        root.setTop(buildToolbar());
        root.setCenter(table);
        root.setBottom(buildBottom());
        return root;
    }

    private VBox buildToolbar() {
        safeModeBox.setSelected(app.config().getSafety().isSafeMode());
        safeModeBox.selectedProperty().addListener((o, ov, nv) -> {
            app.config().getSafety().setSafeMode(nv);
            app.configService().save(app.config());
            updateButtons();
        });

        categoryBox.getItems().addAll("全部类型", "文件夹", "图片", "文档", "影音", "压缩包", "其他");
        categoryBox.getSelectionModel().selectFirst();
        minSizeField.setPromptText("最小大小(KB)");
        minSizeField.setPrefWidth(110);
        keywordField.setPromptText("文件名关键字");
        keywordField.setPrefWidth(160);
        categoryBox.setOnAction(e -> updateFilter());
        minSizeField.textProperty().addListener((o, ov, nv) -> updateFilter());
        keywordField.textProperty().addListener((o, ov, nv) -> updateFilter());

        Button selectAllBtn = new Button("全选(当前筛选)");
        selectAllBtn.setOnAction(e -> filtered.forEach(i -> i.setSelected(true)));
        Button clearSelBtn = new Button("清空选择");
        clearSelBtn.setOnAction(e -> allItems.forEach(i -> i.setSelected(false)));

        scanBtn.setOnAction(e -> startScan());
        stopBtn.setOnAction(e -> emergencyStop());
        stopBtn.setDisable(true);
        stopBtn.setTooltip(new Tooltip("立即取消扫描或删除任务；已删除的文件不会恢复"));
        feedBtn.setOnAction(e -> startFeed());
        feedBtn.getStyleClass().add("feed-button");
        quickBtn.setOnAction(e -> quickClean());
        quickBtn.getStyleClass().add("danger-button");
        quickBtn.setTooltip(new Tooltip("扫描全部 → 全选 → 二次确认 → 清空回收站"));
        quickBtn.setVisible(app.config().getSafety().isQuickCleanEnabled());
        quickBtn.setManaged(quickBtn.isVisible());

        Label title = new Label("地狱熔炉 · 回收站净化");
        title.getStyleClass().add("hell-title");
        HBox line1 = new HBox(8, scanBtn, stopBtn, new Separator(), safeModeBox, spacer(), quickBtn, feedBtn);
        line1.setAlignment(Pos.CENTER_LEFT);
        HBox line2 = new HBox(8, new Label("筛选:"), categoryBox, minSizeField, keywordField,
                selectAllBtn, clearSelBtn);
        line2.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(8, title, line1, line2);
        box.setPadding(new Insets(0, 0, 10, 0));
        buildTable();
        return box;
    }

    private void buildTable() {
        table.setEditable(true); // 勾选列需要
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        table.setPlaceholder(new Label("点击「扫描回收站」看看今天有什么好吃的"));

        TableColumn<TrashItem, Boolean> selCol = new TableColumn<>("选");
        selCol.setPrefWidth(40);
        selCol.setEditable(true);
        selCol.setCellValueFactory(cd -> cd.getValue().selectedProperty());
        selCol.setCellFactory(CheckBoxTableCell.forTableColumn(selCol));

        // 全部用 lambda 取值，避免 PropertyValueFactory 反射（模块化下需要 opens，且无编译期检查）
        TableColumn<TrashItem, String> nameCol = new TableColumn<>("文件名");
        nameCol.setPrefWidth(220);
        nameCol.setCellValueFactory(cd ->
                new javafx.beans.property.ReadOnlyStringWrapper(cd.getValue().getDisplayName()));

        TableColumn<TrashItem, String> catCol = new TableColumn<>("类型");
        catCol.setPrefWidth(70);
        catCol.setCellValueFactory(cd ->
                new javafx.beans.property.ReadOnlyStringWrapper(cd.getValue().getCategory()));

        TableColumn<TrashItem, Number> sizeCol = new TableColumn<>("大小");
        sizeCol.setPrefWidth(90);
        // 用真实字节数做单元格值，保证点击表头按数值排序；显示时再格式化
        sizeCol.setCellValueFactory(cd ->
                new javafx.beans.property.ReadOnlyObjectWrapper<>(cd.getValue().getSize()));
        sizeCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : FileUtil.formatSize(item.longValue()));
            }
        });

        TableColumn<TrashItem, String> timeCol = new TableColumn<>("删除时间");
        timeCol.setPrefWidth(130);
        timeCol.setCellValueFactory(cd ->
                new javafx.beans.property.ReadOnlyStringWrapper(cd.getValue().getDeleteTimeText()));

        TableColumn<TrashItem, String> fromCol = new TableColumn<>("来源路径");
        fromCol.setPrefWidth(280);
        fromCol.setCellValueFactory(cd ->
                new javafx.beans.property.ReadOnlyStringWrapper(cd.getValue().getOriginalPath()));

        TableColumn<TrashItem, String> statusCol = new TableColumn<>("状态");
        statusCol.setPrefWidth(160);
        statusCol.setCellValueFactory(cd -> cd.getValue().statusProperty());
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty ? null : item);
                if (item != null && item.startsWith("失败")) {
                    setStyle("-fx-text-fill: #ef4444;");
                } else if (item != null && item.startsWith("已吞噬")) {
                    setStyle("-fx-text-fill: #ff9d6b;");
                } else {
                    setStyle("");
                }
            }
        });

        table.getColumns().setAll(List.of(selCol, nameCol, catCol, sizeCol, timeCol, fromCol, statusCol));
        SortedList<TrashItem> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);

        // 勾选变化时刷新汇总与按钮状态
        allItems.addListener((ListChangeListener<TrashItem>) c -> {
            while (c.next()) {
                for (TrashItem item : c.getAddedSubList()) {
                    item.selectedProperty().addListener((o, ov, nv) -> updateSummary());
                }
            }
            updateSummary();
        });
    }

    private HBox buildBottom() {
        progressBar.setPrefWidth(220);
        HBox box = new HBox(12, summaryLabel, spacer(), statusLabel, progressBar);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(10, 0, 0, 0));
        return box;
    }

    // ---------------- 筛选 ----------------

    private void updateFilter() {
        String cat = categoryBox.getValue();
        String keyword = keywordField.getText() == null ? "" : keywordField.getText().trim().toLowerCase();
        long minBytes;
        try {
            minBytes = (long) (Double.parseDouble(minSizeField.getText().trim()) * 1024);
        } catch (NumberFormatException e) {
            minBytes = 0;
        }
        final long minB = minBytes;
        filtered.setPredicate(item ->
                ("全部类型".equals(cat) || cat.equals(item.getCategory()))
                        && item.getSize() >= minB
                        && (keyword.isEmpty() || item.getDisplayName().toLowerCase().contains(keyword)));
        updateSummary();
    }

    private List<TrashItem> selectedItems() {
        List<TrashItem> list = new ArrayList<>();
        for (TrashItem i : allItems) {
            if (i.isSelected()) {
                list.add(i);
            }
        }
        return list;
    }

    private void updateSummary() {
        List<TrashItem> sel = selectedItems();
        long bytes = sel.stream().mapToLong(i -> Math.max(0, i.getSize())).sum();
        summaryLabel.setText("已选 " + sel.size() + " 项，共 " + FileUtil.formatSize(bytes));
        feedBtn.setText(sel.isEmpty() ? "喂给宠物" : "喂给宠物 (" + sel.size() + ")");
        updateButtons();
    }

    private void updateButtons() {
        boolean canFeed = !busy && !safeModeBox.isSelected() && !selectedItems().isEmpty();
        feedBtn.setDisable(!canFeed);
        if (safeModeBox.isSelected() && !selectedItems().isEmpty()) {
            feedBtn.setTooltip(new Tooltip("安全模式已开启：只能扫描查看，不能删除"));
        } else {
            feedBtn.setTooltip(null);
        }
        scanBtn.setDisable(busy);
        stopBtn.setDisable(!busy);
        quickBtn.setDisable(busy || safeModeBox.isSelected());
    }

    /**
     * 一键清空：未扫描则先扫描，扫描完成后自动全选并进入二次确认流程。
     * 安全底线不变：仍必须经过确认对话框勾选后才真正删除。
     */
    public void quickClean() {
        if (busy || safeModeBox.isSelected() || !app.config().getSafety().isQuickCleanEnabled()) {
            return;
        }
        if (allItems.isEmpty()) {
            pendingQuickClean = true;
            startScan();
        } else {
            filtered.forEach(i -> i.setSelected(true));
            startFeed();
        }
    }

    // ---------------- 扫描 ----------------

    private void startScan() {
        if (busy) {
            return;
        }
        try {
            app.recycleService(); // 平台不支持时在此抛出，给出友好提示
        } catch (UnsupportedOperationException ex) {
            Dialogs.info(stage, "不支持的平台", ex.getMessage());
            return;
        }
        busy = true;
        updateButtons();
        allItems.clear();
        scanTask = new ScanTask(app.recycleService());
        statusLabel.textProperty().bind(scanTask.messageProperty());
        progressBar.progressProperty().bind(scanTask.progressProperty());
        scanTask.setOnSucceeded(e -> {
            finishTask();
            allItems.setAll(scanTask.getValue());
            AppLogger.info("UI 已加载扫描结果 " + allItems.size() + " 项");
            if (pendingQuickClean) {
                pendingQuickClean = false;
                if (allItems.isEmpty()) {
                    statusLabel.setText("回收站已是空的，无需清理");
                } else {
                    filtered.forEach(i -> i.setSelected(true));
                    startFeed();
                }
            }
        });
        scanTask.setOnCancelled(e -> {
            finishTask();
            pendingQuickClean = false;
            statusLabel.setText("扫描已取消");
        });
        scanTask.setOnFailed(e -> {
            finishTask();
            pendingQuickClean = false;
            Dialogs.info(stage, "扫描失败", String.valueOf(scanTask.getException()));
        });
        Thread t = new Thread(scanTask, "recycle-scan");
        t.setDaemon(true);
        t.start();
    }

    // ---------------- 清理 + 投喂 ----------------

    private void startFeed() {
        List<TrashItem> selected = selectedItems();
        if (busy || selected.isEmpty() || safeModeBox.isSelected()) {
            return;
        }
        // 二次确认：清单 + 总大小 + 不可恢复警告 + 勾选确认
        if (!Dialogs.confirmClean(stage, selected)) {
            return;
        }
        busy = true;
        updateButtons();
        selected.forEach(i -> i.setStatus("清理中..."));
        cleanTask = new CleanTask(selected, new TrashCleaner(app.recycleService(), app.config()));
        statusLabel.textProperty().bind(cleanTask.messageProperty());
        progressBar.progressProperty().bind(cleanTask.progressProperty());

        Runnable onDone = () -> {
            finishTask();
            List<CleanResult> results = cleanTask.getResultsSafe();
            List<CleanResult> ok = results.stream().filter(CleanResult::success).toList();
            List<CleanResult> fail = results.stream().filter(r -> !r.success()).toList();
            for (CleanResult r : fail) {
                r.item().setStatus("失败: " + r.failReason());
            }
            for (CleanResult r : ok) {
                r.item().setStatus("已吞噬 +" + r.expGained() + " EXP");
            }
            // 宠物逐个播放吞噬动画 → 加经验 → 升级判断（全部在 FX 线程）
            app.feedResults(ok, () -> {
                allItems.removeAll(ok.stream().map(CleanResult::item).toList());
                updateSummary();
                if (!fail.isEmpty()) {
                    Dialogs.showFailures(stage, fail);
                }
            });
        };
        cleanTask.setOnSucceeded(e -> onDone.run());
        cleanTask.setOnCancelled(e -> onDone.run()); // 紧急停止：已删除的照常投喂
        cleanTask.setOnFailed(e -> {
            finishTask();
            Dialogs.info(stage, "清理任务异常", String.valueOf(cleanTask.getException()));
        });
        Thread t = new Thread(cleanTask, "recycle-clean");
        t.setDaemon(true);
        t.start();
    }

    /** 紧急停止：取消当前扫描/删除任务。 */
    private void emergencyStop() {
        if (scanTask != null && scanTask.isRunning()) {
            scanTask.cancel();
        }
        if (cleanTask != null && cleanTask.isRunning()) {
            cleanTask.cancel();
        }
    }

    private void finishTask() {
        busy = false;
        statusLabel.textProperty().unbind();
        progressBar.progressProperty().unbind();
        progressBar.setProgress(0);
        updateButtons();
    }

    public void show() {
        stage.show();
        stage.toFront();
        if (allItems.isEmpty() && !busy) {
            Platform.runLater(this::startScan); // 打开即自动扫描一次
        }
    }

    public Stage stage() {
        return stage;
    }

    // ---------------- 小工具 ----------------

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    /** 简单竖分隔线。 */
    private static class Separator extends javafx.scene.control.Separator {
        Separator() {
            setOrientation(javafx.geometry.Orientation.VERTICAL);
        }
    }
}