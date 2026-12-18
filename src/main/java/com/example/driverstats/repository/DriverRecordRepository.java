package com.example.driverstats.repository;

import com.example.driverstats.model.DriverRecord;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 司机记录数据访问层（Spring Data JPA 自动实现）
 */
public interface DriverRecordRepository extends JpaRepository<DriverRecord, Long> {
}
