package threads.tech.service.payment;

public final class PaymentMethods {

    public static final String COD = "COD";
    public static final String VNPAY = "VNPAY";
    public static final String MOMO = "MOMO";

    private PaymentMethods() {
    }

    /** Thanh toán qua cổng online: phải chờ cổng báo kết quả trước khi xử lý đơn. */
    public static boolean isOnline(String method) {
        return VNPAY.equals(method) || MOMO.equals(method);
    }

    public static boolean isKnown(String method) {
        return COD.equals(method) || isOnline(method);
    }
}