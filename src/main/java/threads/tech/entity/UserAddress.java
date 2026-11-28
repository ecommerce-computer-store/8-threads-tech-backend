package threads.tech.entity;

import jakarta.persistence.*;
import lombok.*;
import threads.tech.common.persistence.AuditableEntity;

@Entity
@Table(name = "user_addresses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserAddress extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "receiver_name", nullable = false, length = 150)
    private String receiverName;

    @Column(name = "address_type", length = 50)
    private String addressType; // Ví dụ: NHÀ RIÊNG, VĂN PHÒNG,...

    @Column(name = "receiver_phone", nullable = false, length = 20)
    private String receiverPhone;

    @Column(nullable = false, length = 120)
    private String province;

    @Column(length = 120)
    private String district;

    @Column(nullable = false, length = 120)
    private String ward;

    @Column(name = "address_line", nullable = false, length = 255)
    private String addressLine;

    @Column(name = "is_default", nullable = false)
    private Boolean isDefault;

    @Column(name = "province_code", length = 2)
    private String provinceCode;

    @Column(name = "ward_code", length = 5)
    private String wardCode;
}
