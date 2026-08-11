package com.ildanpuma.reservation.api;

import com.ildanpuma.reservation.domain.Reservation;
import com.ildanpuma.reservation.domain.ReservationIdGenerator;
import com.ildanpuma.reservation.domain.ReservationRepo;
import com.ildanpuma.reservation.infrastructure.InventoryClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = { com.ildanpuma.reservation.ReservationApiApplication.class,
                ReservationApiIntegrationTest.MockConfig.class })
class ReservationApiIntegrationTest {

        @Autowired
        private WebApplicationContext context;

        private MockMvc mockMvc;

        @Autowired
        private ReservationRepo reservationRepo;

        @Autowired
        private ReservationIdGenerator idGenerator;

        @Autowired
        private InventoryClient inventoryClient;

        @TestConfiguration
        static class MockConfig {
                @Bean
                @Primary
                public InventoryClient inventoryClientMock() {
                        return Mockito.mock(InventoryClient.class);
                }
        }

        @BeforeEach
        public void setup() {
                this.mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        }

        @Test
        @DisplayName("정상적인 값을 입력받고 모든 절차가 정상적으로 끝났을 때의 상황")
        void createReservation_success() throws Exception {
                // given
                String requestJson = "{"
                                + "\"carId\": \"car-100\","
                                + "\"startAt\": \"" + LocalDateTime.now().plusDays(1).toString() + "\","
                                + "\"endAt\": \"" + LocalDateTime.now().plusDays(2).toString() + "\","
                                + "\"userId\": \"user-1\""
                                + "}";

                // 외부 서비스가 정상적으로 즉시 true를 반환한다고 가정
                when(inventoryClient.isAvailable(anyString())).thenReturn(true);

                // when & then
                mockMvc.perform(post("/api/reservations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestJson))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.id").exists());
        }

        @Test
        @DisplayName("외부 서비스의 지연으로 인한 상황에서의 사용자 메세지 확인")
        void createReservation_fail_timeout() throws Exception {
                // given
                String requestJson = "{"
                                + "\"carId\": \"car-200\","
                                + "\"startAt\": \"" + LocalDateTime.now().plusDays(1).toString() + "\","
                                + "\"endAt\": \"" + LocalDateTime.now().plusDays(2).toString() + "\","
                                + "\"userId\": \"user-2\""
                                + "}";

                // 외부 서비스가 3초간 응답하지 않아 타임아웃이 발생하도록 모의(Mock) 설정
                when(inventoryClient.isAvailable(anyString())).thenAnswer(invocation -> {
                        Thread.sleep(3000);
                        return true;
                });

                // when & then
                mockMvc.perform(post("/api/reservations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestJson))
                                .andExpect(status().isGatewayTimeout())
                                .andExpect(jsonPath("$.message")
                                                .value(org.hamcrest.Matchers.containsString("잠시 시스템이 불안정하여")));
        }

        @Test
        @DisplayName("예약번호를 받아 예약을 조회하여 예약정보를 반환해주는 상황")
        void getReservation_success() throws Exception {
                LocalDateTime startAt = LocalDateTime.now().plusDays(1).withNano(0);
                LocalDateTime endAt = LocalDateTime.now().plusDays(2).withNano(0);

                // given
                String expectedId = idGenerator.generateId("user-3");
                Reservation reservation = Reservation.builder()
                                .id(expectedId)
                                .carId("car-300")
                                .userId("user-3")
                                .startAt(startAt)
                                .endAt(endAt)
                                .status("CONFIRMED")
                                .build();
                reservationRepo.save(reservation);

                // when & then
                mockMvc.perform(get("/api/reservations/" + expectedId))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(expectedId))
                                .andExpect(jsonPath("$.carId").value("car-300"))
                                .andExpect(jsonPath("$.userId").value("user-3"))
                                .andExpect(jsonPath("$.startAt").value(startAt.toString()))
                                .andExpect(jsonPath("$.endAt").value(endAt.toString()))
                                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        }

        @Test
        @DisplayName("예약이 이미 존재할 때 예약이 안되는 상황 (중복 예약 방지)")
        void createReservation_fail_when_overlapping() throws Exception {
                LocalDateTime startAt = LocalDateTime.now().plusDays(5).withNano(0);
                LocalDateTime endAt = LocalDateTime.now().plusDays(6).withNano(0);

                // given: 이미 확정된 예약이 DB에 존재함
                String expectedId = idGenerator.generateId("user-4");
                Reservation existingReservation = Reservation.builder()
                                .id(expectedId)
                                .carId("car-400")
                                .userId("user-4")
                                .startAt(startAt)
                                .endAt(endAt)
                                .status("CONFIRMED")
                                .build();
                reservationRepo.save(existingReservation);

                // 동일한 시간에 같은 유저가 다른 차량 예약을 시도하는 경우
                String requestJsonUserOverlap = "{"
                                + "\"carId\": \"car-500\","
                                + "\"startAt\": \"" + startAt.toString() + "\","
                                + "\"endAt\": \"" + endAt.toString() + "\","
                                + "\"userId\": \"user-4\""
                                + "}";

                // 동일한 시간에 다른 유저가 같은 차량 예약을 시도하는 경우
                String requestJsonCarOverlap = "{"
                                + "\"carId\": \"car-400\","
                                + "\"startAt\": \"" + startAt.toString() + "\","
                                + "\"endAt\": \"" + endAt.toString() + "\","
                                + "\"userId\": \"user-5\""
                                + "}";

                // when & then 1: 같은 유저의 예약 시도 -> 409 Conflict 발생해야 함
                mockMvc.perform(post("/api/reservations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestJsonUserOverlap))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.message").value("이미 처리 중이거나 이미 처리된 예약 요청입니다."));

                // when & then 2: 같은 차량의 예약 시도 -> 409 Conflict 발생해야 함
                mockMvc.perform(post("/api/reservations")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestJsonCarOverlap))
                                .andExpect(status().isConflict())
                                .andExpect(jsonPath("$.message").value("이미 처리 중이거나 이미 처리된 예약 요청입니다."));
        }
}
