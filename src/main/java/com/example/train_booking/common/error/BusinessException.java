package com.example.train_booking.common.error;

public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public BusinessException(ErrorCode errorCode, String detail) {
        super(detail);                                 // 상황에 맞는 메시지
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() { return errorCode; }
}
