package org.example.demo.recycle;

import org.example.demo.model.TrashItem;

import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 职责：回收站访问的平台抽象。Windows / macOS 的回收站结构完全不同，
 * 由子类分别实现扫描逻辑；删除逻辑统一走 TrashCleaner。
 *
 * 平台差异说明：
 * - Windows：C:\$Recycle.Bin\<用户SID>\，$Ixxxx 为元数据(原路径/大小/删除时间)，
 *   $Rxxxx 为真实内容。可完整还原文件信息。其他用户的 SID 目录可能无权限，跳过并记日志。
 * - macOS：~/.Trash，就是普通目录。系统不保留"来源路径/删除时间"元数据，
 *   只能用文件修改时间近似删除时间，来源路径显示为未知——这是平台限制，无法绕过。
 * - Linux：暂不支持，给出明确提示（可扩展 ~/.local/share/Trash 的 freedesktop 规范）。
 *
 * 注意：scan 是耗时 IO，必须在后台线程调用；支持取消与进度回调。
 */
public abstract class RecycleBinService {

    public static RecycleBinService forCurrentOs() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            return new WindowsRecycleBin();
        }
        if (os.contains("mac")) {
            return new MacRecycleBin();
        }
        throw new UnsupportedOperationException(
                "当前系统(" + os + ")暂不支持回收站扫描，目前支持 Windows 与 macOS。");
    }

    /** 回收站根目录。TrashCleaner 用它做"只允许删除回收站内文件"的安全校验。 */
    public abstract Path root();

    /**
     * 扫描回收站。
     *
     * @param cancelled 取消信号（Task::isCancelled），实现中必须频繁检查
     * @param progress  进度文案回调（会转发到 Task.updateMessage）
     */
    public abstract List<TrashItem> scan(BooleanSupplier cancelled, Consumer<String> progress);
}