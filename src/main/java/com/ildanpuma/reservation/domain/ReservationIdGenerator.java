package com.ildanpuma.reservation.domain;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class ReservationIdGenerator {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    public String generateId(String userId) {
        String dateTimeStr = LocalDateTime.now().format(FORMATTER);
        int randomNum = ThreadLocalRandom.current().nextInt(10000);
        
        // 포맷: RES-20260809143025-USER123-0482
        return String.format("RES-%s-%s-%04d", dateTimeStr, userId, randomNum);
    }
}
