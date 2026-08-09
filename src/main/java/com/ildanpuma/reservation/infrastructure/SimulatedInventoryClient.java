package com.ildanpuma.reservation.infrastructure;

import org.springframework.stereotype.Component;
import java.util.Random;

@Component
public class SimulatedInventoryClient implements InventoryClient {
    private final Random random = new Random();

    @Override
    public boolean isAvailable(String carId) {
        int chance = random.nextInt(100);
        int randomDelay = (random.nextInt(5000 - 3000 + 1) + 3000);
        if (chance < 70) {
            // 70%: 정상 응답
            return true;
        } else if (chance < 85) {
            // 15%: 3초 이상 통신 지연 발생
            try {
                Thread.sleep(randomDelay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return true;
        } else {
            // 15%: 통신 즉시 에러 발생 (500 에러 등 모사)
            throw new RuntimeException("Inventory Service Error");
        }
    }
}
