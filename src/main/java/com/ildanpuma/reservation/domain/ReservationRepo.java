package com.ildanpuma.reservation.domain;

public interface ReservationRepo {
    // 예약정보 저장
    Reservation save(Reservation reservation);
}
