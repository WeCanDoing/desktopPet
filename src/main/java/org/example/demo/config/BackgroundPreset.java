package org.example.demo.config;

/**
 * 职责：背景预设定义（JSON 可配置）。
 *
 * kind 三种：
 * - none：透明/纯色暗底（宠物选 none 时保持完全透明悬浮）
 * - image：classpath 图片路径（如 /images/ui/hell_bg.png）
 * - gradient：JavaFX CSS 渐变串（如 linear-gradient(to bottom, #0b0605, #241109)）
 */
public class BackgroundPreset {

    public static final String KIND_NONE = "none";
    public static final String KIND_IMAGE = "image";
    public static final String KIND_GRADIENT = "gradient";

    private String id = "none";
    private String label = "透明悬浮";
    private String kind = KIND_NONE;
    private String value = "";

    public BackgroundPreset() {
    }

    public BackgroundPreset(String id, String label, String kind, String value) {
        this.id = id;
        this.label = label;
        this.kind = kind;
        this.value = value;
    }

    public String getId() {
        return id;
    }

    public String getLabel() {
        return label;
    }

    public String getKind() {
        return kind;
    }

    public String getValue() {
        return value;
    }
}