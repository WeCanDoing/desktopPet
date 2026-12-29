package org.example.demo.util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * 职责：全局操作日志。扫描路径、文件大小、删除结果、异常信息全部落盘，
 * 便于排查"删不掉 / 权限不足 / 文件占用"等问题。
 *
 * 日志位置：~/.desktop-pet/logs/pet-0.log（滚动 5 个文件，每个 2MB）。
 * 注意：必须在后台线程也安全可用，java.util.logging 本身线程安全。
 */
public final class AppLogger {

    private static final Logger LOGGER = Logger.getLogger("DesktopPet");
    private static Path logDir;

    static {
        try {
            logDir = Path.of(System.getProperty("user.home"), ".desktop-pet", "logs");
            Files.createDirectories(logDir);
            FileHandler handler = new FileHandler(
                    logDir.resolve("pet-%g.log").toString(), 2 * 1024 * 1024, 5, true);
            handler.setFormatter(new SimpleFormatter());
            handler.setLevel(Level.ALL);
            LOGGER.addHandler(handler);
            LOGGER.setLevel(Level.INFO);
            LOGGER.setUseParentHandlers(true); // 同时输出到控制台，方便开发观察
        } catch (IOException e) {
            // 日志目录创建失败时降级为仅控制台输出，不影响主流程
            LOGGER.log(Level.WARNING, "日志文件初始化失败，仅输出到控制台", e);
        }
    }

    private AppLogger() {
    }

    public static Logger get() {
        return LOGGER;
    }

    public static Path getLogDir() {
        return logDir;
    }

    public static void info(String msg) {
        LOGGER.info(msg);
    }

    public static void warn(String msg, Throwable t) {
        LOGGER.log(Level.WARNING, msg, t);
    }

    public static void error(String msg, Throwable t) {
        LOGGER.log(Level.SEVERE, msg, t);
    }
}