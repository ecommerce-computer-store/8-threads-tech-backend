package threads.tech.dto.response.aftersales;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
public class AfterSalesRequestResponse {

    private Long id;

    private String requestCode;

    private String type;

    private String orderCode;

    private Long orderItemId;

    private String productName;

    private Integer quantity;

    private String reasonCode;

    private String description;

    private String status;

    private LocalDateTime createdAt;

    private List<String> imageUrls;
}