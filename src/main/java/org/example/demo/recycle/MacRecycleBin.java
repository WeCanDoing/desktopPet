package org.example.demo.recycle;

import org.example.demo.model.TrashItem;
import org.example.demo.util.AppLogger;
import org.example.demo.util.FileUtil;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 职责：macOS 回收站扫描（~/.Trash）。
 *
 * 平台限制（无法通过纯 Java 绕过）：
 * - macOS 不把"来源路径 / 删除时间"写入普通文件元数据（存在 Finder 的 .DS_Store 私有记录里），
 *   因此来源路径显示为 "—"，删除时间用文件最后修改时间近似。
 * - 外接磁盘的回收站在 /Volumes/<盘名>/.Trashes/<uid>，通常需要完全磁盘访问权限，
 *   本实现只覆盖用户主回收站；无权限时记录日志并跳过。
 * - 首次运行可能触发 macOS 的文件夹访问授权弹窗，需要用户允许。
 */
public class MacRecycleBin extends RecycleBinService {

    private final Path root = Path.of(System.getProperty("user.home"), ".Trash");

    @Override
    public Path root() {
        return root;
    }

    @Override
    public List<TrashItem> scan(BooleanSupplier cancelled, Consumer<String> progress) {
        List<TrashItem> items = new ArrayList<>();
        AppLogger.info("开始扫描 macOS 回收站: " + root);
        if (!Files.isDirectory(root)) {
            AppLogger.info("回收站目录不存在(可能为空): " + root);
            return items;
        }
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(root)) {
            for (Path entry : entries) {
                if (cancelled.getAsBoolean()) {
                    AppLogger.info("扫描已取消");
                    break;
                }
                String name = entry.getFileName().toString();
                if (name.startsWith(".")) {
                    continue; // 跳过 .DS_Store 等系统隐藏文件
                }
                progress.accept("正在统计 " + name + " ...");
                boolean dir = Files.isDirectory(entry);
                long size = FileUtil.sizeOf(entry, cancelled);
                Instant modified = Files.getLastModifiedTime(entry).toInstant();
                items.add(new TrashItem(name, entry, null, "—", size, modified, dir));
                AppLogger.info("发现垃圾: " + name + " | 大小=" + FileUtil.formatSize(size));
            }
        } catch (IOException e) {
            AppLogger.error("扫描 ~/.Trash 失败(可能缺少访问授权)", e);
        }
        AppLogger.info("扫描完成，共 " + items.size() + " 个条目");
        return items;
    }
}