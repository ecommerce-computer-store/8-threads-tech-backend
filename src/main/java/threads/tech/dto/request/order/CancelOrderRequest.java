package threads.tech.dto.request.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CancelOrderRequest {

    @NotBlank(message = "Vui lòng chọn lý do hủy đơn")
    @Size(max = 1000, message = "Lý do hủy tối đa 1000 ký tự")
    private String reason;
}
