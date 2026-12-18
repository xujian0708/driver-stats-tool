package com.example.driverstats.exception;

/**
 * 业务异常：由参数校验、文件校验等业务规则触发，统一以 HTTP 400 + 提示信息返回给前端
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
