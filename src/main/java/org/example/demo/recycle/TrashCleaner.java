package org.example.demo.recycle;

import org.example.demo.config.AppConfig;
import org.example.demo.model.CleanResult;
import org.example.demo.model.TrashItem;
import org.example.demo.util.AppLogger;
import org.example.demo.util.FileUtil;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 职责：安全删除回收站条目，并计算经验值。
 *
 * 安全防线（三层）：
 * 1. 路径校验：目标必须位于回收站根目录内（normalize 后 startsWith），否则直接拒绝，
 *    杜绝任何"删到回收站以外"的可能。
 * 2. 普通递归删除：Files.deleteIfExists，不使用强制手段；失败逐条收集原因。
 * 3. 结果可追溯：成功/失败、释放空间、经验全部写入日志。
 *
 * 注意：clean 是耗时 IO，必须在后台线程调用（由 CleanTask 调度）。
 */
public class TrashCleaner {

    private final Path recycleRoot;
    private final AppConfig config;

    public TrashCleaner(RecycleBinService service, AppConfig config) {
        this.recycleRoot = service.root().toAbsolutePath().normalize();
        this.config = config;
    }

    public CleanResult clean(TrashItem item) {
        Path target = item.getRecyclePath().toAbsolutePath().normalize();

        // 防线 1：只允许删除回收站内部的路径
        if (!target.startsWith(recycleRoot) || target.equals(recycleRoot)) {
            String reason = "安全拦截：路径不在回收站内，拒绝删除 " + target;
            AppLogger.error(reason, null);
            return CleanResult.fail(item, reason);
        }
        if (!Files.exists(target)) {
            // 已被系统/其他程序清掉，视为成功但不重复计经验以外的空间
            AppLogger.info("目标已不存在(可能已被清理): " + target);
        }

        // 防线 2：普通递归删除，收集失败原因
        List<String> failures = FileUtil.deleteRecursively(target);
        if (!failures.isEmpty()) {
            String reason = String.join("; ", failures.subList(0, Math.min(3, failures.size())));
            if (failures.size() > 3) {
                reason += " ...(共 " + failures.size() + " 项失败)";
            }
            AppLogger.warn("删除失败: " + target + " 原因=" + reason, null);
            return CleanResult.fail(item, reason);
        }

        // Windows：删除配对的 $I 元数据，避免留下孤儿记录（失败仅记日志，不算清理失败）
        if (item.getMetaPath() != null) {
            try {
                Files.deleteIfExists(item.getMetaPath());
            } catch (IOException e) {
                AppLogger.warn("内容已删除，但元数据删除失败: " + item.getMetaPath(), e);
            }
        }

        long freed = Math.max(0, item.getSize());
        int exp = config.expForItem(freed, item.isDirectory(), item.getCategory());
        AppLogger.info("删除成功: " + item.getDisplayName() + " | 释放=" + FileUtil.formatSize(freed)
                + " | 经验+" + exp + " | 路径=" + target);
        return CleanResult.ok(item, freed, exp);
    }
}