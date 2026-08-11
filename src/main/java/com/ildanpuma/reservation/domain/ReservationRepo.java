package com.ildanpuma.reservation.domain;

import com.ildanpuma.reservation.api.dto.ReservationDto;
import java.util.Optional;

public interface ReservationRepo {
    // 예약정보 저장
    ReservationDto.Response save(ReservationDto.Response reservation);

    // 예약정보 조회
    Optional<ReservationDto.Response> findById(String id);

    // 겹치는 예약이 있는지 확인 (같은 유저 혹은 같은 차량)
    boolean existsOverlappingReservation(String userId, String carId, java.time.LocalDateTime startAt, java.time.LocalDateTime endAt);
}
