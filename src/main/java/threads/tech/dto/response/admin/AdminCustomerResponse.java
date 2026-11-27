package threads.tech.dto.response.admin;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record AdminCustomerResponse(
        Long id,
        String numericId,
        String fullName,
        String email,
        String phone,
        LocalDate dateOfBirth,
        String gender,
        Boolean receiveNewsletter,
        String status,
        LocalDateTime emailVerifiedAt,
        String lockedReason,
        LocalDateTime lastLoginAt,
        LocalDateTime createdAt,
        long orders,
        BigDecimal spend,
        LocalDateTime lastPurchaseAt,
        String lastOrder
) {
}
