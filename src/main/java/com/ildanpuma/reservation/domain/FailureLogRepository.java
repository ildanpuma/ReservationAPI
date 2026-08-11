package com.ildanpuma.reservation.domain;

import java.util.List;

public interface FailureLogRepository {
    void save(FailureLog log);
    List<FailureLog> findRecentLogs(int limit);
}
