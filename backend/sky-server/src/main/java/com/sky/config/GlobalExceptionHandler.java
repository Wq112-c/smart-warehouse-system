package com.sky.config;


import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import com.sky.exception.BaseException;
import com.sky.result.Result;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // 业务异常
    @ExceptionHandler(BaseException.class)
    public Result<?> handlerBusinessException(BaseException e) {
        return Result.error(e.getMessage());
    }

    // 请求体 JSON 参数格式错误
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<?> handlerMessageNotReadable(HttpMessageNotReadableException e) {
        return Result.error("请求参数格式错误");
    }

    // 查询参数类型错误
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public Result<?> handlerTypeMismatch(MethodArgumentTypeMismatchException e) {
        return Result.error("参数类型错误");
    }

    // Sa-Token 未登录
    @ExceptionHandler(NotLoginException.class)
    public Result<?> handlerNotLogin(NotLoginException e) {
        return Result.error("未登录，请先登录");
    }

    // Sa-Token 无权限
    @ExceptionHandler(NotPermissionException.class)
    public Result<?> handlerNoPermission(NotPermissionException e) {
        return Result.error("没有该操作权限");
    }

    // JSON参数校验异常 @Valid
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<?> validException(MethodArgumentNotValidException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String msg = fieldError != null ? fieldError.getDefaultMessage() : "参数非法";
        return Result.error(msg);
    }

    // 表单参数校验异常
    @ExceptionHandler(BindException.class)
    public Result<?> bindException(BindException e) {
        FieldError fieldError = e.getBindingResult().getFieldError();
        String msg = fieldError != null ? fieldError.getDefaultMessage() : "参数绑定失败";
        return Result.error(msg);
    }

    // 空指针异常
    @ExceptionHandler(NullPointerException.class)
    public Result<?> nullPoint(NullPointerException e) {
        e.printStackTrace();
        return Result.error("数据为空，操作失败");
    }

    // 兜底所有异常
    @ExceptionHandler(Exception.class)
    public Result<?> allException(Exception e) {
        e.printStackTrace();
        return Result.error("服务器内部异常：" + e.getMessage());
    }
}
