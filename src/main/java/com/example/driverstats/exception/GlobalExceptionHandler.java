package com.example.driverstats.exception;

import com.example.driverstats.model.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

/**
 * 全局异常处理：把各类异常统一转换成 {code, message, data} 结构的 JSON
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 业务校验不通过（文件为空、司机ID重复、数字非法等）：400 + 具体提示 */
    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException e) {
        return ResponseEntity.badRequest().body(ApiResponse.error(400, e.getMessage()));
    }

    /** 上传请求中没有 file 参数，或请求本身不是文件上传（multipart）请求：提示用户先选择文件 */
    @ExceptionHandler({MissingServletRequestPartException.class, MissingServletRequestParameterException.class,
            MultipartException.class})
    public ResponseEntity<ApiResponse<Void>> handleMissingFile(Exception e) {
        return ResponseEntity.badRequest().body(ApiResponse.error(400, "请选择要上传的 Excel 文件"));
    }

    /** 文件超过 spring.servlet.multipart.max-file-size 限制 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleFileTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.badRequest().body(ApiResponse.error(400, "上传的文件过大，请控制在 20MB 以内"));
    }

    /** Spring MVC 自身的请求错误（请求方式不支持、参数类型不对等）：沿用其状态码 */
    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<ApiResponse<Void>> handleSpringMvcError(ErrorResponseException e) {
        int status = e.getStatusCode().value();
        return ResponseEntity.status(status).body(ApiResponse.error(status, "请求不合法：" + e.getBody().getDetail()));
    }

    /** 兜底：未预期的异常记录日志，返回 500 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) {
        log.error("未处理的异常", e);
        return ResponseEntity.status(500).body(ApiResponse.error(500, "服务器处理失败，请查看后台日志"));
    }
}
