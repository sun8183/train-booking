package com.example.train_booking.common.error;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    // 좌석 요청
    INVALID_SEAT_REQUEST(HttpStatus.BAD_REQUEST, "좌석 선택이 올바르지 않습니다"),          // 비어 있음, null, 중복
    SEAT_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 좌석입니다"),
    SEAT_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "예약 가능한 좌석 수를 초과했습니다"),          // 운행당 합계, 예약 1건당 4석 모두 (숫자는 detail로)
    SEAT_NOT_AVAILABLE(HttpStatus.CONFLICT, "이미 다른 고객이 선택했거나 판매된 좌석입니다"),
    SEAT_NOT_HELD_BY_USER(HttpStatus.CONFLICT, "고객님이 선택한 좌석이 아닙니다"),          // sell/release 시 점유자 불일치

    // 예약
    RESERVATION_NOT_FOUND(HttpStatus.NOT_FOUND, "존재하지 않는 예약입니다"),
    NOT_RESERVATION_OWNER(HttpStatus.FORBIDDEN, "본인의 예약만 처리할 수 있습니다"),
    RESERVATION_EXPIRED(HttpStatus.CONFLICT, "결제 가능 시간이 지났습니다. 좌석을 다시 선택해 주세요"),
    INVALID_RESERVATION_STATUS(HttpStatus.CONFLICT, "현재 예약 상태에서는 처리할 수 없습니다");  // 이미 결제됨, 이미 실패 처리됨 등

    private final HttpStatus status;
    private final String message;

    ErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    public HttpStatus getStatus() { return status; }
    public String getMessage() { return message; }
}
