package com.ildanpuma.reservation.api;

import com.ildanpuma.reservation.api.dto.ReservationDto;
import com.ildanpuma.reservation.application.ReservationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;
import java.util.Map;
import com.ildanpuma.reservation.domain.FailureLogRepository;

@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    private final FailureLogRepository failureLogRepository;

    @PostMapping
    public ResponseEntity<Map<String, String>> createReservation(@Valid @RequestBody ReservationDto.CreateRequest request) throws Exception {
        String reservationId = reservationService.createReservation(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", reservationId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ReservationDto.Response> getReservation(@PathVariable String id) {
        ReservationDto.Response response = reservationService.getReservation(id);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/faillist/{limit}")
    public ResponseEntity<List<com.ildanpuma.reservation.domain.FailureLog>> getFailList(@PathVariable int limit) {
        return ResponseEntity.ok(failureLogRepository.findRecentLogs(limit));
    }
}
