package com.ildanpuma.reservation.api.exception;

import com.ildanpuma.reservation.domain.FailureLog;
import com.ildanpuma.reservation.domain.FailureLogRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.TimeoutException;

@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final FailureLogRepository failureLogRepository;

    private void saveFailureLog(Exception ex) {
        failureLogRepository.save(FailureLog.builder()
                .timestamp(LocalDateTime.now())
                .exceptionType(ex.getClass().getSimpleName())
                .message(ex.getMessage())
                .build());
    }

    /**
     * DTO 검증 예외 처리 (@NotNull, @Size)
     * 상태 코드: 400 Bad Request
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            log.error("Validation error - field: [{}], message: [{}]", error.getField(), error.getDefaultMessage());
        }

        Map<String, String> errorResponse = new HashMap<>();
        errorResponse.put("message", "필수 정보 칸이 비어있습니다.");

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorResponse);
    }

    /**
     * 리소스 조회 실패 예외 처리 (NoSuchElementException)
     * 상태 코드: 404 Not Found
     */
    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> handleNotFoundException(NoSuchElementException ex) {
        log.warn("NoSuchElementException: {}", ex.getMessage());
        saveFailureLog(ex);

        Map<String, String> error = new HashMap<>();
        error.put("message", "요청하신 정보를 찾을 수 없습니다.");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(error);
    }

    /**
     * 비즈니스 로직 검증 예외 처리 (IllegalArgumentException)
     * 상태 코드: 400 Bad Request
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgumentException(IllegalArgumentException ex) {
        log.warn("IllegalArgumentException: {}", ex.getMessage(), ex);

        Map<String, String> error = new HashMap<>();
        error.put("message", "잘못된 요청입니다. 입력값을 다시 확인해 주세요.");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
    }

    /**
     * 락 관련 예외 처리
     * 상태 코드: 409 Conflict
     */
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleLockException(IllegalStateException ex) {
        log.warn("Lock/Concurrency conflict: {}", ex.getMessage(), ex);
        saveFailureLog(ex);

        Map<String, String> error = new HashMap<>();
        error.put("message", "이미 처리 중이거나 이미 처리된 예약 요청입니다.");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
    }

    /**
     * 외부 API 통신 지연 (TimeoutException)
     * 상태 코드: 504 Gateway Timeout
     */
    @ExceptionHandler(TimeoutException.class)
    public ResponseEntity<Map<String, String>> handleTimeoutException(TimeoutException ex) {
        log.error("TimeoutException during external Service call: {}", ex.getMessage(), ex);
        saveFailureLog(ex);

        Map<String, String> error = new HashMap<>();
        error.put("message", "서비스 이용에 불편을 드려 죄송합니다.\n 잠시 시스템이 불안정하여 예약을 완료하지 못했습니다.\n 잠시 후 다시 시도해 주세요.");
        return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).body(error);
    }

    /**
     * 런타임 예외 처리 (저장 실패, 재고 부족 등)
     */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleRuntimeException(RuntimeException ex) {
        log.warn("Runtime exception occurred: {}", ex.getMessage(), ex);
        saveFailureLog(ex);
        
        Map<String, String> error = new HashMap<>();
        
        if ("car is already reserved".equals(ex.getMessage())) {
            error.put("message", "요청하신 차량은 현재 예약할 수 없는 상태(재고 없음)입니다.");
            return ResponseEntity.status(HttpStatus.CONFLICT).body(error);
        } else if ("Failed to save reservation.".equals(ex.getMessage())) {
            error.put("message", "예약 정보 저장에 실패했습니다. 잠시 후 다시 시도해 주세요.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
        }
        
        // 그 외 RuntimeException은 일반 에러로 처리
        error.put("message", "서비스 이용에 불편을 드려 죄송합니다.\n 잠시 시스템이 불안정하여 예약을 완료하지 못했습니다.\n 잠시 후 다시 시도해 주세요.");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    /**
     * 기타 모든 서버 내/외부 예외 (Exception)
     * 상태 코드: 500 Internal Server Error
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleGeneralException(Exception ex) {
        log.error("Unhandled Exception: {}", ex.getMessage(), ex);
        saveFailureLog(ex);

        Map<String, String> error = new HashMap<>();
        error.put("message", "서비스 이용에 불편을 드려 죄송합니다.\n 잠시 시스템이 불안정하여 예약을 완료하지 못했습니다.\n 잠시 후 다시 시도해 주세요.");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }
}
