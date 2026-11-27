# Biên bản bàn giao: Quản lý đơn hàng Admin

## Phạm vi

- Tải danh sách đơn có phân trang, tìm kiếm theo mã đơn/tên/email/số điện thoại khách hàng và lọc theo trạng thái.
- Xem đầy đủ chi tiết đơn hàng, thông tin giao nhận, thanh toán và các sản phẩm đã đặt.
- Cập nhật trạng thái theo luồng hợp lệ. Mỗi lần thay đổi được ghi vào lịch sử trạng thái cùng Admin thực hiện và ghi chú.

## Xác thực

Gửi JWT của tài khoản có role `ADMIN` trong header `Authorization: Bearer <accessToken>`. Các API `/api/admin/**` yêu cầu quyền Admin; chưa đăng nhập trả `401`, tài khoản không có role Admin trả `403`.

## API

| Phương thức | Đường dẫn | Mục đích |
|---|---|---|
| GET | `/api/admin/orders` | Tải danh sách, tìm kiếm, lọc và phân trang |
| GET | `/api/admin/orders/{orderCode}` | Xem chi tiết đơn |
| PATCH | `/api/admin/orders/{orderCode}/status` | Cập nhật trạng thái |

### Danh sách đơn

Ví dụ:

```http
GET /api/admin/orders?page=0&size=10&sortBy=createdAt&sortDirection=desc&search=ORD-100&status=PENDING
```

- `page` bắt đầu từ `0`, mặc định `0`.
- `size` mặc định `10`, giới hạn từ `1` đến `100`.
- `search` và `status` là tùy chọn.
- `status`: `PENDING_PAYMENT`, `PENDING`, `CONFIRMED`, `SHIPPING`, `DELIVERED`, `CANCELLED`.
- `sortBy`: `createdAt`, `updatedAt`, `totalAmount`, `orderCode`, `id`; `sortDirection`: `asc` hoặc `desc`.

Response dùng envelope `{ "success", "message", "data" }`; `data` là `PageResponse`:

```json
{
  "content": [
    {
      "id": 100,
      "orderCode": "ORD-100",
      "createdAt": "2026-11-27T10:00:00",
      "status": "PENDING",
      "paymentMethod": "COD",
      "paymentStatus": "UNPAID",
      "customerName": "Nguyễn Văn A",
      "customerEmail": "customer@example.com",
      "customerPhone": "0900000000",
      "totalAmount": 1250000
    }
  ],
  "pageNumber": 0,
  "pageSize": 10,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

### Chi tiết đơn

`GET /api/admin/orders/ORD-100` trả `data` theo cấu trúc `OrderResponse`, gồm `items`, thông tin khách hàng và địa chỉ giao hàng, phương thức/trạng thái thanh toán, các khoản tiền, ghi chú khách hàng và trạng thái đơn. Mỗi sản phẩm có tên, SKU, tùy chọn, ảnh, đơn giá, số lượng và thành tiền.

### Cập nhật trạng thái

```http
PATCH /api/admin/orders/ORD-100/status
Content-Type: application/json
```

```json
{
  "status": "CONFIRMED",
  "note": "Đã kiểm tra tồn kho"
}
```

`note` tùy chọn khi cập nhật thông thường và tối đa 1000 ký tự. Khi hủy đơn, `note` là bắt buộc và được lưu làm lý do hủy. Có thể cập nhật theo luồng:

| Trạng thái hiện tại | Trạng thái tiếp theo |
|---|---|
| `PENDING_PAYMENT` | `CANCELLED` |
| `PENDING` | `CONFIRMED`, `CANCELLED` |
| `CONFIRMED` | `SHIPPING`, `CANCELLED` |
| `SHIPPING` | `DELIVERED` |
| `DELIVERED`, `CANCELLED` | Không chuyển tiếp |

Đơn `PENDING_PAYMENT` chưa thể xác nhận cho đến khi cổng thanh toán chuyển đơn sang `PENDING`. Khi Admin chuyển đơn COD từ `SHIPPING` sang `DELIVERED`, backend đồng thời đặt `paymentStatus` thành `PAID` và ghi nhận thời điểm nhận hàng; với đơn thanh toán online, chỉ cho phép chuyển sang `DELIVERED` khi `paymentStatus` đã là `PAID`. Hủy đơn sẽ giải phóng tồn kho đúng một lần và vô hiệu hóa giao dịch thanh toán đang chờ; nếu đơn đã thanh toán, `paymentStatus` chuyển sang `REFUND_PENDING` để xử lý hoàn tiền. Cập nhật cùng trạng thái là idempotent và không tạo lịch sử mới. Cập nhật không hợp lệ trả `409`; đơn không tồn tại trả `404`; tham số/payload không hợp lệ trả `400`.

## Tích hợp giao diện gợi ý

Nạp danh sách khi mở trang và sau khi thay đổi trang, bộ lọc hoặc từ khóa; dùng `data.content` cùng `pageNumber`, `pageSize`, `totalElements`, `totalPages`, `last` để dựng phân trang. Mở chi tiết bằng `orderCode`. Sau khi PATCH thành công, thay dữ liệu bằng `data` trả về hoặc tải lại danh sách và chi tiết. Chỉ hiển thị lựa chọn trạng thái được phép từ trạng thái hiện tại; khi hủy, yêu cầu Admin nhập lý do.
