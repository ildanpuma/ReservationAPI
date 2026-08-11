package com.ildanpuma.reservation.application;

import com.ildanpuma.reservation.api.dto.ReservationDto;
import com.ildanpuma.reservation.api.dto.ReservationDto.CreateRequest;
import com.ildanpuma.reservation.domain.ReservationIdGenerator;
import com.ildanpuma.reservation.domain.ReservationRepo;
import com.ildanpuma.reservation.infrastructure.InventoryClient;
import com.ildanpuma.reservation.infrastructure.LockManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    @Mock
    private ReservationRepo reservationRepo;
    @Mock
    private InventoryClient inventoryClient;
    @Mock
    private ReservationIdGenerator idGenerator;
    @Mock
    private LockManager lockManager;

    @InjectMocks
    private ReservationService reservationService;

    private ReservationDto.CreateRequest createValidRequest(LocalDateTime start, LocalDateTime end) {
        return new ReservationDto.CreateRequest("car-1", start, end, "user-1");
    }

    static Stream<CreateRequest> invalidRequests() {
        LocalDateTime now = LocalDateTime.now();
        return Stream.of(
                new CreateRequest(null, now, now.plusHours(1), "user-1"), // carId null
                new CreateRequest("car-1", null, now.plusHours(1), "user-1"), // startAt null
                new CreateRequest("car-1", now, null, "user-1"), // endAt null
                new CreateRequest("car-1", now, now.plusHours(1), null) // userId null
        );
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    @DisplayName("DTO 검증 실패: 필수값이 null인 경우")
    void createReservation_fail_whenValidationFails(CreateRequest request) {
        // given: 순수 단위 테스트에서는 스프링의 @Valid가 동작하지 않으므로 수동으로 Validator를 생성합니다.
        jakarta.validation.Validator validator = jakarta.validation.Validation.buildDefaultValidatorFactory().getValidator();

        // when: DTO를 검증합니다.
        java.util.Set<jakarta.validation.ConstraintViolation<CreateRequest>> violations = validator.validate(request);

        // then: 에러(위반 사항)가 1개 이상 무조건 발생해야 합니다.
        assertFalse(violations.isEmpty(), "필수값이 null이므로 검증 에러가 발생해야 합니다.");
    }

    @Test
    @DisplayName("생성 성공: 정상적인 예약 요청")
    void createReservation_success() throws Exception {
        // given
        LocalDateTime start = LocalDateTime.now();
        LocalDateTime end = start.plusHours(1);
        ReservationDto.CreateRequest request = createValidRequest(start, end);

        when(lockManager.tryLock(anyString(), anyLong())).thenReturn(true);
        lenient().when(inventoryClient.isAvailable(anyString())).thenReturn(true);
        lenient().when(idGenerator.generateId(anyString())).thenReturn("res-1");

        lenient().when(reservationRepo.save(any(ReservationDto.Response.class))).thenAnswer(i -> i.getArgument(0));

        // when
        String result = reservationService.createReservation(request);

        // then
        assertEquals("res-1", result);
        verify(lockManager).unlock(anyString()); // 종료 시 락 해제 검증
    }

    @Test
    @DisplayName("생성 실패: 시작시간보다 종료시간이 빠름 (경계값 밖)")
    void createReservation_fail_whenEndAtBeforeStartAt() {
        // given
        LocalDateTime start = LocalDateTime.now();
        LocalDateTime end = start.minusMinutes(1);
        ReservationDto.CreateRequest request = createValidRequest(start, end);

        // when & then
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> reservationService.createReservation(request));
        assertTrue(ex.getMessage().contains("Invalid date range"));
    }

    @Test
    @DisplayName("생성 실패: 시작시간과 종료시간이 같음 (경계값 밖)")
    void createReservation_fail_whenEndAtEqualsStartAt() {
        // given
        LocalDateTime start = LocalDateTime.now();
        LocalDateTime end = start; // 동일한 시간
        ReservationDto.CreateRequest request = createValidRequest(start, end);

        // when & then
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> reservationService.createReservation(request));
        assertTrue(ex.getMessage().contains("Invalid date range"));
    }

    @Test
    @DisplayName("생성 실패: 락 획득 실패 (중복/동시성 충돌 분기)")
    void createReservation_fail_whenLockFails() {
        // given
        ReservationDto.CreateRequest request = createValidRequest(LocalDateTime.now(),
                LocalDateTime.now().plusHours(1));
        lenient().when(idGenerator.generateId(anyString())).thenReturn("res-1");
        lenient().when(reservationRepo.save(any(ReservationDto.Response.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(lockManager.tryLock(anyString(), anyLong())).thenReturn(false);

        // when & then
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> reservationService.createReservation(request));
        assertTrue(ex.getMessage().contains("already being processed"));
    }

    @Test
    @DisplayName("생성 실패: 재고 확인 결과 false (재고 없음 분기)")
    void createReservation_fail_whenInventoryNotAvailable() {
        // given
        ReservationDto.CreateRequest request = createValidRequest(LocalDateTime.now(),
                LocalDateTime.now().plusHours(1));
        lenient().when(idGenerator.generateId(anyString())).thenReturn("res-1");
        lenient().when(reservationRepo.save(any(ReservationDto.Response.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(lockManager.tryLock(anyString(), anyLong())).thenReturn(true);
        lenient().when(inventoryClient.isAvailable(anyString())).thenReturn(false);

        // when & then
        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> reservationService.createReservation(request));
        assertEquals("car is already reserved", ex.getMessage());
        verify(lockManager).unlock(anyString());
    }

    @Test
    @DisplayName("생성 실패: 기존 예약과 겹치는 경우 (중복 예약 방지)")
    void createReservation_fail_whenOverlapping() {
        // given
        ReservationDto.CreateRequest request = createValidRequest(LocalDateTime.now(),
                LocalDateTime.now().plusHours(1));
        lenient().when(idGenerator.generateId(anyString())).thenReturn("res-1");
        lenient().when(reservationRepo.save(any(ReservationDto.Response.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(lockManager.tryLock(anyString(), anyLong())).thenReturn(true);
        lenient().when(reservationRepo.existsOverlappingReservation(anyString(), anyString(), any(), any()))
                .thenReturn(true);

        // when & then
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> reservationService.createReservation(request));
        assertEquals("A conflicting reservation already exists.", ex.getMessage());
        verify(lockManager).unlock(anyString());
    }

    @Test
    @DisplayName("생성 실패: DB(저장소) 저장 실패 (null 반환 분기)")
    void createReservation_fail_whenSaveReturnsNull() {
        // given
        ReservationDto.CreateRequest request = createValidRequest(LocalDateTime.now(),
                LocalDateTime.now().plusHours(1));
        lenient().when(lockManager.tryLock(anyString(), anyLong())).thenReturn(true);
        lenient().when(inventoryClient.isAvailable(anyString())).thenReturn(true);
        lenient().when(idGenerator.generateId(anyString())).thenReturn("res-1");

        lenient().when(reservationRepo.save(any(ReservationDto.Response.class))).thenReturn(null);

        // when & then
        assertThrows(NullPointerException.class,
                () -> reservationService.createReservation(request));
        verify(lockManager).unlock(anyString());
    }

    @Test
    @DisplayName("생성 실패: 외부 서비스 타임아웃 지연 (비동기 지연 분기)")
    void createReservation_fail_whenInventoryTimeout() {
        // given
        ReservationDto.CreateRequest request = createValidRequest(LocalDateTime.now(),
                LocalDateTime.now().plusHours(1));
        lenient().when(idGenerator.generateId(anyString())).thenReturn("res-1");
        lenient().when(reservationRepo.save(any(ReservationDto.Response.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(lockManager.tryLock(anyString(), anyLong())).thenReturn(true);

        lenient().when(inventoryClient.isAvailable(anyString())).thenAnswer(invocation -> {
            try {
                Thread.sleep(2500); // 2초 타임아웃을 초과하도록 지연
            } catch (InterruptedException e) {
                // ignore
            }
            return true;
        });

        // when & then
        assertThrows(TimeoutException.class, () -> reservationService.createReservation(request));
        verify(lockManager).unlock(anyString()); // 예외가 발생해도 락은 해제되어야 함
    }

    @Test
    @DisplayName("조회 성공: 존재하는 데이터 조회")
    void getReservation_success() {
        // given
        String resId = "res-1";
        ReservationDto.Response reservation = ReservationDto.Response.builder()
                .id(resId).carId("car-1").userId("user-1").status("CONFIRMED").build();
        lenient().when(reservationRepo.findById(resId)).thenReturn(Optional.of(reservation));

        // when
        ReservationDto.Response response = reservationService.getReservation(resId);

        // then
        assertNotNull(response);
        assertEquals(resId, response.getId());
        assertEquals("car-1", response.getCarId());
    }

    @Test
    @DisplayName("조회 실패: 데이터 없음 (Not Found 분기)")
    void getReservation_fail_whenNotFound() {
        // given
        String resId = "invalid-id";
        lenient().when(reservationRepo.findById(resId)).thenReturn(Optional.empty());

        // when & then
        assertThrows(NoSuchElementException.class, () -> reservationService.getReservation(resId));
    }
}
