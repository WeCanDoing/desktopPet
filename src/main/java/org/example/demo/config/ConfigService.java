package org.example.demo.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.stream.JsonReader;
import org.example.demo.util.AppLogger;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * 职责：JSONC 配置加载/保存。
 *
 * 配置文件：~/.desktop-pet/config.json（带 // 注释，用户可直接文本编辑）。
 * 加载用 Gson 宽松模式（JsonReader.setLenient），兼容注释与标准 JSON；
 * 保存按"带注释模板"回写当前值，保证注释在设置面板保存后不丢失；
 * 写入采用临时文件原子替换，避免写坏。
 *
 * 容错：用户 JSON 解析失败时记日志并返回内置默认配置，不覆盖用户文件，
 * 便于用户修正后重启生效。
 */
public class ConfigService {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Path configFile;

    public ConfigService() {
        this(Path.of(System.getProperty("user.home"), ".desktop-pet", "config.json"));
    }

    public ConfigService(Path configFile) {
        this.configFile = configFile;
    }

    public AppConfig load() {
        try {
            if (!Files.exists(configFile)) {
                releaseDefault();
            }
            String json = Files.readString(configFile, StandardCharsets.UTF_8);
            JsonReader reader = new JsonReader(new StringReader(json));
            reader.setLenient(true); // 允许 // 与 /* */ 注释（JSONC）
            AppConfig cfg = GSON.fromJson(reader, AppConfig.class);
            if (cfg == null) {
                throw new IOException("配置解析结果为空");
            }
            // 旧版配置缺少新增分区或注释时补写一次，保证文件结构完整且带注释
            if (!json.contains("\"background\"") || !json.contains("//")) {
                save(cfg);
                AppLogger.info("配置已升级回写(补分区/补注释): " + configFile);
            }
            AppLogger.info("配置加载成功: " + configFile + " 昵称=" + cfg.getNickname()
                    + " 种族数=" + cfg.getRaces().size());
            return cfg;
        } catch (Exception e) {
            AppLogger.warn("配置读取失败，使用内置默认配置（不覆盖用户文件）: " + configFile, e);
            return new AppConfig();
        }
    }

    /** 保存配置（任意线程可调，内部无 JavaFX 依赖）；按带注释模板回写。 */
    public synchronized void save(AppConfig cfg) {
        try {
            Files.createDirectories(configFile.getParent());
            Path tmp = configFile.resolveSibling("config.json.tmp");
            Files.writeString(tmp, renderWithComments(cfg), StandardCharsets.UTF_8);
            try {
                Files.move(tmp, configFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, configFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            AppLogger.error("配置写入失败: " + configFile, e);
        }
    }

    private void releaseDefault() throws IOException {
        Files.createDirectories(configFile.getParent());
        Files.writeString(configFile, renderWithComments(new AppConfig()), StandardCharsets.UTF_8);
        AppLogger.info("已释放默认配置(带注释): " + configFile);
    }

    /**
     * 带注释的配置模板：结构固定，值来自当前配置对象。
     * 字符串值经 Gson 转义，presets/races 数组由 Gson 序列化，其余标量直接内联。
     */
    private String renderWithComments(AppConfig c) {
        return """
                // ==========================================================
                // 桌面宠物 配置文件（JSONC 格式，支持 // 注释）
                // 直接编辑后重启程序生效；设置面板保存也会回写本文件（保留注释）
                // 解析失败不会覆盖本文件，程序按内置默认值运行并在日志中告警
                // ==========================================================
                {
                  // 宠物昵称：卡牌信息面板第一行大字
                  "nickname": %s,

                  // 升级曲线：升到下一级所需经验 = base × level^growth
                  "curve": {
                    "base": %d,           // 曲线基数（>=10，越小升级越快）
                    "growth": %s,         // 曲线指数（1.0~3.0，越大后期越慢）
                    "baseExpPerFile": %d  // 每清理一件文件的基础经验
                  },

                  // 安全开关（删除回收站文件永远需要二次确认，不可关闭该底线）
                  "safety": {
                    "safeMode": %s,          // true=安全模式：只扫描不删除，投喂按钮禁用
                    "autoRemind": %s,        // 定时扫描提醒（只提醒，绝不自动删除）
                    "autoRemindMinutes": %d, // 提醒间隔（分钟，>=1）
                    "quickCleanEnabled": %s  // 一键清空回收入口（仍走二次确认弹窗）
                  },

                  // 界面开关
                  "ui": {
                    "bubbleVisible": %s // 卡牌顶部信息面板是否显示
                  },

                  // 背景预设：pet=宠物悬浮窗背景，window=扫描/设置等功能窗口背景
                  // 预设 kind：none=透明悬浮 / image=classpath 图片 / gradient=JavaFX CSS 渐变
                  "background": {
                    "pet": %s,
                    "window": %s,
                    // 预设表：可增删改；id 唯一，label 为设置面板下拉显示名
                    "presets": %s
                  },

                  // 进化种族表（按 minLevel 升序）：
                  // raceName=种族名 / minLevel=解锁等级 / portrait=立绘文件名(resources/images/pet/)
                  // scale=体型缩放 / color=立绘缺失时回退 Shape 身体颜色
                  "races": %s
                }
                """.formatted(
                GSON.toJson(c.getNickname()),
                c.getCurve().getBase(),
                GSON.toJson(c.getCurve().getGrowth()),
                c.getCurve().getBaseExpPerFile(),
                c.getSafety().isSafeMode(),
                c.getSafety().isAutoRemind(),
                c.getSafety().getAutoRemindMinutes(),
                c.getSafety().isQuickCleanEnabled(),
                c.getUi().isBubbleVisible(),
                GSON.toJson(c.getBackground().getPet()),
                GSON.toJson(c.getBackground().getWindow()),
                GSON.toJson(c.getBackground().getPresets()),
                GSON.toJson(c.getRaces()));
    }

    public Path getConfigFile() {
        return configFile;
    }
}