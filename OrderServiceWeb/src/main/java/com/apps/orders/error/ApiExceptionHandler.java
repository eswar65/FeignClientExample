package com.apps.orders.error;

import feign.FeignException;
import feign.RetryableException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(RetryableException.class)
    ProblemDetail unavailable(RetryableException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Downstream service unavailable or timed out");
    }

    @ExceptionHandler(FeignException.class)
    ProblemDetail downstreamError(FeignException exception) {
        if (exception.status() == 404) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Requested resource not found");
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, "Downstream service request failed");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail conflict(DataIntegrityViolationException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Resource conflicts with existing data");
    }
}
