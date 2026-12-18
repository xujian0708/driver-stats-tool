package com.example.driverstats.exception;

import com.example.driverstats.model.ApiResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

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

    /** Spring MVC 自身的请求错误（参数类型不对等）：沿用其状态码 */
    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<ApiResponse<Void>> handleSpringMvcError(ErrorResponseException e) {
        return springMvcError(e.getStatusCode().value(), e.getBody().getDetail());
    }

    /**
     * 同样属于请求错误、但直接实现 ErrorResponse 接口（而非继承 ErrorResponseException）的 Spring MVC 异常：
     * 请求方式不支持（405）、接口或资源不存在（404）、Content-Type 不支持（415）。
     * ErrorResponse 是接口，不能直接作为 @ExceptionHandler 的参数类型，因此逐个列出。
     * 如果不单独处理，这些异常会落到兜底的 500，把客户端的错误误报成服务器故障。
     */
    @ExceptionHandler({HttpRequestMethodNotSupportedException.class, HttpMediaTypeNotSupportedException.class,
            NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiResponse<Void>> handleSpringMvcErrorResponse(Exception e) {
        ErrorResponse error = (ErrorResponse) e;
        return springMvcError(error.getStatusCode().value(), error.getBody().getDetail());
    }

    /** 把 Spring MVC 的错误原因包装成统一结构；个别异常没有 detail，此时只提示状态码 */
    private ResponseEntity<ApiResponse<Void>> springMvcError(int status, String detail) {
        String message = "请求不合法：" + (detail != null ? detail : "HTTP 状态码 " + status);
        return ResponseEntity.status(status).body(ApiResponse.error(status, message));
    }

    /** 兜底：未预期的异常记录日志，返回 500 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e) {
        log.error("未处理的异常", e);
        return ResponseEntity.status(500).body(ApiResponse.error(500, "服务器处理失败，请查看后台日志"));
    }
}
