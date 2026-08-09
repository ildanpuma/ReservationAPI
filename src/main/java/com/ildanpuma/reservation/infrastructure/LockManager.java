package com.ildanpuma.reservation.infrastructure;

public interface LockManager {
    /**
     * 락 획득을 시도
     * @param key 락 식별키
     * @param timeoutMillis 락 유효 시간(밀리초)
     * @return 락 획득 성공 여부
     */
    boolean tryLock(String key, long timeoutMillis);

    /**
     * 락 해제
     * @param key 락 식별키
     */
    void unlock(String key);
}