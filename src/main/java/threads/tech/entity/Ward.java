package threads.tech.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Xã/phường sau sáp nhập. Không còn cấp quận/huyện: xã thuộc thẳng tỉnh. */
@Entity
@Table(name = "wards")
@Getter
@NoArgsConstructor
public class Ward {

    @Id
    @Column(length = 5)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "province_code", nullable = false, length = 2)
    private String provinceCode;
}