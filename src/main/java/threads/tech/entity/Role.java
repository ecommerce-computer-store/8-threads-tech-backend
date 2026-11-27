package threads.tech.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.*;
import threads.tech.common.persistence.CreatedAtEntity;

@Entity
@Table(name = "roles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Role extends CreatedAtEntity {

    @Column(nullable = false, unique = true, length = 30)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    /** Quy ước DB: role_id = 1 là CUSTOMER, role_id = 2 là ADMIN. */
    public String resolveRoleCode() {
        if (Long.valueOf(2L).equals(getId())) {
            return "ADMIN";
        }
        if (Long.valueOf(1L).equals(getId())) {
            return "CUSTOMER";
        }
        return code;
    }
}
