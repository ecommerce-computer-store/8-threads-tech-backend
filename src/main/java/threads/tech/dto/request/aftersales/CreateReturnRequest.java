package threads.tech.dto.request.aftersales;

import lombok.Getter;
import lombok.Setter;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Getter
@Setter
public class CreateReturnRequest {

    private String orderCode;

    private Long orderItemId;

    private Integer quantity;

    private String reasonCode;

    private String description;

    private List<MultipartFile> images;
}