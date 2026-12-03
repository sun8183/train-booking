package com.example.train_booking.common.error;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ErrorResponse> handle(BusinessException e) {
        ErrorCode c = e.getErrorCode();
        return ResponseEntity.status(c.getStatus())
                .body(new ErrorResponse(c.name(), e.getMessage()));   // detail이 있으면 detail, 없으면 ErrorCode 기본 문구
    }
}
