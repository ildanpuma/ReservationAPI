package com.ildanpuma.reservation.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

public class ReservationDto {

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateRequest {
        @NotNull(message = "carId is required")
        @Size(max = 3000)
        private String carId;

        @NotNull(message = "startAt is required")
        private LocalDateTime startAt;

        @NotNull(message = "endAt is required")
        private LocalDateTime endAt;

        @NotNull(message = "userId is required")
        @Size(max = 3000)
        private String userId;
    }

    @Getter
    @Builder(toBuilder = true)
    public static class Response {
        private String id;
        private String carId;
        private String userId;
        private LocalDateTime startAt;
        private LocalDateTime endAt;
        private String status;
    }
}
