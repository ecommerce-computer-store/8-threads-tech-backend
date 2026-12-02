package threads.tech.dto.request.aftersales;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminCompleteExchangeRequest {

    @NotBlank(message = "Vui lòng nhập mã vận đơn giao sản phẩm mới")
    @Size(max = 100, message = "Mã vận đơn tối đa 100 ký tự")
    private String outboundTrackingCode;
}