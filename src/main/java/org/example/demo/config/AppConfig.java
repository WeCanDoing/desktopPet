package org.example.demo.config;

import java.util.ArrayList;
import java.util.List;

/**
 * 职责：全部可配置项的 POJO，与 ~/.desktop-pet/config.json 一一对应（Gson 读写）。
 *
 * 分区：
 * - nickname：宠物昵称（可自定义，默认"胖胖"）
 * - curve：升级经验曲线与单文件经验
 * - safety：安全模式 / 自动提醒 / 一键清空开关
 * - ui：信息气泡开关
 * - races：进化种族表（种族名/等级门槛/立绘/体型/体色）
 *
 * 注意：字段初始值即默认值；Gson 通过无参构造创建实例，JSON 缺失的字段保留默认。
 * 经验/升级规则方法集中在此，PetData 只保存动态状态。
 */
public class AppConfig {

    private String nickname = "胖胖";
    private Curve curve = new Curve();
    private Safety safety = new Safety();
    private Ui ui = new Ui();
    private Background background = new Background();
    private List<Race> races = defaultRaces();

    public static class Curve {
        private int base = 100;            // 升级曲线基数
        private double growth = 1.4;       // 升级曲线指数
        private int baseExpPerFile = 5;    // 单文件基础经验

        public int getBase() {
            return base;
        }

        public void setBase(int base) {
            this.base = Math.max(10, base);
        }

        public double getGrowth() {
            return growth;
        }

        public void setGrowth(double growth) {
            this.growth = Math.min(3.0, Math.max(1.0, growth));
        }

        public int getBaseExpPerFile() {
            return baseExpPerFile;
        }

        public void setBaseExpPerFile(int v) {
            this.baseExpPerFile = Math.max(1, v);
        }
    }

    public static class Safety {
        private boolean safeMode = true;          // 仅扫描不删除
        private boolean autoRemind = false;       // 定时扫描提醒（不自动删除）
        private int autoRemindMinutes = 30;
        private boolean quickCleanEnabled = true; // 一键清空入口开关

        public boolean isSafeMode() {
            return safeMode;
        }

        public void setSafeMode(boolean v) {
            this.safeMode = v;
        }

        public boolean isAutoRemind() {
            return autoRemind;
        }

        public void setAutoRemind(boolean v) {
            this.autoRemind = v;
        }

        public int getAutoRemindMinutes() {
            return Math.max(1, autoRemindMinutes);
        }

        public void setAutoRemindMinutes(int v) {
            this.autoRemindMinutes = Math.max(1, v);
        }

        public boolean isQuickCleanEnabled() {
            return quickCleanEnabled;
        }

        public void setQuickCleanEnabled(boolean v) {
            this.quickCleanEnabled = v;
        }
    }

    public static class Ui {
        private boolean bubbleVisible = true;

        public boolean isBubbleVisible() {
            return bubbleVisible;
        }

        public void setBubbleVisible(boolean v) {
            this.bubbleVisible = v;
        }
    }

    /** 背景配置：宠物悬浮窗背景 / 功能窗口背景，各自从预设表中选 id。 */
    public static class Background {
        private String pet = "hell_cave";
        private String window = "hell_cave";
        private List<BackgroundPreset> presets = defaultPresets();

        public String getPet() {
            return pet;
        }

        public void setPet(String pet) {
            this.pet = pet;
        }

        public String getWindow() {
            return window;
        }

        public void setWindow(String window) {
            this.window = window;
        }

        public List<BackgroundPreset> getPresets() {
            return presets == null || presets.isEmpty() ? defaultPresets() : presets;
        }

        public void setPresets(List<BackgroundPreset> presets) {
            this.presets = presets;
        }

        /** 按 id 取预设；不存在返回 null（调用方自行回退）。 */
        public BackgroundPreset preset(String id) {
            for (BackgroundPreset p : getPresets()) {
                if (p.getId().equals(id)) {
                    return p;
                }
            }
            return null;
        }
    }

    /** 内置背景预设：透明 / 用户提供的地狱熔岩图 / 两款暗色渐变。 */
    public static List<BackgroundPreset> defaultPresets() {
        List<BackgroundPreset> list = new ArrayList<>();
        list.add(new BackgroundPreset("none", "透明悬浮", BackgroundPreset.KIND_NONE, ""));
        list.add(new BackgroundPreset("hell_cave", "地狱熔岩", BackgroundPreset.KIND_IMAGE, "/images/ui/hell_bg.png"));
        list.add(new BackgroundPreset("abyss", "深渊炭黑", BackgroundPreset.KIND_GRADIENT,
                "linear-gradient(to bottom, #0b0605, #1a0d0a, #241109)"));
        list.add(new BackgroundPreset("ember", "余烬暗红", BackgroundPreset.KIND_GRADIENT,
                "linear-gradient(to bottom, #1a0505, #3a0d0d, #5a1a0a)"));
        return list;
    }

    /** 内置默认种族表（JSON 未提供 races 时使用）。 */
    public static List<Race> defaultRaces() {
        List<Race> list = new ArrayList<>();
        list.add(new Race("residue_egg", "残渣卵", 1, "stage_01_residue_egg.png", 0.75, "#8ED081"));
        list.add(new Race("gray_fang", "灰牙", 5, "stage_02_gray_fang.png", 0.9, "#5FB878"));
        list.add(new Race("data_devourer", "噬数兽", 10, "stage_04_data_devourer.png", 1.0, "#4FC3F7"));
        list.add(new Race("chapter_breaker", "断章使", 15, "stage_05_chapter_breaker.png", 1.12, "#9575CD"));
        list.add(new Race("void_lord", "虚空回收站之主", 20, "stage_06_void_recycle_lord.png", 1.25, "#FFD54F"));
        return list;
    }

    // ---------------- 规则方法 ----------------

    /** 升到下一级所需经验 = base × level^growth。 */
    public int expToNext(int level) {
        return (int) Math.round(curve.getBase() * Math.pow(level, curve.getGrowth()));
    }

    /** 单文件经验：基础 + 体积(每MB+2,封顶100) + 文件夹加成10；图片/文档 ×1.2。 */
    public int expForItem(long bytes, boolean directory, String category) {
        double sizeBonus = Math.min(100, Math.max(0, bytes) / (1024.0 * 1024.0) * 2);
        double exp = curve.getBaseExpPerFile() + sizeBonus + (directory ? 10 : 0);
        if ("图片".equals(category) || "文档".equals(category)) {
            exp *= 1.2;
        }
        return Math.max(1, (int) Math.round(exp));
    }

    /** 按等级取种族（满足门槛的最高档）；种族表为空时回退默认表。 */
    public Race raceForLevel(int level) {
        List<Race> table = (races == null || races.isEmpty()) ? defaultRaces() : races;
        Race result = table.get(0);
        for (Race r : table) {
            if (level >= r.getMinLevel()) {
                result = r;
            }
        }
        return result;
    }

    // ---------------- getter / setter ----------------

    public String getNickname() {
        return nickname == null || nickname.isBlank() ? "胖胖" : nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public Curve getCurve() {
        return curve;
    }

    public Safety getSafety() {
        return safety;
    }

    public Ui getUi() {
        return ui;
    }

    public Background getBackground() {
        return background;
    }

    public List<Race> getRaces() {
        return races == null || races.isEmpty() ? defaultRaces() : races;
    }

    public void setRaces(List<Race> races) {
        this.races = races;
    }
}