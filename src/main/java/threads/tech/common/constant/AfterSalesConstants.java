package threads.tech.common.constant;

public final class AfterSalesConstants {

    private AfterSalesConstants() {
    }

    public enum Type {
        RETURN,
        EXCHANGE,
        WARRANTY
    }

    public enum RequestStatus {
        PENDING,
        APPROVED,
        REJECTED,
        WAITING_RETURN,
        RECEIVED,
        INSPECTING,

        WAITING_REFUND_INFO,
        WAITING_REFUND_APPROVAL,
        REFUND_REJECTED,

        WAITING_EXCHANGE,

        COMPLETED,
        CANCELLED
    }

    public enum RefundStatus {
        PENDING,
        PROCESSING,
        SUCCESS,
        FAILED
    }

    public enum RefundMethod {
        VNPAY,
        MOMO,
        BANK_TRANSFER
    }

    public enum ReasonCode {
        DEFECTIVE,
        WRONG_ITEM,
        DAMAGED_IN_SHIPPING,
        NOT_AS_DESCRIBED
    }

    public enum AttachmentFileType {
        IMAGE,
        VIDEO,
        DOCUMENT
    }

    public enum AttachmentPurpose {
        CUSTOMER_EVIDENCE,
        PACKAGE_BEFORE_SHIPPING,
        RECEIVED_PACKAGE,
        PRODUCT_INSPECTION,
        REFUND_RECEIPT,
        REFUND_FAILURE_PROOF
    }
}

