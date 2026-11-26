package threads.tech.dto.response.order;

import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@Builder
public class ShippingMethodResponse {

    private String code;
    private String name;
    private String description;
    private BigDecimal baseCost;
}
