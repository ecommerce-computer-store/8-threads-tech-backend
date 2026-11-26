package threads.tech.dto.response.payment;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PaymentMethodResponse {

    private String code;
    private String name;
    private String description;

    /** false khi cổng chưa được cấu hình khóa: FE hiển thị nhưng không cho chọn. */
    private boolean enabled;

    private boolean online;
}