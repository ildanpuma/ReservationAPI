package com.ildanpuma.reservation.infrastructure;

import com.ildanpuma.reservation.domain.FailureLog;
import com.ildanpuma.reservation.domain.FailureLogRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.stream.Collectors;

@Repository
public class InMemoryFailureLogRepository implements FailureLogRepository {

    private final ConcurrentLinkedDeque<FailureLog> logs = new ConcurrentLinkedDeque<>();
    private static final int MAX_SIZE = 100;

    @Override
    public void save(FailureLog log) {
        logs.addFirst(log); // 최신 로그가 맨 앞에 오도록 추가
        // 메모리 한도 초과 시 가장 오래된 로그 제거
        while (logs.size() > MAX_SIZE) {
            logs.pollLast();
        }
    }

    @Override
    public List<FailureLog> findRecentLogs(int limit) {
        // limit은 최대 100건으로 제한
        int actualLimit = Math.min(limit, 100);
        return logs.stream()
                .limit(actualLimit)
                .collect(Collectors.toList());
    }
}
