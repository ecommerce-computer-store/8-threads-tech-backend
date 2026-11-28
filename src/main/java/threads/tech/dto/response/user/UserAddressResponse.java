package threads.tech.dto.response.user;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserAddressResponse {
    private Long id;
    private String receiverName;
    private String addressType;
    private String receiverPhone;
    private String province;
    private String district;
    private String ward;
    private String addressLine;
    private String fullAddress;
    private Boolean isDefault;
    private String provinceCode;
    private String wardCode;
}