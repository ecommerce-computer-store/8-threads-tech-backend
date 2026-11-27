# Biên bản bàn giao: Quản lý khuyến mãi

## Phạm vi

Backend cung cấp CRUD quản trị cho các bản ghi `coupons` hiện có: danh sách có phân trang/tìm kiếm/lọc, xem chi tiết, tạo, cập nhật và xóa khuyến mãi. API không thay đổi hoặc áp dụng mã vào giỏ hàng/đơn hàng; đây là chức năng quản lý dữ liệu khuyến mãi.

## Xác thực

Tất cả endpoint dưới đây yêu cầu JWT của tài khoản có role `ADMIN`:

```http
Authorization: Bearer <accessToken>
```

Chưa đăng nhập nhận `401`; không có role Admin nhận `403`.

## Endpoint

| Phương thức | Đường dẫn | Mục đích |
|---|---|---|
| GET | `/api/admin/coupons` | Danh sách, tìm kiếm, lọc trạng thái và phân trang |
| GET | `/api/admin/coupons/{id}` | Chi tiết khuyến mãi |
| POST | `/api/admin/coupons` | Tạo khuyến mãi |
| PUT | `/api/admin/coupons/{id}` | Cập nhật toàn bộ thông tin có thể chỉnh sửa |
| DELETE | `/api/admin/coupons/{id}` | Xóa khuyến mãi chưa có lịch sử sử dụng |

## Danh sách và phân trang

Ví dụ:

```http
GET /api/admin/coupons?page=0&size=10&sortBy=createdAt&sortDirection=desc&search=summer&status=ACTIVE
```

- `page`: bắt đầu từ `0`, mặc định `0`.
- `size`: mặc định `10`, cho phép `1..100`.
- `search`: tùy chọn, tìm không phân biệt hoa/thường trong `code`, `name`, `description`.
- `status`: tùy chọn, `ACTIVE` hoặc `INACTIVE`.
- `sortBy`: mặc định `createdAt`; hỗ trợ `code`, `name`, `discountType`, `discountValue`, `startsAt`, `expiresAt`, `status`, `usageCount`, `createdAt`, `updatedAt`.
- `sortDirection`: `asc` hoặc `desc`, mặc định `desc`.

Response thành công dùng envelope `{ "success", "message", "data" }`; `data` có cấu trúc:

```json
{
  "content": [
    {
      "id": 12,
      "code": "SUMMER10",
      "name": "Ưu đãi mùa hè",
      "description": "Giảm giá đơn hàng mùa hè",
      "discountType": "PERCENTAGE",
      "discountValue": 10.00,
      "minOrderValue": 500000.00,
      "maxDiscountAmount": 100000.00,
      "usageLimit": 200,
      "usageCount": 35,
      "remainingUsage": 165,
      "perUserUsageLimit": 1,
      "startsAt": "2026-06-01T00:00:00",
      "expiresAt": "2026-07-01T23:59:59",
      "status": "ACTIVE",
      "createdAt": "2026-05-20T09:30:00",
      "updatedAt": "2026-05-20T09:30:00"
    }
  ],
  "pageNumber": 0,
  "pageSize": 10,
  "totalElements": 1,
  "totalPages": 1,
  "last": true
}
```

Khi `usageLimit` là `null` (không giới hạn), `remainingUsage` cũng là `null`. Thời gian dùng định dạng ISO-8601 local date-time, không có múi giờ; phía UI nên gửi/hiển thị cùng múi giờ nghiệp vụ của ứng dụng.

## Tạo và cập nhật

`POST /api/admin/coupons` và `PUT /api/admin/coupons/{id}` nhận cùng payload. `PUT` thay thế toàn bộ các trường được quản lý; `id`, `usageCount`, `createdAt`, `updatedAt` do backend quản lý, không gửi:

```json
{
  "code": "SUMMER10",
  "name": "Ưu đãi mùa hè",
  "description": "Giảm giá đơn hàng mùa hè",
  "discountType": "PERCENTAGE",
  "discountValue": 10,
  "minOrderValue": 500000,
  "maxDiscountAmount": 100000,
  "usageLimit": 200,
  "perUserUsageLimit": 1,
  "startsAt": "2026-06-01T00:00:00",
  "expiresAt": "2026-07-01T23:59:59",
  "status": "ACTIVE"
}
```

Quy tắc dữ liệu:

- `code`: bắt buộc, tối đa 50 ký tự; backend trim và chuẩn hóa thành chữ hoa. Mã phải duy nhất.
- `name`: bắt buộc, tối đa 150 ký tự. `description` tùy chọn, tối đa 500 ký tự.
- `discountType`: `PERCENTAGE` hoặc `FIXED`. `discountValue` phải lớn hơn 0; loại `PERCENTAGE` tối đa 100. Giá trị `FIXED` được tính theo đơn vị tiền tệ của hệ thống.
- `minOrderValue`: bắt buộc, lớn hơn hoặc bằng 0. `maxDiscountAmount`: tùy chọn, lớn hơn 0.
- `usageLimit`: tùy chọn; `null` nghĩa là không giới hạn, nếu có phải từ 1 trở lên và khi sửa không được thấp hơn số đã dùng.
- `perUserUsageLimit`: bắt buộc, từ 1 trở lên.
- `startsAt`, `expiresAt`: bắt buộc, `startsAt` phải trước `expiresAt`.
- `status`: `ACTIVE` hoặc `INACTIVE`.

Tạo mới trả HTTP `201`; cập nhật trả `200`. Hai response trả `data` là một `CouponResponse` với các trường tương tự phần tử trong danh sách. `usageCount` khởi tạo bằng `0`; cập nhật không cho client ghi đè số này.

## Xem chi tiết và xóa

- `GET /api/admin/coupons/{id}` trả HTTP `200`, `data` là `CouponResponse`; không tìm thấy trả `404`.
- `DELETE /api/admin/coupons/{id}` trả HTTP `200` và `data: null`. Khuyến mãi đã có lịch sử trong `coupon_usages` không thể xóa, trả `409`; có thể đổi `status` thành `INACTIVE` thay vì xóa.
- Xóa ID không tồn tại trả `404`.

## Lỗi và gợi ý tích hợp

Các response lỗi dùng envelope `{ "success": false, "message": "...", "data": ... }`. Mã trùng hoặc dữ liệu đang được sử dụng trả `409`; dữ liệu/paging/filter không hợp lệ trả `400`; không tìm thấy trả `404`; lỗi xác thực theo `401`/`403`. Lỗi validation DTO có thể trả `data` là map tên trường sang thông báo.

UI nạp lại danh sách sau khi tạo/sửa/xóa thành công; dùng `content` cùng `pageNumber`, `pageSize`, `totalElements`, `totalPages`, `last` để dựng phân trang. Khi chỉnh sửa, tải `GET /{id}` và giữ nguyên `usageCount` chỉ đọc. Với khuyến mãi đã được sử dụng, ẩn/khóa thao tác xóa và hướng dẫn chuyển sang `INACTIVE`.
