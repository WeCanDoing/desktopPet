package org.example.demo.model;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.example.demo.util.FileUtil;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Set;

/**
 * 职责：回收站条目模型。承载扫描结果（原始文件名、来源路径、大小、删除时间），
 * 以及 UI 需要的勾选状态和清理状态（JavaFX Property，供 TableView 直接绑定）。
 *
 * 注意：recyclePath 是回收站内的真实物理路径（Windows 的 $R 文件 / macOS 的 ~/.Trash 条目），
 * metaPath 是 Windows 的 $I 元数据文件，macOS 下为 null。
 */
public class TrashItem {

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private static final Set<String> IMAGE_EXT = Set.of("jpg", "jpeg", "png", "gif", "bmp", "webp", "svg", "ico");
    private static final Set<String> DOC_EXT = Set.of("doc", "docx", "xls", "xlsx", "ppt", "pptx", "pdf", "txt", "md", "csv");
    private static final Set<String> VIDEO_EXT = Set.of("mp4", "avi", "mkv", "mov", "wmv", "flv", "mp3", "wav", "flac");
    private static final Set<String> ARCHIVE_EXT = Set.of("zip", "rar", "7z", "tar", "gz", "iso");

    private final String displayName;      // 原始文件名
    private final Path recyclePath;        // 回收站内物理路径（删除目标）
    private final Path metaPath;           // Windows $I 元数据文件，可为 null
    private final String originalPath;     // 被删除前的来源路径（macOS 无法获取时显示 "—"）
    private final long size;               // 字节数，-1 表示未知
    private final Instant deleteTime;      // 删除时间，可为 null
    private final boolean directory;
    private final String category;         // 图片/文档/影音/压缩包/文件夹/其他

    private final BooleanProperty selected = new SimpleBooleanProperty(false);
    private final StringProperty status = new SimpleStringProperty("待清理");

    public TrashItem(String displayName, Path recyclePath, Path metaPath, String originalPath,
                     long size, Instant deleteTime, boolean directory) {
        this.displayName = displayName;
        this.recyclePath = recyclePath;
        this.metaPath = metaPath;
        this.originalPath = originalPath;
        this.size = size;
        this.deleteTime = deleteTime;
        this.directory = directory;
        this.category = categorize(directory, displayName);
    }

    private static String categorize(boolean directory, String name) {
        if (directory) {
            return "文件夹";
        }
        String ext = FileUtil.extensionOf(name);
        if (IMAGE_EXT.contains(ext)) {
            return "图片";
        }
        if (DOC_EXT.contains(ext)) {
            return "文档";
        }
        if (VIDEO_EXT.contains(ext)) {
            return "影音";
        }
        if (ARCHIVE_EXT.contains(ext)) {
            return "压缩包";
        }
        return "其他";
    }

    public String getDisplayName() {
        return displayName;
    }

    public Path getRecyclePath() {
        return recyclePath;
    }

    public Path getMetaPath() {
        return metaPath;
    }

    public String getOriginalPath() {
        return originalPath;
    }

    public long getSize() {
        return size;
    }

    public String getSizeText() {
        return FileUtil.formatSize(size);
    }

    public Instant getDeleteTime() {
        return deleteTime;
    }

    public String getDeleteTimeText() {
        return deleteTime == null ? "未知" : TIME_FMT.format(deleteTime);
    }

    public boolean isDirectory() {
        return directory;
    }

    public String getCategory() {
        return category;
    }

    public BooleanProperty selectedProperty() {
        return selected;
    }

    public boolean isSelected() {
        return selected.get();
    }

    public void setSelected(boolean v) {
        selected.set(v);
    }

    public StringProperty statusProperty() {
        return status;
    }

    public void setStatus(String s) {
        status.set(s);
    }
}