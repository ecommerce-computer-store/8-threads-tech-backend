package threads.tech.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Tỉnh/thành sau sáp nhập (34 đơn vị). Dữ liệu chỉ đọc, nạp bằng SQL. */
@Entity
@Table(name = "provinces")
@Getter
@NoArgsConstructor
public class Province {

    @Id
    @Column(length = 2)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;
}