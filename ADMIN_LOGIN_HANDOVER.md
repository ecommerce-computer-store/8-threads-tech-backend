# Biên bản bàn giao: Đăng nhập Admin

## Luồng đăng nhập

- Endpoint: `POST /api/auth/admin/login`
- Không yêu cầu token ở request đăng nhập.
- Chỉ tài khoản đang `ACTIVE` và được gán role `ADMIN` mới nhận access token.
- Tài khoản không tồn tại hoặc mật khẩu sai trả HTTP `401`; tài khoản không có role admin trả HTTP `403`.
- Endpoint đăng nhập thường `POST /api/auth/login` vẫn hoạt động và cũng trả role trong response.

## Request mẫu

```http
POST /api/auth/admin/login
Content-Type: application/json
```

```json
{
  "email": "admin@example.com",
  "password": "••••••••"
}
```

## Response thành công

HTTP `200`:

```json
{
  "success": true,
  "message": "Đăng nhập quản trị thành công",
  "data": {
    "accessToken": "<JWT>",
    "tokenType": "Bearer",
    "expiresAt": "2026-11-27T15:00:00",
    "roles": ["ADMIN"],
    "user": {
      "id": 42,
      "fullName": "Admin",
      "email": "admin@example.com",
      "roles": ["ADMIN"],
      "phone": null,
      "status": "ACTIVE",
      "createdAt": "2026-11-01T10:00:00"
    }
  }
}
```

Frontend lưu `data.accessToken` theo chính sách lưu token hiện tại và đính kèm `Authorization: Bearer <JWT>` cho API cần đăng nhập. `roles` được trả ở cả `data.roles` và `data.user.roles` để hỗ trợ cách frontend đang đọc user. Dùng một trong hai danh sách và kiểm tra `includes("ADMIN")`; quyền truy cập thật vẫn được backend kiểm tra. `/api/users/me` cũng trả `data.roles`. Không chuyển sang khu vực quản trị nếu thiếu role `ADMIN`.

## Response lỗi

- `401`: `{"success":false,"message":"Email hoặc mật khẩu không chính xác"}`
- `403`: `{"success":false,"message":"Tài khoản không có quyền quản trị"}`
- Tài khoản `PENDING`: `403`, yêu cầu xác minh email trước khi đăng nhập.
- Request thiếu email/mật khẩu hoặc email sai định dạng: `400`, `data` có lỗi theo field.

## Cấu hình tài khoản Admin

Không có API tự đăng ký hoặc tự nâng quyền Admin. Tài khoản quản trị cần được tạo/cấp role `ADMIN` bởi quy trình quản trị dữ liệu tin cậy; role phải lưu trong `roles.code` và được liên kết với tài khoản qua `user_roles`. Không gửi mật khẩu mặc định trong frontend hoặc mã nguồn.
