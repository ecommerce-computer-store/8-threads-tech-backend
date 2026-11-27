package threads.tech.dto.request.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateOrderStatusRequest {

    @NotBlank(message = "Trạng thái đơn hàng không được để trống")
    @Size(max = 30, message = "Trạng thái đơn hàng tối đa 30 ký tự")
    private String status;

    @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
    private String note;
}
