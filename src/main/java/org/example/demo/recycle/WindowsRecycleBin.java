package org.example.demo.recycle;

import org.example.demo.model.TrashItem;
import org.example.demo.util.AppLogger;
import org.example.demo.util.FileUtil;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 职责：Windows 回收站扫描（C:\$Recycle.Bin）。
 *
 * 原理：每个被删除的文件在回收站里有一对文件：
 * - $Ixxxxxx.ext：元数据（版本头 / 原始大小 / 删除时间 FILETIME / 原始完整路径 UTF-16LE）
 * - $Rxxxxxx.ext：真实内容（文件或目录）
 * 解析 $I 即可还原"文件名、来源路径、大小、删除时间"，删除时把 $R 和 $I 一起删掉。
 *
 * 注意事项：
 * - $I 有 v1(Vista/7/8，固定 260 字符路径) 和 v2(Win10+，变长路径) 两种格式，都要兼容。
 * - 其他用户的 SID 目录通常无权限访问，捕获 AccessDenied 后跳过并记日志，不中断扫描。
 * - 目录大小需要递归统计，放在扫描线程里做，支持取消。
 */
public class WindowsRecycleBin extends RecycleBinService {

    /** FILETIME(1601-01-01 起的 100ns) 与 Unix 毫秒时间戳的差值。 */
    private static final long FILETIME_EPOCH_DIFF = 116444736000000000L;

    private final Path root;

    public WindowsRecycleBin() {
        String drive = System.getenv("SystemDrive");
        if (drive == null || drive.isBlank()) {
            drive = "C:";
        }
        this.root = Path.of(drive + "\\$Recycle.Bin");
    }

    @Override
    public Path root() {
        return root;
    }

    @Override
    public List<TrashItem> scan(BooleanSupplier cancelled, Consumer<String> progress) {
        List<TrashItem> items = new ArrayList<>();
        AppLogger.info("开始扫描 Windows 回收站: " + root);
        if (!Files.isDirectory(root)) {
            AppLogger.warn("回收站根目录不存在: " + root, null);
            return items;
        }
        try (DirectoryStream<Path> sids = Files.newDirectoryStream(root)) {
            for (Path sidDir : sids) {
                if (cancelled.getAsBoolean()) {
                    AppLogger.info("扫描已取消");
                    break;
                }
                if (!Files.isDirectory(sidDir)) {
                    continue;
                }
                progress.accept("正在扫描 " + sidDir.getFileName() + " ...");
                scanSidDir(sidDir, items, cancelled, progress);
            }
        } catch (IOException e) {
            AppLogger.error("枚举回收站 SID 目录失败: " + root, e);
        }
        AppLogger.info("扫描完成，共 " + items.size() + " 个条目");
        return items;
    }

    private void scanSidDir(Path sidDir, List<TrashItem> items,
                            BooleanSupplier cancelled, Consumer<String> progress) {
        try (DirectoryStream<Path> metas = Files.newDirectoryStream(sidDir, "$I*")) {
            for (Path meta : metas) {
                if (cancelled.getAsBoolean()) {
                    return;
                }
                try {
                    TrashItem item = parseMeta(meta, cancelled);
                    if (item != null) {
                        items.add(item);
                        progress.accept("已发现 " + items.size() + " 项: " + item.getDisplayName());
                    }
                } catch (IOException | RuntimeException e) {
                    // 单个元数据损坏不影响整体扫描
                    AppLogger.warn("解析元数据失败: " + meta, e);
                }
            }
        } catch (IOException e) {
            // 其他用户的回收站目录无权限，属于正常情况
            AppLogger.warn("无法访问 SID 目录(可能权限不足，已跳过): " + sidDir, e);
        }
    }

    /** 解析单个 $I 文件并配对 $R 内容。$R 不存在(孤儿元数据)时返回 null。 */
    private TrashItem parseMeta(Path meta, BooleanSupplier cancelled) throws IOException {
        String metaName = meta.getFileName().toString();
        Path content = meta.resolveSibling("$R" + metaName.substring(2));
        if (!Files.exists(content)) {
            AppLogger.info("跳过孤儿元数据(对应 $R 不存在): " + meta);
            return null;
        }
        byte[] bytes = Files.readAllBytes(meta);
        if (bytes.length < 24) {
            throw new IOException("$I 文件长度异常: " + bytes.length);
        }
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        long version = buf.getLong(0);
        long size = buf.getLong(8);
        long fileTime = buf.getLong(16);
        Instant deleteTime = fileTime > 0
                ? Instant.ofEpochMilli((fileTime - FILETIME_EPOCH_DIFF) / 10_000)
                : null;

        String originalPath;
        if (version == 2) {
            // Win10+: @24 为路径字符数(含结尾 \0)，@28 起为 UTF-16LE 路径
            int charLen = buf.getInt(24);
            int byteLen = Math.max(0, (charLen - 1) * 2);
            if (28 + byteLen > bytes.length) {
                throw new IOException("$I v2 路径长度越界: " + charLen);
            }
            originalPath = new String(bytes, 28, byteLen, StandardCharsets.UTF_16LE);
        } else {
            // Vista/7/8: @24 起固定 260 个 UTF-16 字符
            int byteLen = Math.min(520, bytes.length - 24);
            String raw = new String(bytes, 24, byteLen, StandardCharsets.UTF_16LE);
            int nul = raw.indexOf('\0');
            originalPath = nul >= 0 ? raw.substring(0, nul) : raw;
        }

        boolean directory = Files.isDirectory(content);
        String displayName = originalPath.isBlank()
                ? content.getFileName().toString()
                : Path.of(originalPath).getFileName().toString();
        // 目录的 $I 大小字段无意义，需要递归统计真实占用
        long realSize = directory ? FileUtil.sizeOf(content, cancelled) : size;

        AppLogger.info("发现垃圾: " + displayName + " | 大小=" + FileUtil.formatSize(realSize)
                + " | 来源=" + originalPath + " | 物理路径=" + content);
        return new TrashItem(displayName, content, meta, originalPath, realSize, deleteTime, directory);
    }
}