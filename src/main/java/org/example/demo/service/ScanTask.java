package org.example.demo.service;

import javafx.concurrent.Task;
import org.example.demo.model.TrashItem;
import org.example.demo.recycle.RecycleBinService;
import org.example.demo.util.AppLogger;

import java.util.List;

/**
 * 职责：后台扫描任务。把 RecycleBinService.scan 包成 JavaFX Task，
 * 保证磁盘 IO 不阻塞 JavaFX Application Thread，并提供进度文案与取消能力。
 *
 * 用法：new Thread(new ScanTask(service)).start()，
 * UI 绑定 messageProperty / runningProperty，取消按钮调 cancel()。
 */
public class ScanTask extends Task<List<TrashItem>> {

    private final RecycleBinService service;

    public ScanTask(RecycleBinService service) {
        this.service = service;
    }

    @Override
    protected List<TrashItem> call() {
        updateMessage("准备扫描...");
        updateProgress(-1, 1); // 不确定进度（回收站条目数无法预知）
        List<TrashItem> items = service.scan(this::isCancelled, this::updateMessage);
        if (isCancelled()) {
            updateMessage("扫描已取消，已发现 " + items.size() + " 项");
        } else {
            updateMessage("扫描完成，共 " + items.size() + " 项");
        }
        updateProgress(1, 1);
        return items;
    }

    @Override
    protected void failed() {
        Throwable e = getException();
        AppLogger.error("扫描任务失败", e);
        updateMessage("扫描失败: " + (e == null ? "未知原因" : e.getMessage()));
    }
}