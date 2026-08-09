package com.ildanpuma.reservation.infrastructure;

import com.ildanpuma.reservation.domain.Reservation;
import com.ildanpuma.reservation.domain.ReservationRepo;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class InMemoryReservationRepo implements ReservationRepo {

    private final Map<String, Reservation> store = new ConcurrentHashMap<>();

    @Override
    public Reservation save(Reservation reservation) {
        store.put(reservation.getId(), reservation);
        return reservation;
    }
}
