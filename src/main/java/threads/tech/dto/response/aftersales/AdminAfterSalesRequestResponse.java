package threads.tech.dto.response.aftersales;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminAfterSalesRequestResponse {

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

    private String customerName;
    private String customerEmail;
    private String customerPhone;

    private List<String> imageUrls;

    private String rejectReason;
    private String adminNote;

    private String approvedByName;
    private LocalDateTime approvedAt;

    private LocalDateTime createdAt;
}