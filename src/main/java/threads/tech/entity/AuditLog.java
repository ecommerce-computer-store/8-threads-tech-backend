package threads.tech.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.*;
import threads.tech.common.persistence.CreatedAtEntity;

@Entity
@Table(name = "audit_logs")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog extends CreatedAtEntity {

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "actor_email", length = 190)
    private String actorEmail;

    @Column(name = "actor_name", length = 150)
    private String actorName;

    @Column(nullable = false, length = 50)
    private String module;

    @Column(nullable = false, length = 100)
    private String action;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private boolean suspicious;

    @Column(length = 500)
    private String details;

    @Column(name = "ai_explanation", columnDefinition = "TEXT")
    private String aiExplanation;
}
