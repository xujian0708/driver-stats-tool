package com.example.driverstats.model;

/**
 * 一条活动建议
 *
 * @param code     规则编号，用于前端区分图标
 * @param priority 优先级
 * @param title    活动名称
 * @param reason   推荐理由（带具体数据）
 * @param action   建议做法
 */
public record ActivityRecommendation(String code, Priority priority, String title, String reason, String action) {
}
