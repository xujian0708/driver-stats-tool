package com.example.driverstats.model;

/**
 * 活动建议的优先级
 *
 * @param label 页面与报表中显示的中文标签
 * @param rank  排序用，数值越小越靠前
 */
public enum Priority {

    HIGH("高", 1),
    MEDIUM("中", 2),
    LOW("低", 3);

    private final String label;
    private final int rank;

    Priority(String label, int rank) {
        this.label = label;
        this.rank = rank;
    }

    public String getLabel() {
        return label;
    }

    public int getRank() {
        return rank;
    }
}
