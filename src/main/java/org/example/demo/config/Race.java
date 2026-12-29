package org.example.demo.config;

import javafx.scene.paint.Color;

/**
 * 职责：进化种族定义（JSON 可配置）。取代原 EvolutionStage 枚举。
 * 字段与 config.json 中 races 数组一一对应。
 *
 * - raceName：种族名（残渣卵/灰牙/噬数兽/断章使/虚空回收站之主）
 * - minLevel：解锁等级
 * - portrait：立绘文件名（resources/images/pet/ 下）
 * - scale：体型缩放
 * - color：回退 Shape 绘制的体色（十六进制）
 */
public class Race {

    private String id = "";
    private String raceName = "";
    private int minLevel = 1;
    private String portrait = "";
    private double scale = 1.0;
    private String color = "#8ED081";

    public Race() {
    }

    public Race(String id, String raceName, int minLevel, String portrait, double scale, String color) {
        this.id = id;
        this.raceName = raceName;
        this.minLevel = minLevel;
        this.portrait = portrait;
        this.scale = scale;
        this.color = color;
    }

    public String getId() {
        return id;
    }

    public String getRaceName() {
        return raceName;
    }

    public int getMinLevel() {
        return minLevel;
    }

    public String getPortrait() {
        return portrait;
    }

    public double getScale() {
        return scale;
    }

    public String getColor() {
        return color;
    }

    /** JavaFX 体色（配置非法时回退默认绿）。 */
    public Color fxColor() {
        try {
            return Color.web(color);
        } catch (Exception e) {
            return Color.web("#8ED081");
        }
    }
}