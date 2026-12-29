package org.example.demo.ui;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;
import org.example.demo.config.AppConfig;
import org.example.demo.config.BackgroundPreset;
import org.example.demo.util.AppLogger;

/**
 * 职责：地狱主题统一装配 + 背景预设解析。
 *
 * - apply(scene)：挂 hell.css 样式表。
 * - withBackground(content, cfg)：按 config.background.window 选预设铺窗口背景
 *   （图片/渐变/纯色）+ 半透明暗色遮罩 + 内容层。
 * - petBackground(preset)：宠物悬浮窗的背景卡片（240x300 圆角）；
 *   预设 none 返回 null，宠物保持完全透明悬浮。
 * - styleDialog(pane)：对话框场景延迟挂载样式。
 */
public final class Theme {

    public static final String CSS = "/css/hell.css";
    private static final String FALLBACK_BG = "/images/ui/hell_bg.png";
    /** 宠物悬浮窗逻辑尺寸（与 DesktopPetApp 的 root 保持一致） */
    public static final double PET_W = 240;
    public static final double PET_H = 300;

    private Theme() {
    }

    public static void apply(Scene scene) {
        var url = Theme.class.getResource(CSS);
        if (url != null) {
            scene.getStylesheets().add(url.toExternalForm());
        } else {
            AppLogger.warn("主题样式缺失: " + CSS, null);
        }
    }

    /** 窗口背景：按配置预设 + 暗遮罩 + 内容，三层 StackPane。 */
    public static StackPane withBackground(Node content, AppConfig cfg) {
        StackPane stack = new StackPane();
        BackgroundPreset preset = null;
        if (cfg != null) {
            preset = cfg.getBackground().preset(cfg.getBackground().getWindow());
        }
        if (preset == null) {
            preset = new BackgroundPreset("hell_cave", "地狱熔岩", BackgroundPreset.KIND_IMAGE, FALLBACK_BG);
        }
        Node bg = createBackgroundNode(preset);
        if (bg instanceof ImageView iv) {
            iv.fitWidthProperty().bind(stack.widthProperty());
            iv.fitHeightProperty().bind(stack.heightProperty());
        } else if (bg instanceof Region r) {
            r.prefWidthProperty().bind(stack.widthProperty());
            r.prefHeightProperty().bind(stack.heightProperty());
        }
        Region veil = new Region();
        veil.setStyle("-fx-background-color: rgba(8,4,3,0.40);");
        veil.setMouseTransparent(true);
        stack.getChildren().addAll(bg, veil, content);
        return stack;
    }

    /**
     * 按预设创建背景节点：image → ImageView；gradient → 渐变 Region；
     * none/未知 → 纯暗色 Region（窗口不允许真透明，保证文字可读）。
     */
    public static Node createBackgroundNode(BackgroundPreset preset) {
        if (BackgroundPreset.KIND_IMAGE.equals(preset.getKind())) {
            var url = Theme.class.getResource(preset.getValue());
            if (url != null) {
                ImageView bg = new ImageView(new Image(url.toExternalForm(), true));
                bg.setPreserveRatio(false);
                bg.setMouseTransparent(true);
                return bg;
            }
            AppLogger.warn("背景图缺失: " + preset.getValue(), null);
        }
        Region r = new Region();
        String paint = BackgroundPreset.KIND_GRADIENT.equals(preset.getKind())
                ? preset.getValue() : "#120806";
        r.setStyle("-fx-background-color: " + paint + ";");
        r.setMouseTransparent(true);
        return r;
    }

    /**
     * 宠物悬浮窗背景卡片：圆角裁切，铺满 240x300。
     * 预设 null 或 none 返回 null（保持透明悬浮）。
     */
    public static Node petBackground(BackgroundPreset preset) {
        if (preset == null || BackgroundPreset.KIND_NONE.equals(preset.getKind())) {
            return null;
        }
        Node node = createBackgroundNode(preset);
        if (node instanceof ImageView iv) {
            iv.setFitWidth(PET_W);
            iv.setFitHeight(PET_H);
            Rectangle clip = new Rectangle(PET_W, PET_H);
            clip.setArcWidth(28);
            clip.setArcHeight(28);
            iv.setClip(clip);
        } else if (node instanceof Region r) {
            r.setPrefSize(PET_W, PET_H);
            r.setStyle(r.getStyle() + "-fx-background-radius: 14;");
        }
        return node;
    }

    /** 对话框样式：Scene 可能尚未创建，用监听器延迟挂载。 */
    public static void styleDialog(DialogPane pane) {
        if (pane.getScene() != null) {
            apply(pane.getScene());
        }
        pane.sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null) {
                apply(scene);
            }
        });
    }
}