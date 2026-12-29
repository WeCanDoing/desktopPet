package org.example.demo.util;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * 职责：文件大小统计、递归删除、格式化等文件工具。
 *
 * 注意事项：
 * - 所有方法都是耗时 IO，只允许在后台线程调用，禁止在 JavaFX Application Thread 调用。
 * - 递归删除不跟随符号链接（防止误删链接指向的真实目录）。
 * - 删除失败不抛异常中断，而是收集失败原因逐条返回（文件占用 / 权限不足等）。
 */
public final class FileUtil {

    private FileUtil() {
    }

    /** 递归统计目录大小；单个文件不可读时跳过并继续。cancelled 返回 true 时提前结束。 */
    public static long sizeOf(Path path, BooleanSupplier cancelled) {
        if (!Files.exists(path)) {
            return 0;
        }
        if (!Files.isDirectory(path)) {
            try {
                return Files.size(path);
            } catch (IOException e) {
                return 0;
            }
        }
        final long[] total = {0};
        try {
            Files.walkFileTree(path, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (cancelled.getAsBoolean()) {
                        return FileVisitResult.TERMINATE;
                    }
                    total[0] += attrs.size();
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    // 无权限的文件跳过，不影响整体统计
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            AppLogger.warn("统计目录大小失败: " + path, e);
        }
        return total[0];
    }

    /**
     * 递归删除（先删内容再删目录，等价于普通删除，不使用任何强制手段）。
     * 返回失败列表（路径 + 原因）；空列表代表全部删除成功。
     */
    public static List<String> deleteRecursively(Path path) {
        List<String> failures = new ArrayList<>();
        if (!Files.exists(path)) {
            return failures; // 已不存在视为成功
        }
        try {
            Files.walkFileTree(path, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    tryDelete(file, failures);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) {
                    tryDelete(dir, failures);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    failures.add(file + " -> " + describe(exc));
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            failures.add(path + " -> " + describe(e));
        }
        return failures;
    }

    private static void tryDelete(Path p, List<String> failures) {
        try {
            Files.deleteIfExists(p);
        } catch (IOException e) {
            failures.add(p + " -> " + describe(e));
        }
    }

    /** 把 IO 异常翻译成用户能看懂的失败原因。 */
    public static String describe(IOException e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        if (e instanceof java.nio.file.AccessDeniedException) {
            return "权限不足: " + msg;
        }
        if (e instanceof java.nio.file.NoSuchFileException) {
            return "路径不存在: " + msg;
        }
        if (e instanceof java.nio.file.DirectoryNotEmptyException) {
            return "目录非空(部分文件被占用): " + msg;
        }
        if (msg.contains("being used") || msg.contains("另一个程序") || msg.contains("process cannot")) {
            return "文件被其他程序占用: " + msg;
        }
        return msg;
    }

    /** 人类可读的文件大小。 */
    public static String formatSize(long bytes) {
        if (bytes < 0) {
            return "未知";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format("%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024) {
            return String.format("%.1f MB", mb);
        }
        return String.format("%.2f GB", mb / 1024.0);
    }

    /** 取文件扩展名（小写，无点），目录返回 ""。 */
    public static String extensionOf(String name) {
        int idx = name.lastIndexOf('.');
        if (idx <= 0 || idx == name.length() - 1) {
            return "";
        }
        return name.substring(idx + 1).toLowerCase();
    }
}