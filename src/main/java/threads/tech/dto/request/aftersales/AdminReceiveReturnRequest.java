package threads.tech.dto.request.aftersales;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminReceiveReturnRequest {

    private String returnTrackingCode;

    private String adminNote;
}