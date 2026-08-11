package com.ildanpuma.reservation.domain;

import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

import java.time.LocalDateTime;

@Getter
@Builder
@ToString
public class FailureLog {
    private final LocalDateTime timestamp;
    private final String exceptionType;
    private final String message;
}
