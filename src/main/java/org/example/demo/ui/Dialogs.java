package org.example.demo.ui;

import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.example.demo.model.CleanResult;
import org.example.demo.model.TrashItem;
import org.example.demo.util.FileUtil;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 职责：所有需要"二次确认"的对话框。
 *
 * 关键方法：
 * - confirmClean(...)：清理前确认。展示文件数量、总大小、文件清单与不可恢复警告，
 *   必须勾选"我已了解"复选框后确认按钮才可用（防手滑双击）。
 * - showFailures(...)：清理失败明细（权限不足 / 文件占用等），便于排查。
 *
 * 注意：必须在 JavaFX 线程调用；showAndWait 会阻塞调用处直到用户选择。
 */
public final class Dialogs {

    private Dialogs() {
    }

    /** 清理二次确认。返回 true 表示用户明确同意永久删除。 */
    public static boolean confirmClean(Window owner, List<TrashItem> items) {
        long totalBytes = items.stream().mapToLong(i -> Math.max(0, i.getSize())).sum();
        String preview = items.stream()
                .limit(12)
                .map(i -> "· " + i.getDisplayName() + "  (" + i.getSizeText() + ")")
                .collect(Collectors.joining("\n"));
        if (items.size() > 12) {
            preview += "\n· ... 等共 " + items.size() + " 项";
        }

        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle("清理确认");
        dialog.initOwner(owner);
        dialog.setHeaderText("即将永久删除 " + items.size() + " 项，共 " + FileUtil.formatSize(totalBytes));

        Label warning = new Label("这些文件将从回收站中彻底删除，无法再恢复！");
        warning.setStyle("-fx-text-fill: #ef4444; -fx-font-weight: bold;");
        TextArea list = new TextArea(preview);
        list.setEditable(false);
        list.setPrefRowCount(9);
        CheckBox ack = new CheckBox("我已核对清单，了解这些文件将被永久删除");
        VBox content = new VBox(10, warning, list, ack);
        dialog.getDialogPane().setContent(content);

        ButtonType okType = new ButtonType("确认喂给宠物", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);
        Button okBtn = (Button) dialog.getDialogPane().lookupButton(okType);
        // 关键防线：不勾选说明就无法点确认
        okBtn.disableProperty().bind(ack.selectedProperty().not());
        dialog.setResultConverter(bt -> bt == okType);
        Theme.styleDialog(dialog.getDialogPane());
        return dialog.showAndWait().orElse(false);
    }

    /** 展示清理失败明细。 */
    public static void showFailures(Window owner, List<CleanResult> failures) {
        String detail = failures.stream()
                .map(r -> "× " + r.item().getDisplayName() + "\n   原因: " + r.failReason())
                .collect(Collectors.joining("\n\n"));
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.initOwner(owner);
        alert.setTitle("部分垃圾没吃掉");
        alert.setHeaderText(failures.size() + " 项清理失败（未获得经验）");
        TextArea area = new TextArea(detail);
        area.setEditable(false);
        area.setPrefRowCount(12);
        area.setPrefColumnCount(50);
        alert.getDialogPane().setContent(area);
        Theme.styleDialog(alert.getDialogPane());
        alert.showAndWait();
    }

    /** 简单信息弹窗。 */
    public static void info(Window owner, String title, String msg) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
        alert.initOwner(owner);
        alert.setTitle(title);
        alert.setHeaderText(null);
        Theme.styleDialog(alert.getDialogPane());
        alert.showAndWait();
    }
}