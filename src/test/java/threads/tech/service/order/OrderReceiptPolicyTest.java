package threads.tech.service.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import threads.tech.dto.response.user.UserOrderResponse;
import threads.tech.entity.Order;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrderReceiptPolicyTest {

    @Test
    void serializesVietnameseStatusLabelWithoutMojibake() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        assertStatusLabel(objectMapper, "PENDING", null, "Chờ xác nhận");
        assertStatusLabel(objectMapper, "DELIVERED", java.time.LocalDateTime.now(), "Hoàn thành");
    }

    private void assertStatusLabel(
            ObjectMapper objectMapper, String status, java.time.LocalDateTime receivedAt, String expected
    ) throws Exception {
        Order order = Order.builder()
                .status(status)
                .receivedAt(receivedAt)
                .build();
        UserOrderResponse response = UserOrderResponse.builder()
                .statusLabel(OrderReceiptPolicy.statusLabel(order))
                .build();

        byte[] json = objectMapper.writeValueAsBytes(response);
        String actual = objectMapper.readTree(json).get("statusLabel").asText();
        assertEquals(expected, actual);
    }
}
