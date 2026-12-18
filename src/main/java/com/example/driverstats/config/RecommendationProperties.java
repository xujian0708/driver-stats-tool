package com.example.driverstats.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 活动推荐规则的阈值，对应 application.yml 中以 recommend. 开头的配置项。
 * 所有阈值都有默认值，不配置也能运行；调整后重启服务生效。
 */
@Component
@ConfigurationProperties(prefix = "recommend")
public class RecommendationProperties {

    /** 零单司机占比达到该比例时，建议做新手冲单活动 */
    private double zeroOrderRate = 0.15;

    /** 后半段日均新增比前半段下降达到该比例时，建议拉新加码 */
    private double slowdownRate = 0.20;

    /** 后半段日均新增比前半段增长达到该比例时，建议做新司机留存承接 */
    private double growthRate = 0.20;

    /** 单均补贴（元/单）达到该值时，建议优化补贴结构 */
    private double subsidyPerOrder = 2.00;

    /** 单日新增占总新增的比例达到该值时，建议复盘高峰渠道 */
    private double peakShare = 0.40;

    /** 参与判断高峰渠道的最少司机数：人数太少时单日占比天然偏高，不做判断 */
    private int peakMinDrivers = 10;

    public double getZeroOrderRate() {
        return zeroOrderRate;
    }

    public void setZeroOrderRate(double zeroOrderRate) {
        this.zeroOrderRate = zeroOrderRate;
    }

    public double getSlowdownRate() {
        return slowdownRate;
    }

    public void setSlowdownRate(double slowdownRate) {
        this.slowdownRate = slowdownRate;
    }

    public double getGrowthRate() {
        return growthRate;
    }

    public void setGrowthRate(double growthRate) {
        this.growthRate = growthRate;
    }

    public double getSubsidyPerOrder() {
        return subsidyPerOrder;
    }

    public void setSubsidyPerOrder(double subsidyPerOrder) {
        this.subsidyPerOrder = subsidyPerOrder;
    }

    public double getPeakShare() {
        return peakShare;
    }

    public void setPeakShare(double peakShare) {
        this.peakShare = peakShare;
    }

    public int getPeakMinDrivers() {
        return peakMinDrivers;
    }

    public void setPeakMinDrivers(int peakMinDrivers) {
        this.peakMinDrivers = peakMinDrivers;
    }
}
