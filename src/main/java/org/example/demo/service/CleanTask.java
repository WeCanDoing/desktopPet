package org.example.demo.service;

import javafx.concurrent.Task;
import org.example.demo.model.CleanResult;
import org.example.demo.model.TrashItem;
import org.example.demo.recycle.TrashCleaner;
import org.example.demo.util.AppLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * 职责：后台批量清理任务。逐个删除选中条目，支持中途取消（紧急停止）：
 * 取消后不再删除后续文件，已完成的结果照常返回。
 *
 * 注意：本任务只负责"删除 + 计算经验"，不做任何 UI 操作；
 * 吞噬动画与经验入账由 UI 层在 onSucceeded 回调中回到 JavaFX 线程处理。
 */
public class CleanTask extends Task<List<CleanResult>> {

    private final List<TrashItem> items;
    private final TrashCleaner cleaner;
    // 取消(CANCELLED)状态下 Task.getValue() 不可用，用线程安全集合保留已完成的结果
    private final List<CleanResult> partialResults = java.util.Collections.synchronizedList(new ArrayList<>());

    public CleanTask(List<TrashItem> items, TrashCleaner cleaner) {
        this.items = List.copyOf(items);
        this.cleaner = cleaner;
    }

    /** 无论正常完成还是紧急停止，都能取到已处理的结果。 */
    public List<CleanResult> getResultsSafe() {
        synchronized (partialResults) {
            return new ArrayList<>(partialResults);
        }
    }

    @Override
    protected List<CleanResult> call() {
        int total = items.size();
        for (int i = 0; i < total; i++) {
            if (isCancelled()) {
                AppLogger.info("清理任务被用户取消，已处理 " + i + "/" + total);
                updateMessage("已紧急停止，完成 " + i + "/" + total);
                break;
            }
            TrashItem item = items.get(i);
            updateMessage("正在吞噬 (" + (i + 1) + "/" + total + "): " + item.getDisplayName());
            updateProgress(i, total);
            partialResults.add(cleaner.clean(item));
        }
        updateProgress(total, total);
        return getResultsSafe();
    }

    @Override
    protected void failed() {
        AppLogger.error("清理任务异常终止", getException());
    }
}