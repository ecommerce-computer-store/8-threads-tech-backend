# Báo cáo Unit Test Backend

## 1. Mục tiêu và phạm vi

Báo cáo chọn **20 unit test trọng điểm trên 7 mảng backend**, không chỉ coupon. Danh sách lấy từ test JUnit 5 trong repo, sử dụng Mockito để cô lập repository/gateway/service phụ thuộc; không gọi MariaDB hay dịch vụ ngoài thật. Kỹ thuật gồm phân hoạch lớp tương đương (EP), phân tích giá trị biên (BVA), kiểm thử chuyển trạng thái và tính idempotent.

## 2. Tổng quan thực thi

| Hạng mục | Kết quả |
|---|---|
| Test case trọng điểm trong báo cáo | 20 |
| Test class được chạy | 8 |
| Tổng test thực thi trong 8 class | 50/50 thành công |
| Mảng nghiệp vụ | Authentication, Coupon, Product image, Order, Payment callback, Payment expiry scheduler, Dashboard |
| Build | Thành công |

Các test class đã chạy: `AuthServiceLockedTest` (2), `AuthServiceAdminLoginTest` (5), `AdminCouponBoundaryTest` (14), `ProductImageUploadServiceTest` (5), `AdminOrderManagementTest` (5), `PaymentServiceIpnTest` (13), `OrderServiceExpireTest` (4), `AdminDashboardServiceTest` (2).

## 3. Danh sách 20 test case chính

| ID | Mảng / Kỹ thuật | Unit test trong source | Kịch bản chính | Kết quả mong đợi / xác nhận |
|---|---|---|---|---|
| UT_AUTH_001 | Auth / EP, Security | `AuthServiceLockedTest.biKhoa_dungMatKhau_traVeLyDo` | Tài khoản LOCKED, mật khẩu đúng | Báo tài khoản khóa kèm lý do; không gọi authentication manager |
| UT_AUTH_002 | Auth / EP, Security | `AuthServiceLockedTest.biKhoa_saiMatKhau_khongLoLyDo` | Tài khoản LOCKED, mật khẩu sai | Báo sai thông tin đăng nhập, không tiết lộ lý do khóa |
| UT_AUTH_003 | Auth / Security | `AuthServiceAdminLoginTest.adminLoginRejectsCustomerWithoutCreatingSession` | Customer gọi luồng đăng nhập Admin | Từ chối; không tạo session, không phát JWT |
| UT_COUPON_001 | Coupon / BVA | `AdminCouponBoundaryTest.percentageDiscountAtMaximum100IsAccepted` | Giảm phần trăm đúng ngưỡng `100` | Chấp nhận tạo coupon |
| UT_COUPON_002 | Coupon / BVA | `AdminCouponBoundaryTest.percentageDiscountAboveMaximum100IsRejected` | Giá trị `100.01` vượt ngưỡng giảm phần trăm | Ném `BusinessException`; không lưu |
| UT_COUPON_003 | Coupon / EP | `AdminCouponBoundaryTest.fixedDiscountAbove100BelongsToAcceptedFixedDiscountClass` | Mức giảm FIXED `100.01` | Chấp nhận; khác lớp với giảm theo phần trăm |
| UT_COUPON_004 | Coupon / BVA | `AdminCouponBoundaryTest.usageLimitBelowCurrentUsageIsRejectedAtBoundary` | `usageLimit=2`, `usageCount=3` | Ném `BusinessException`; không cập nhật |
| UT_PRODUCT_001 | Product image / Positive | `ProductImageUploadServiceTest.uploadReturnsSecureUrlAndPublicId` | Upload ảnh JPEG hợp lệ qua service mock | Trả URL bảo mật và public ID; gọi đúng folder và giới hạn dung lượng |
| UT_PRODUCT_002 | Product image / Negative | `ProductImageUploadServiceTest.uploadPropagatesCloudinaryServiceException` | Dịch vụ upload ném lỗi | Lỗi được truyền ra; không tạo kết quả thành công giả |
| UT_ORDER_001 | Order / State Transition | `AdminOrderManagementTest.adminCanConfirmPendingOrderAndHistoryIsRecorded` | Admin xác nhận đơn PENDING | Đơn sang CONFIRMED và ghi lịch sử trạng thái |
| UT_ORDER_002 | Order / State Transition | `AdminOrderManagementTest.adminCannotSkipOrderWorkflowStates` | Yêu cầu nhảy thẳng PENDING → DELIVERED | Từ chối; giữ nguyên trạng thái và không ghi lịch sử |
| UT_ORDER_003 | Order / Decision Table | `AdminOrderManagementTest.deliveringCodOrderMarksItPaid` | Đơn COD chuyển từ SHIPPING sang DELIVERED | Đơn DELIVERED, payment PAID, có thời điểm nhận hàng |
| UT_PAYMENT_001 | Payment / State Transition | `PaymentServiceIpnTest.thanhToanThanhCongThiDonChuyenSangChoXacNhan` | Callback thanh toán đúng số tiền/chữ ký cho đơn chờ thanh toán | Payment PAID, đơn PENDING, ghi history và phát event email |
| UT_PAYMENT_002 | Payment / Idempotency | `PaymentServiceIpnTest.ipnGuiLapThiKhongXuLyLan2` | Gateway gửi callback thành công lặp lại | Lần hai ALREADY_PROCESSED; không ghi history/gửi email lặp |
| UT_PAYMENT_003 | Payment / EP | `PaymentServiceIpnTest.saiSoTienThiTuChoiVaKhongDoiTrangThai` | Số tiền callback khác số tiền payment | AMOUNT_MISMATCH; không đổi trạng thái payment/order |
| UT_PAYMENT_004 | Payment / State Transition | `PaymentServiceIpnTest.ipnThanhToanThanhCongNhungPaymentDaHetHanThiCanHoanTien` | Callback thành công đến cho payment đã EXPIRED | Đánh dấu REFUND_REQUIRED; không khôi phục đơn, không phát email thanh toán |
| UT_EXPIRY_001 | Scheduler / State Transition | `OrderServiceExpireTest.donQuaHanThiHuyVaHoanKho` | Đơn online quá hạn, tồn kho đã bị giữ | Hủy đơn và hoàn lại số lượng tồn kho; đóng payment pending |
| UT_EXPIRY_002 | Scheduler / Idempotency | `OrderServiceExpireTest.chayHaiLanThiChiHoanKhoMotLan` | Job hết hạn chạy lặp cho cùng đơn | Chỉ hoàn kho một lần |
| UT_DASHBOARD_001 | Dashboard / EP | `AdminDashboardServiceTest.getDashboard_tinhChiSoVaDienNgayTrong` | Kỳ hiện tại có doanh thu; kỳ trước không có đơn; ngày thiếu dữ liệu | Chỉ số/tỷ lệ và chuỗi ngày được tính đúng; dữ liệu trống được điền 0 |
| UT_DASHBOARD_002 | Dashboard / BVA | `AdminDashboardServiceTest.getDashboard_soNgayKhongHopLe_baoLoi` | Số ngày `0` hoặc `91` ngoài miền hợp lệ | Ném `BusinessException` |

