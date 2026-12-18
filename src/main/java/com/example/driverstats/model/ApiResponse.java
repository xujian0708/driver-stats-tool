package com.example.driverstats.model;

/**
 * 统一接口返回结构
 *
 * @param code    状态码：200 成功，其它为失败
 * @param message 提示信息（成功说明或错误原因）
 * @param data    业务数据，失败时为 null
 */
public record ApiResponse<T>(int code, String message, T data) {

    public static <T> ApiResponse<T> ok(String message, T data) {
        return new ApiResponse<>(200, message, data);
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null);
    }
}
