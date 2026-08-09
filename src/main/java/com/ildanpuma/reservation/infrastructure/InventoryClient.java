package com.ildanpuma.reservation.infrastructure;

public interface InventoryClient {
    boolean isAvailable(String carId);
}
