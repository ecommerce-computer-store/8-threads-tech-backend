# Bàn giao tích hợp chatbot cho Frontend

## API

- Method: `POST`
- Path: `/api/chat`
- Content-Type: `application/json`
- Không streaming; kết quả trả về một lần.

Request:

```json
{
  "message": "Tôi muốn tìm laptop gaming"
}
```

Response thành công:

```json
{
  "reply": "..."
}
```

Frontend hiển thị trường `reply` dưới dạng tin nhắn từ trợ lý.

## Validation và lỗi

- `message` bắt buộc, không được rỗng hoặc chỉ có khoảng trắng.
- Tối đa 500 ký tự.
- Request sai định dạng hoặc không hợp lệ trả HTTP `400`.
- Nếu dịch vụ AI lỗi, API trả thông báo thân thiện trong `reply`; không hiển thị stack trace.

## Guest và người dùng đăng nhập

- Guest được gọi API, không cần đăng nhập.
- Người đăng nhập gửi JWT như các API khác: `Authorization: Bearer <token>` hoặc cookie `access_token`.
- Backend tự xác định người dùng từ JWT; **không gửi `userId` hay `conversationId` trong request**.
- Hội thoại guest được gắn với HTTP session của server. Khi gọi khác origin, frontend cần gửi cookie (`credentials: "include"`) để giữ session giữa các lượt chat.
- CORS hiện cho phép `http://localhost:5173`; `CorsConfig` cũng cho phép `http://127.0.0.1:5173`. Domain triển khai frontend cần được bổ sung vào cấu hình CORS backend. Hai cấu hình CORS hiện tại không hoàn toàn đồng nhất.
- Đơn hàng chỉ tra được khi khách đăng nhập; chỉ có tra cứu theo mã đơn. Không có API riêng cho danh sách đơn gần đây.

Ví dụ:

```javascript
const response = await fetch(`${API_BASE_URL}/api/chat`, {
  method: "POST",
  headers: {
    "Content-Type": "application/json",
    // Chỉ thêm nếu ứng dụng đang dùng JWT dạng Bearer:
    // "Authorization": `Bearer ${accessToken}`,
  },
  credentials: "include",
  body: JSON.stringify({ message }),
});

if (!response.ok) {
  // Ví dụ: hiển thị lỗi validation khi HTTP 400.
  throw new Error(`Chat API failed: ${response.status}`);
}

const { reply } = await response.json();
```

## Nội dung và hiển thị

- Chatbot trả lời tiếng Việt; thông tin sản phẩm dựa trên dữ liệu cửa hàng. Link sản phẩm trong câu trả lời có dạng `/products/{id}`.
- Trạng thái đơn hàng được hỏi qua hội thoại bằng mã đơn; guest sẽ được hướng dẫn đăng nhập.
- Backend che email, số điện thoại và chuỗi số tài khoản nhận diện được trước khi gửi tin nhắn tới AI. Frontend vẫn nên tránh yêu cầu hoặc gửi thông tin nhạy cảm.
- API hiện trả văn bản trong `reply`, không trả danh sách sản phẩm/đơn hàng có cấu trúc riêng. Frontend không cần truyền lịch sử chat hoặc mã hội thoại; gửi từng tin nhắn mới lên cùng endpoint.
