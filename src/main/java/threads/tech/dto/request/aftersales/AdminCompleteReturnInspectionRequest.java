package threads.tech.dto.request.aftersales;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminCompleteReturnInspectionRequest {

    @NotBlank(message = "Vui lòng nhập kết luận kiểm tra")
    private String inspectionNote;

    @NotNull(message = "Vui lòng nhập số lượng được chấp nhận")
    @Positive(message = "Số lượng được chấp nhận phải lớn hơn 0")
    private Integer acceptedQuantity;

    private Long targetVariantId;

}