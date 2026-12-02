package threads.tech.dto.request.aftersales;

import lombok.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateExchangeRequest {

    private String orderCode;

    private Long orderItemId;

    private Integer quantity;

    // Variant khách muốn đổi sang
    private Long targetVariantId;

    private String reasonCode;

    private String description;

    private List<MultipartFile> images;
}