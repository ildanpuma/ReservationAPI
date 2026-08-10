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
        if (request.getEndAt().isBefore(request.getStartAt())) {
            throw new IllegalArgumentException("Invalid date range: end time is before start time.");
        }

        // 락키 생성
        String lockKey = String.format("lock:reservation:%s:%s:%s",
                request.getUserId(), request.getCarId(), request.getStartAt());

        // 락 유지
        if (!lockManager.tryLock(lockKey, 3000)) {
            throw new IllegalStateException("이미 처리 중이거나 이미 처리된 예약 요청입니다.");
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
                throw new RuntimeException("재고 확인에 실패했습니다.");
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
}