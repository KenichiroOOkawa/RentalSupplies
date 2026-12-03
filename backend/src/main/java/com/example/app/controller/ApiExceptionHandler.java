package com.example.app.controller;

import com.example.app.dto.ApiError;
import com.example.app.exception.SupplyRegistrationException;
import com.example.app.exception.SupplyOperationException;
import com.example.app.exception.BorrowException;
import com.example.app.exception.ReturnException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ReturnException.class)
    public ResponseEntity<ApiError> handleReturnException(ReturnException exception) {
        HttpStatus status = HttpStatus.BAD_REQUEST;
        if (exception.getReason() == ReturnException.Reason.LOAN_NOT_FOUND) {
            status = HttpStatus.NOT_FOUND;
        } else if (exception.getReason() == ReturnException.Reason.LOAN_ALREADY_RETURNED) {
            status = HttpStatus.CONFLICT;
        }
        return ResponseEntity.status(status)
                .body(new ApiError(exception.getReason().name(), exception.getMessage()));
    }

    @ExceptionHandler(BorrowException.class)
    public ResponseEntity<ApiError> handleBorrowException(BorrowException exception) {
        HttpStatus status = switch (exception.getReason()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case SUPPLY_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case SUPPLY_ALREADY_ON_LOAN -> HttpStatus.CONFLICT;
        };
        String code = exception.getReason() == BorrowException.Reason.SUPPLY_ALREADY_ON_LOAN
                ? "SUPPLY_ALREADY_ON_LOAN" : "BORROW_FALLED";
        return ResponseEntity.status(status).body(new ApiError(code, exception.getMessage()));
    }

    @ExceptionHandler(SupplyOperationException.class)
    public ResponseEntity<ApiError> handleSupplyOperationException(SupplyOperationException exception) {
        HttpStatus status = exception.getReason() == SupplyOperationException.Reason.SUPPLY_NOT_FOUND
                ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status)
                .body(new ApiError(exception.getReason().name(), exception.getMessage()));
    }

    @ExceptionHandler(SupplyRegistrationException.class)
    public ResponseEntity<ApiError> handleSupplyRegistrationException(SupplyRegistrationException exception) {
        HttpStatus status = exception.getReason()
                == SupplyRegistrationException.Reason.CATEGORY_ALREADY_EXISTS
                ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
        return ResponseEntity.status(status)
                .body(new ApiError(exception.getReason().name(), exception.getMessage()));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        Object handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE,
                RequestAttributes.SCOPE_REQUEST);
        if (handler instanceof HandlerMethod handlerMethod) {
            if (SupplyController.class.isAssignableFrom(handlerMethod.getBeanType())) {
                String code = request instanceof ServletWebRequest servletRequest
                        && HttpMethod.PUT.equals(servletRequest.getHttpMethod())
                        ? "SUPPLY_FALLED" : "REGIST_FALLED";
                return super.handleExceptionInternal(exception,
                        new ApiError(code, "JSON形式や項目の型を確認してください"), headers, status, request);
            }
            if (BorrowController.class.isAssignableFrom(handlerMethod.getBeanType())) {
                return super.handleExceptionInternal(exception,
                        new ApiError("BORROW_FALLED", "貸出申請のJSON形式や項目の型を確認してください"),
                        headers, status, request);
            }
        }
        return handleExceptionInternal(exception, null, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        HttpStatus httpStatus = HttpStatus.resolve(status.value());
        String code = httpStatus == null ? "REQUEST_FAILED" : httpStatus.name();
        return super.handleExceptionInternal(exception,
                new ApiError(code, "リクエストを処理できませんでした"), headers, status, request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpectedException(Exception exception) {
        log.error("Unexpected request failure", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiError("INTERNAL_SERVER_ERROR", "サーバーでエラーが発生しました"));
    }
}
