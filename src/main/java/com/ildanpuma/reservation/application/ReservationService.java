package com.ildanpuma.reservation.application;

import com.ildanpuma.reservation.api.dto.ReservationDto;
import com.ildanpuma.reservation.domain.Reservation;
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

        // 락키 생성
        String lockKey = String.format("lock:reservation:car:%s,start:%s,end:%s", request.getCarId(),
                request.getStartAt(), request.getEndAt());

        // 락 유지
        if (!lockManager.tryLock(lockKey, 3000)) {
            throw new IllegalStateException("Reservation request is already being processed or has been completed.");
        }

        // 정상응답이면 저장, 지연이면 timeout, 에러면 사용자에게 에러 응답
        try {
            // 중복 예약 검증
            if (reservationRepo.existsOverlappingReservation(request.getUserId(), request.getCarId(),
                    request.getStartAt(), request.getEndAt())) {
                throw new IllegalStateException("A conflicting reservation already exists.");
            }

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
                Reservation savedReservation = reservationRepo.save(reservation);
                // 저장성공 유무 확인
                if (savedReservation == null) {
                    throw new RuntimeException("Failed to save reservation.");
                }
                return savedReservation.getId();
            } else {
                throw new RuntimeException("car is already reserved");
            }
        } catch (CompletionException e) {
            if (e.getCause() instanceof TimeoutException) {
                throw (TimeoutException) e.getCause();
            }
            throw e;
        } catch (Exception e) {
            throw e;
        } finally {
            // 작업이 성공하든 예외가 발생하든 반드시 락 해제
            lockManager.unlock(lockKey);
        }
    }

    public ReservationDto.Response getReservation(String id) {
        Reservation reservation = reservationRepo.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Reservation not found."));

        return ReservationDto.Response.builder()
                .id(reservation.getId())
                .carId(reservation.getCarId())
                .userId(reservation.getUserId())
                .startAt(reservation.getStartAt())
                .endAt(reservation.getEndAt())
                .status(reservation.getStatus())
                .build();
    }
}