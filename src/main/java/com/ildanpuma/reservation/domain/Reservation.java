package com.ildanpuma.reservation.domain;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class Reservation {
    private String id;
    private String carId;
    private String userId;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private String status;
}
