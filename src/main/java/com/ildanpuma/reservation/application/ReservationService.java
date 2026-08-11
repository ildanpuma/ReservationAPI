package com.ildanpuma.reservation.application;

import com.ildanpuma.reservation.api.dto.ReservationDto;
import com.ildanpuma.reservation.domain.ReservationIdGenerator;
import com.ildanpuma.reservation.domain.ReservationRepo;
import com.ildanpuma.reservation.infrastructure.InventoryClient;
import com.ildanpuma.reservation.infrastructure.LockManager;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.NoSuchElementException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
@RequiredArgsConstructor
public class ReservationService {

    private final ReservationRepo reservationRepo;
    private final InventoryClient inventoryClient;
    private final ReservationIdGenerator idGenerator;
    private final LockManager lockManager;

    public String createReservation(ReservationDto.CreateRequest request) throws Exception {
        // 종료 시간이 시작 시간보다 빠른지 확인
        if (!request.getEndAt().isAfter(request.getStartAt())) {
            throw new IllegalArgumentException("Invalid date range: end time is before start time.");
        }

        String lockKey = String.format("lock:reservation:car:%s,start:%s,end:%s", request.getCarId(),
                request.getStartAt(), request.getEndAt());

        // 락 유지
        if (!lockManager.tryLock(lockKey, 3000)) {
            throw new IllegalStateException("Reservation request is already being processed or has been completed.");
        }

        try {
            // 중복 예약 검증
            if (reservationRepo.existsOverlappingReservation(request.getUserId(), request.getCarId(),
                    request.getStartAt(), request.getEndAt())) {
                throw new IllegalStateException("A conflicting reservation already exists.");
            }

            boolean isAvailable = false;
            int maxRetries = 2;
            final String carId = request.getCarId();
            for (int attempt = 0; attempt <= maxRetries; attempt++) {
                try {
                    isAvailable = CompletableFuture
                            .supplyAsync(() -> inventoryClient.isAvailable(carId))
                            .orTimeout(2, TimeUnit.SECONDS)
                            .join();
                    break; // 정상 응답 시 루프 탈출
                } catch (CompletionException e) {
                    if (attempt < maxRetries) {
                        continue;
                    }
                    throw e; // 최대 재시도 횟수 초과 시 예외 던짐
                }
            }

            if (isAvailable) {
                String id = idGenerator.generateId(request.getUserId());
                ReservationDto.Response reservation = ReservationDto.Response.builder()
                        .id(id)
                        .carId(request.getCarId())
                        .userId(request.getUserId())
                        .startAt(request.getStartAt())
                        .endAt(request.getEndAt())
                        .status("CONFIRMED")
                        .build();
                reservation = reservationRepo.save(reservation);
                return reservation.getId();
            } else {
                throw new RuntimeException("car is already reserved");
            }
        } catch (CompletionException e) {
            if (e.getCause() instanceof TimeoutException) {
                throw (TimeoutException) e.getCause();
            }
            throw e;
        } finally {
            // 작업이 성공하든 예외가 발생하든 반드시 락 해제
            lockManager.unlock(lockKey);
        }
    }

    public ReservationDto.Response getReservation(String id) {
        return reservationRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Reservation not found."));
    }
}