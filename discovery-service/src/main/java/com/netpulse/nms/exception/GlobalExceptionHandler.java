package com.netpulse.nms.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(SubnetException.class)
    public ResponseEntity<ErrorResponse> handleSubnetException(SubnetException ex) {

        HttpStatus status = switch (ex.getErrorCode()) {
            case INVALID_CIDR_FORMAT,
                 INVALID_PREFIX_LENGTH,
                 INVALID_IP_FORMAT,
                 INVALID_OCTET_RANGE -> HttpStatus.BAD_REQUEST;
            case UNSUPPORTED_IP_VERSION -> HttpStatus.NOT_IMPLEMENTED;
        };

        return ResponseEntity
                .status(status)
                .body(ErrorResponse.of(ex.getErrorCode(), ex.getMessage()));
    }
}
