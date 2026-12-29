package org.example.demo.model;

/**
 * 职责：单个垃圾文件的清理结果。成功时携带释放字节数与经验值，
 * 失败时携带原因（供 UI 展示，且失败不加经验）。
 */
public record CleanResult(TrashItem item, boolean success, long freedBytes, int expGained, String failReason) {

    public static CleanResult ok(TrashItem item, long freedBytes, int exp) {
        return new CleanResult(item, true, freedBytes, exp, null);
    }

    public static CleanResult fail(TrashItem item, String reason) {
        return new CleanResult(item, false, 0, 0, reason);
    }
}