## 4. Các file test liên quan

- Auth: `src/test/java/threads/tech/service/auth/AuthServiceLockedTest.java`, `AuthServiceAdminLoginTest.java`
- Coupon: `src/test/java/threads/tech/service/coupon/AdminCouponBoundaryTest.java`
- Product image: `src/test/java/threads/tech/service/product/ProductImageUploadServiceTest.java`
- Order: `src/test/java/threads/tech/service/AdminOrderManagementTest.java`
- Payment callback: `src/test/java/threads/tech/service/payment/PaymentServiceIpnTest.java`
- Scheduler: `src/test/java/threads/tech/service/OrderServiceExpireTest.java`
- Dashboard: `src/test/java/threads/tech/service/admin/AdminDashboardServiceTest.java`

## 5. Ghi chú kết quả

- Khi chạy các test đa mảng, hai test callback thanh toán muộn ban đầu thất bại: callback thành công cho payment EXPIRED hoặc đơn quá deadline bị đánh dấu PAID. Đã sửa `PaymentService` để payment hết hạn/ngoài cửa sổ thanh toán chuyển sang `REFUND_REQUIRED`, không khôi phục đơn; sau đó toàn bộ 13 test `PaymentServiceIpnTest` thành công.
- `OrderServiceExpireTest` ban đầu thiếu mock `CouponService` sau khi dependency được thêm vào `OrderService`, gây NullPointerException. Đã thêm mock để test hết hạn đơn bao phủ cả luồng hoàn coupon và hoàn kho; cả 4 test chạy thành công.
- Các unit test không thay thế integration test cho HTTP status, transaction thực với database, cấu hình bảo mật toàn ứng dụng hoặc concurrency thực tế.
