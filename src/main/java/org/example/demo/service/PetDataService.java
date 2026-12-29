package org.example.demo.service;

import org.example.demo.model.PetData;
import org.example.demo.util.AppLogger;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 职责：宠物动态状态持久化（Properties）。存档位置：~/.desktop-pet/pet.properties。
 * 可配置项已迁移到 config.json（ConfigService），本存档只含等级/经验/统计/位置。
 *
 * 注意：save 使用"先写临时文件再原子替换"，防止写一半崩溃导致存档损坏。
 * 旧版本存档中的 curveBase 等配置键会被忽略（兼容升级）。
 */
public class PetDataService {

    private final Path saveFile;

    public PetDataService() {
        this(Path.of(System.getProperty("user.home"), ".desktop-pet", "pet.properties"));
    }

    public PetDataService(Path saveFile) {
        this.saveFile = saveFile;
    }

    public PetData load() {
        PetData data = new PetData();
        if (!Files.exists(saveFile)) {
            AppLogger.info("未发现存档，创建新宠物: " + saveFile);
            return data;
        }
        try (InputStream in = Files.newInputStream(saveFile)) {
            Properties p = new Properties();
            p.load(in);
            data.setLevel(intOf(p, "level", 1));
            data.setExp(intOf(p, "exp", 0));
            data.setTotalCleaned(longOf(p, "totalCleaned", 0));
            data.setTotalFreedBytes(longOf(p, "totalFreedBytes", 0));
            data.setCoins(longOf(p, "coins", 0));
            data.setStageX(doubleOf(p, "stageX", -1));
            data.setStageY(doubleOf(p, "stageY", -1));
            AppLogger.info("存档读取成功: Lv." + data.getLevel() + " exp=" + data.getExp()
                    + " 累计清理=" + data.getTotalCleaned());
        } catch (IOException | NumberFormatException e) {
            AppLogger.warn("存档读取失败，使用默认数据: " + saveFile, e);
        }
        return data;
    }

    /** 保存存档。可在任意线程调用（内部无 JavaFX 依赖）。 */
    public synchronized void save(PetData d) {
        Properties p = new Properties();
        p.setProperty("level", String.valueOf(d.getLevel()));
        p.setProperty("exp", String.valueOf(d.getExp()));
        p.setProperty("totalCleaned", String.valueOf(d.getTotalCleaned()));
        p.setProperty("totalFreedBytes", String.valueOf(d.getTotalFreedBytes()));
        p.setProperty("coins", String.valueOf(d.getCoins()));
        p.setProperty("stageX", String.valueOf(d.getStageX()));
        p.setProperty("stageY", String.valueOf(d.getStageY()));
        try {
            Files.createDirectories(saveFile.getParent());
            Path tmp = saveFile.resolveSibling("pet.properties.tmp");
            try (OutputStream out = Files.newOutputStream(tmp)) {
                p.store(out, "Desktop Pet Save Data");
            }
            try {
                Files.move(tmp, saveFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp, saveFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            AppLogger.error("存档写入失败: " + saveFile, e);
        }
    }

    public Path getSaveFile() {
        return saveFile;
    }

    private static int intOf(Properties p, String key, int def) {
        return Integer.parseInt(p.getProperty(key, String.valueOf(def)));
    }

    private static long longOf(Properties p, String key, long def) {
        return Long.parseLong(p.getProperty(key, String.valueOf(def)));
    }

    private static double doubleOf(Properties p, String key, double def) {
        return Double.parseDouble(p.getProperty(key, String.valueOf(def)));
    }
}