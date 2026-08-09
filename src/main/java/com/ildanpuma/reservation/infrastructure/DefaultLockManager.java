package com.ildanpuma.reservation.infrastructure;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

@Component
public class DefaultLockManager implements LockManager {

    private static class LockInfo {
        private final long expireTime;

        public LockInfo(long expireTime) {
            this.expireTime = expireTime;
        }

        public boolean isExpired(long currentTime) {
            return this.expireTime < currentTime;
        }
    }

    private final ConcurrentHashMap<String, LockInfo> locks = new ConcurrentHashMap<>();

    @Override
    public boolean tryLock(String key, long timeout) {
        long now = System.currentTimeMillis();
        long newExpireTime = now + timeout;

        boolean[] isAcquired = new boolean[1];

        locks.compute(key, (k, currentLock) -> {
            if (currentLock == null || currentLock.isExpired(now)) {
                isAcquired[0] = true;
                return new LockInfo(newExpireTime);
            }
            return currentLock;
        });

        return isAcquired[0];
    }

    @Override
    public void unlock(String key) {
        locks.remove(key);
    }
}
