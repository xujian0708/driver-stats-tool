package com.example.driverstats.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 司机运营记录：对应导入 Excel 中的一行数据，同时是数据库表 driver_record 的实体
 */
@Entity
@Table(name = "driver_record")
public class DriverRecord {

    /** 主键，自增 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 司机ID（业务唯一键） */
    @Column(name = "driver_id", nullable = false, unique = true, length = 64)
    private String driverId;

    /** 司机姓名 */
    @Column(name = "driver_name", length = 64)
    private String driverName;

    /** 入网日期 */
    @Column(name = "driver_join_date", nullable = false)
    private LocalDate joinDate;

    /** 完成订单数 */
    @Column(name = "order_count", nullable = false)
    private Integer orderCount;

    /** 补贴金额 */
    @Column(name = "subsidy_amount", nullable = false, precision = 18, scale = 4)
    private BigDecimal subsidyAmount;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getDriverId() {
        return driverId;
    }

    public void setDriverId(String driverId) {
        this.driverId = driverId;
    }

    public String getDriverName() {
        return driverName;
    }

    public void setDriverName(String driverName) {
        this.driverName = driverName;
    }

    public LocalDate getJoinDate() {
        return joinDate;
    }

    public void setJoinDate(LocalDate joinDate) {
        this.joinDate = joinDate;
    }

    public Integer getOrderCount() {
        return orderCount;
    }

    public void setOrderCount(Integer orderCount) {
        this.orderCount = orderCount;
    }

    public BigDecimal getSubsidyAmount() {
        return subsidyAmount;
    }

    public void setSubsidyAmount(BigDecimal subsidyAmount) {
        this.subsidyAmount = subsidyAmount;
    }
}
