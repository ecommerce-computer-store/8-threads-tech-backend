
package threads.tech.entity;

import jakarta.persistence.*;
import lombok.*;
import threads.tech.common.persistence.CreatedAtEntity;

@Entity
@Table(name = "after_sales_attachments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AfterSalesAttachment extends CreatedAtEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id", nullable = false)
    private AfterSalesRequest request;

    @Column(nullable = false, length = 1000)
    private String url;

    @Column(name = "public_id", length = 255)
    private String publicId;

    // IMAGE | VIDEO | DOCUMENT
    @Column(name = "file_type", length = 20)
    private String fileType;

    // CUSTOMER_EVIDENCE | PACKAGE_BEFORE_SHIPPING
    // RECEIVED_PACKAGE | PRODUCT_INSPECTION
    // REFUND_RECEIPT | REFUND_FAILURE_PROOF
    @Column(name = "purpose", length = 40)
    private String purpose;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "uploaded_by")
    private User uploadedBy;
}
