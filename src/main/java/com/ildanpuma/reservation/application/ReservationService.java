package com.ildanpuma.reservation.application;

import com.ildanpuma.reservation.api.dto.ReservationDto;
import com.ildanpuma.reservation.domain.Reservation;
import com.ildanpuma.reservation.domain.ReservationIdGenerator;
import com.ildanpuma.reservation.domain.ReservationRepo;
import com.ildanpuma.reservation.infrastructure.InventoryClient;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
//import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
@RequiredArgsConstructor
public class ReservationService {

    private final ReservationRepo reservationRepo;
    private final InventoryClient inventoryClient;
    private final ReservationIdGenerator idGenerator;

    // @Transactional
    public String createReservation(ReservationDto.CreateRequest request) {
        // 종료 시간이 시작 시간보다 빠른지 확인
        if (request.getEndAt().isBefore(request.getStartAt())) {
            throw new IllegalArgumentException("Invalid date range: end time is before start time.");
        }

        // 정상응답이면 저장, 지연이면 timeout, 에러면 사용자에게 에러 응답
        try {
            boolean isAvailable = CompletableFuture
                    .supplyAsync(() -> inventoryClient.isAvailable(request.getCarId()))
                    .orTimeout(2, TimeUnit.SECONDS)
                    .join();

            if (isAvailable) {
                Reservation reservation = Reservation.builder()
                        .id(idGenerator.generateId(request.getUserId()))
                        .carId(request.getCarId())
                        .userId(request.getUserId())
                        .startAt(request.getStartAt())
                        .endAt(request.getEndAt())
                        .status("CONFIRMED")
                        .build();
                reservationRepo.save(reservation);
                return reservation.getId();
            } else {
                return "fail";
            }
        } catch (CompletionException e) {
            if (e.getCause() instanceof TimeoutException) {
                return "timeout";
            }
            return "error";
        } catch (Exception e) {
            return "error";
        }
    }
}