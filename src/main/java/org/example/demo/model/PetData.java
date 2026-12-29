package org.example.demo.model;

import org.example.demo.config.AppConfig;
import org.example.demo.util.AppLogger;

/**
 * 职责：宠物动态状态（等级/经验/累计统计/金币/窗口位置）。
 * 可配置规则（曲线/种族/昵称等）已移至 config.json（AppConfig），本类只存状态。
 *
 * 关键方法：
 * - gainExp(exp, cfg)：加经验并处理连续升级，返回升了几级。
 * - recordClean(freed)：记录一次成功清理。
 * - reset()：重置状态。
 *
 * 注意：gainExp 只在 JavaFX 线程调用（吞噬动画回调里），避免并发修改。
 */
public class PetData {

    private int level = 1;
    private int exp = 0;
    private long totalCleaned = 0;
    private long totalFreedBytes = 0;
    private long coins = 0;
    private double stageX = -1;   // 宠物窗口位置（-1 表示首次启动自动摆放）
    private double stageY = -1;

    /**
     * 增加经验，处理连续升级。返回升了几级。每升 1 级奖励金币 level*10。
     */
    public int gainExp(int gained, AppConfig cfg) {
        exp += gained;
        int levelUps = 0;
        while (exp >= cfg.expToNext(level)) {
            exp -= cfg.expToNext(level);
            level++;
            levelUps++;
            coins += level * 10L;
            AppLogger.info("宠物升级! Lv." + level + " 种族=" + cfg.raceForLevel(level).getRaceName()
                    + " 奖励金币=" + level * 10);
        }
        return levelUps;
    }

    /** 记录一次成功清理。 */
    public void recordClean(long freedBytes) {
        totalCleaned++;
        totalFreedBytes += Math.max(0, freedBytes);
        coins += 1;
    }

    /** 重置宠物数据（保留窗口位置）。 */
    public void reset() {
        level = 1;
        exp = 0;
        totalCleaned = 0;
        totalFreedBytes = 0;
        coins = 0;
        AppLogger.info("宠物数据已重置");
    }

    // ---- getter / setter ----
    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = Math.max(1, level);
    }

    public int getExp() {
        return exp;
    }

    public void setExp(int exp) {
        this.exp = Math.max(0, exp);
    }

    public long getTotalCleaned() {
        return totalCleaned;
    }

    public void setTotalCleaned(long v) {
        this.totalCleaned = v;
    }

    public long getTotalFreedBytes() {
        return totalFreedBytes;
    }

    public void setTotalFreedBytes(long v) {
        this.totalFreedBytes = v;
    }

    public long getCoins() {
        return coins;
    }

    public void setCoins(long coins) {
        this.coins = coins;
    }

    public double getStageX() {
        return stageX;
    }

    public void setStageX(double stageX) {
        this.stageX = stageX;
    }

    public double getStageY() {
        return stageY;
    }

    public void setStageY(double stageY) {
        this.stageY = stageY;
    }
}