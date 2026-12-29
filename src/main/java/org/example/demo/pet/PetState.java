package org.example.demo.pet;

/**
 * 职责：宠物动画状态枚举。同一时刻只处于一种状态，
 * 状态切换由 PetView 内部控制，UI 层只发"播放某动画"的指令。
 */
public enum PetState {
    IDLE,      // 待机：呼吸 + 眨眼 + 轻微浮动
    EATING,    // 吞噬：靠近 - 张嘴 - 吃入 - 咀嚼 - 获得经验
    HAPPY,     // 开心：蹦跳
    SLEEP,     // 睡觉：闭眼 + Zzz
    LEVEL_UP   // 升级：粒子特效 + 发光
}