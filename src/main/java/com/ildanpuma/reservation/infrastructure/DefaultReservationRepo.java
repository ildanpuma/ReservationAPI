package com.ildanpuma.reservation.infrastructure;

import com.ildanpuma.reservation.domain.Reservation;
import com.ildanpuma.reservation.domain.ReservationRepo;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class DefaultReservationRepo implements ReservationRepo {

    private final Map<String, Reservation> store = new ConcurrentHashMap<>();

    @Override
    public Reservation save(Reservation reservation) {
        store.put(reservation.getId(), reservation);
        return reservation;
    }

    @Override
    public Optional<Reservation> findById(String id) {
        return Optional.ofNullable(store.get(id));
    }

    @Override
    public boolean existsOverlappingReservation(String userId, String carId, java.time.LocalDateTime startAt, java.time.LocalDateTime endAt) {
        return store.values().stream()
                .filter(res -> "CONFIRMED".equals(res.getStatus()))
                .filter(res -> res.getUserId().equals(userId) || res.getCarId().equals(carId))
                .anyMatch(res -> res.getStartAt().isBefore(endAt) && res.getEndAt().isAfter(startAt));
    }
}

