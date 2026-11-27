# Biên bản bàn giao: Quản lý sản phẩm Admin

## Phạm vi bàn giao

- API quản trị sản phẩm tại `/api/admin/products`: xem danh sách có phân trang, tìm kiếm, lọc trạng thái/danh mục/tồn kho, xem chi tiết, tạo, cập nhật và xóa.
- API tùy chọn danh mục và thương hiệu đang hoạt động để frontend nạp các trường chọn trong biểu mẫu.
- Danh sách trả về số liệu tổng quan, ảnh đại diện, số phiên bản/ảnh, giá thấp nhất và tổng tồn kho đang hoạt động.
- Dữ liệu chi tiết gồm thông tin sản phẩm, `specifications`, các phiên bản và ảnh. Ảnh có thể gắn với phiên bản bằng `variantId` hoặc `variantSku`.
- Các thao tác ghi trên API sản phẩm hiện hữu (`POST`, `POST /bulk`, `PUT`, `DELETE` `/api/products`) cũng yêu cầu quyền ADMIN. Các API đọc công khai không đổi.

## Xác thực

Gửi JWT của tài khoản ADMIN trong header `Authorization: Bearer <token>`. Các API `/api/admin/**` và thao tác ghi trên `/api/products/**` không cho phép khách chưa đăng nhập hoặc tài khoản thường.

## API cho frontend

| Phương thức | Đường dẫn | Mục đích |
|---|---|---|
| GET | `/api/admin/products` | Danh sách, tìm kiếm, lọc, phân trang và thống kê |
| GET | `/api/admin/products/options` | Danh mục và thương hiệu đang hoạt động |
| GET | `/api/admin/products/{id}` | Chi tiết sản phẩm phục vụ biểu mẫu sửa |
| POST | `/api/admin/products` | Tạo sản phẩm kèm phiên bản và ảnh |
| PUT | `/api/admin/products/{id}` | Cập nhật thông tin, đồng bộ phiên bản/ảnh |
| DELETE | `/api/admin/products/{id}` | Xóa sản phẩm |

Ví dụ truy vấn danh sách:

```http
GET /api/admin/products?page=0&size=8&sortBy=createdAt&sortDirection=desc&search=thread&categoryId=3&status=ACTIVE&stockStatus=OUT_OF_STOCK
```

Tham số `status`: `ACTIVE`, `INACTIVE`. `stockStatus`: `IN_STOCK`, `LOW_STOCK`, `OUT_OF_STOCK`; sắp hết được tính khi tổng tồn kho phiên bản ACTIVE từ 1 đến 5. `sortBy` hỗ trợ `createdAt`, `updatedAt`, `name`, `id`; `size` tối đa 100. Các filter có thể bỏ qua nếu không cần.

## Dữ liệu mẫu gửi lên

```json
{
  "categoryId": 3,
  "brandId": 1,
  "name": "THREAD Magnetic Switch",
  "slug": "thread-magnetic-switch",
  "shortDescription": "Switch bàn phím magnetic",
  "description": "Switch magnetic dành cho bàn phím cơ.",
  "specifications": {
    "layout": "Full-size",
    "connection": "USB-C",
    "switchType": "Magnetic"
  },
  "status": "ACTIVE",
  "variants": [
    {
      "sku": "THREAD-MAG-BLACK",
      "name": "Đen / Linear Red",
      "attributes": {
        "color": "Đen",
        "colorHex": "#1c1c1c",
        "switch": "Linear Red"
      },
      "price": 175000,
      "compareAtPrice": 201250,
      "stockQuantity": 12,
      "status": "ACTIVE"
    }
  ],
  "images": [
    {
      "imageUrl": "https://cdn.example.com/products/thread-magnetic-switch.webp",
      "publicId": "products/thread-magnetic-switch",
      "isPrimary": true,
      "sortOrder": 0,
      "variantSku": "THREAD-MAG-BLACK"
    }
  ]
}
```

Khi cập nhật, gửi `variants` hoặc `images` để thay thế toàn bộ danh sách tương ứng; bỏ hẳn thuộc tính để giữ nguyên danh sách hiện tại. Phiên bản hiện có phải gửi `id`; phiên bản mới không gửi `id`. Ảnh có thể liên kết phiên bản hiện có bằng `variantId` hoặc phiên bản mới bằng `variantSku`. URL ảnh phải được frontend tải lên dịch vụ lưu trữ trước khi gửi API.

## Ví dụ dữ liệu trả về

Danh sách dùng envelope chung `{ "success", "message", "data" }`. `data` có dạng:

```json
{
  "products": {
    "content": [
      {
        "id": 101,
        "name": "THREAD Magnetic Switch",
        "slug": "thread-magnetic-switch",
        "brandId": 1,
        "brandName": "8ThreadsTech",
        "categoryId": 3,
        "categoryName": "Switch bàn phím",
        "imageUrl": "https://cdn.example.com/products/thread-magnetic-switch.webp",
        "status": "ACTIVE",
        "variantCount": 1,
        "imageCount": 1,
        "minPrice": 175000,
        "minCompareAtPrice": 201250,
        "stockQuantity": 12,
        "stockStatus": "IN_STOCK",
        "createdAt": "2026-11-27T10:00:00"
      }
    ],
    "pageNumber": 0,
    "pageSize": 8,
    "totalElements": 1,
    "totalPages": 1,
    "last": true
  },
  "summary": {
    "allProducts": 100,
    "activeProducts": 85,
    "inactiveProducts": 15,
    "inStockProducts": 72,
    "lowStockProducts": 8,
    "outOfStockProducts": 20
  }
}
```

`GET /api/admin/products/{id}`, `POST` và `PUT` trả về `ProductResponse`: ngoài các trường cơ bản còn có `specifications`, `variants` (bao gồm `attributes`, giá, tồn kho, trạng thái) và `images` (id, URL, ảnh chính, thứ tự). `GET /api/admin/products/options` trả `data.categories` và `data.brands`, mỗi phần tử có `id`, `name`, `status`.

## Kiểm tra và lưu ý

- Tạo/cập nhật kiểm tra bắt buộc tên, slug, danh mục; slug và SKU phải duy nhất.
- Cập nhật có gửi `variants`/`images` sẽ đồng bộ danh sách theo payload; xóa sản phẩm/phiên bản đang được dữ liệu đơn hàng tham chiếu có thể bị cơ sở dữ liệu từ chối để bảo toàn lịch sử.
- Trạng thái tồn kho được tính từ tổng `stockQuantity` của các phiên bản `ACTIVE`; ngưỡng sắp hết là 5.
