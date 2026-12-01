package threads.tech.dto.request.aftersales;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminRejectReturnRequest {

    @NotBlank(message = "Vui lòng nhập lý do từ chối")
    private String rejectReason;
}