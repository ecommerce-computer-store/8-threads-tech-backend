# 8ThreadsTech Backend

<p align="center">
  <a href="https://github.com/ecommerce-computer-store/8-threads-tech-backend">
    <img alt="GitHub stars" src="https://img.shields.io/github/stars/ecommerce-computer-store/8-threads-tech-backend?style=for-the-badge">
  </a>
  <img alt="Java 21" src="https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge">
  <img alt="Spring Boot 4.1.2" src="https://img.shields.io/badge/Spring%20Boot-4.1.2-6DB33F?style=for-the-badge">
  <img alt="Maven" src="https://img.shields.io/badge/Build-Maven-C71A36?style=for-the-badge">
  <img alt="MariaDB" src="https://img.shields.io/badge/Database-MariaDB-003545?style=for-the-badge">
</p>

Backend REST API cho hệ thống thương mại điện tử thiết bị máy tính 8ThreadsTech. Dự án được xây dựng bằng Java và Spring Boot, cung cấp các chức năng cho khách hàng và quản trị viên, đồng thời tích hợp cơ sở dữ liệu, thanh toán, email, lưu trữ ảnh và tìm kiếm sản phẩm.

## Mục lục

- [Chức năng](#chức-năng)
- [Công nghệ](#công-nghệ)
- [Kiến trúc dự án](#kiến-trúc-dự-án)
- [Yêu cầu hệ thống](#yêu-cầu-hệ-thống)
- [Hướng dẫn chạy dự án](#hướng-dẫn-chạy-dự-án)
- [Kiểm thử](#kiểm-thử)
- [API và tài liệu](#api-và-tài-liệu)
- [Cấu hình tích hợp](#cấu-hình-tích-hợp)
- [Bảo mật](#bảo-mật)

## Chức năng

- Đăng ký, đăng nhập, xác thực OTP qua email, đăng nhập Google và phân quyền bằng JWT.
- Quản lý sản phẩm, danh mục, biến thể, tồn kho, ảnh và đánh giá.
- Giỏ hàng, mã giảm giá, đặt hàng, vận chuyển và theo dõi trạng thái đơn hàng.
- Tích hợp thanh toán VNPay và MoMo ở môi trường sandbox.
- Quản lý trả hàng, đổi hàng, hoàn tiền và lịch sử xử lý hậu mãi.
- Chức năng quản trị khách hàng, sản phẩm, đơn hàng, mã giảm giá, thống kê và nhật ký hoạt động.
- Tìm kiếm ngữ nghĩa sản phẩm và trợ lý mua sắm sử dụng Google Gemini.

## Công nghệ

| Thành phần | Công nghệ |
|---|---|
| Ngôn ngữ | Java 21 |
| Backend | Spring Boot 4.1.2, Spring Web, Spring Security |
| Truy cập dữ liệu | Spring Data JPA, Hibernate |
| Cơ sở dữ liệu | MariaDB |
| Xác thực | Spring Security, JWT |
| AI | Spring AI, Google Gemini |
| Tài liệu API | Springdoc OpenAPI |
| Build | Maven Wrapper |

## Kiến trúc dự án

Mã nguồn chính nằm trong `src/main/java/threads/tech`:

| Thư mục | Trách nhiệm |
|---|---|
| `controller` | REST API cho khách hàng và quản trị viên |
| `service` | Luồng nghiệp vụ, tích hợp thanh toán, email, AI và hậu mãi |
| `repository` | Truy vấn và lưu trữ dữ liệu qua Spring Data |
| `entity` | Các thực thể và mô hình dữ liệu |
| `dto` | Đối tượng request và response của API |
| `security` | JWT và xử lý danh tính người dùng |
| `config` | Cấu hình Spring, CORS, AI, lưu trữ ảnh và bảo mật |
| `exception` | Mã lỗi và xử lý ngoại lệ tập trung |

Cấu hình ứng dụng mặc định nằm tại `src/main/resources/application.properties`. Các kiểm thử nằm trong `src/test`.

## Yêu cầu hệ thống

- JDK 21.
- Docker để chạy MariaDB theo hướng dẫn bên dưới, hoặc một máy chủ MariaDB tương thích với MariaDB Vector.
- Khóa API Google AI Studio để bật embedding/tìm kiếm ngữ nghĩa và các chức năng AI.
- Git.

Kiểm tra Java đã cài đặt:

```powershell
java -version
```

Kết quả cần hiển thị phiên bản 21.

## Hướng dẫn chạy dự án

Các bước dưới đây dành cho Windows PowerShell. Maven Wrapper trong repository sẽ tự tải Maven khi chạy lần đầu.

### 1. Lấy mã nguồn

```powershell
git clone https://github.com/ecommerce-computer-store/8-threads-tech-backend.git
cd 8-threads-tech-backend
```

### 2. Khởi động MariaDB

Nếu đã cài Docker, tạo database bằng lệnh:

```powershell
docker run --name threads-tech-mariadb `
  -e MARIADB_ROOT_PASSWORD=localpass `
  -e MARIADB_DATABASE=eight_threads_tech `
  -p 3306:3306 `
  -d mariadb:11.7
```

Đợi container khởi động xong trước khi chạy ứng dụng. Nếu container đã được tạo từ trước, khởi động lại bằng:

```powershell
docker start threads-tech-mariadb
```

Nếu sử dụng máy chủ MariaDB có sẵn, hãy tạo database `eight_threads_tech` và thay thông tin kết nối ở bước tiếp theo cho phù hợp. Ứng dụng tự cập nhật các bảng JPA khi khởi động; không cần chạy file migration riêng.

### 3. Khai báo cấu hình cần thiết

Trong cùng cửa sổ PowerShell sẽ chạy ứng dụng, khai báo thông tin database và khóa Google AI. Tạo khóa Google AI tại [Google AI Studio](https://aistudio.google.com/apikey):

```powershell
$env:SPRING_DATASOURCE_URL = "jdbc:mariadb://localhost:3306/eight_threads_tech"
$env:SPRING_DATASOURCE_USERNAME = "root"
$env:SPRING_DATASOURCE_PASSWORD = "localpass"
$env:SPRING_AI_GOOGLE_GENAI_API_KEY = "THAY_BANG_GOOGLE_AI_API_KEY"
$env:SPRING_AI_GOOGLE_GENAI_EMBEDDING_API_KEY = "THAY_BANG_GOOGLE_AI_API_KEY"
$env:TELEGRAM_POLLING_ENABLED = "false"
```

Thay `THAY_BANG_GOOGLE_AI_API_KEY` bằng khóa API của bạn. Tắt Telegram polling để môi trường chạy cục bộ không kết nối đến bot dùng chung của dự án. Những biến này chỉ có hiệu lực trong cửa sổ PowerShell hiện tại.

### 4. Chạy backend

```powershell
.\mvnw.cmd spring-boot:run
```

Khi chạy thành công, ứng dụng lắng nghe tại `http://localhost:8080`. Lần đầu Maven tải dependencies nên có thể mất thêm thời gian. Nếu cổng `8080` hoặc `3306` đang được sử dụng, hãy giải phóng cổng hoặc cập nhật cấu hình tương ứng.

### 5. Kiểm tra API

Mở giao diện tài liệu API:

```text
http://localhost:8080/swagger-ui/index.html
```

OpenAPI JSON có tại:

```text
http://localhost:8080/v3/api-docs
```

Database mới sẽ chưa có dữ liệu sản phẩm, tài khoản quản trị hoặc dữ liệu mẫu. Tạo dữ liệu cần thiết qua API hoặc quy trình khởi tạo dữ liệu của nhóm trước khi kiểm tra các luồng nghiệp vụ.

### Chạy trên macOS hoặc Linux

Các lệnh tương đương:

```bash
export SPRING_DATASOURCE_URL="jdbc:mariadb://localhost:3306/eight_threads_tech"
export SPRING_DATASOURCE_USERNAME="root"
export SPRING_DATASOURCE_PASSWORD="localpass"
export SPRING_AI_GOOGLE_GENAI_API_KEY="THAY_BANG_GOOGLE_AI_API_KEY"
export SPRING_AI_GOOGLE_GENAI_EMBEDDING_API_KEY="THAY_BANG_GOOGLE_AI_API_KEY"
export TELEGRAM_POLLING_ENABLED="false"
./mvnw spring-boot:run
```

## Kiểm thử

Chạy toàn bộ kiểm thử bằng Maven Wrapper:

```powershell
.\mvnw.cmd test
```

Kiểm thử tích hợp tải Spring context và cần cấu hình database cùng các tích hợp bắt buộc tương tự khi chạy ứng dụng.

## API và tài liệu

API được nhóm theo các luồng nghiệp vụ chính:

| Nhóm | Đường dẫn |
|---|---|
| Xác thực | `/api/auth/**` |
| Sản phẩm | `/api/products/**` |
| Giỏ hàng | `/api/cart/**` |
| Đơn hàng | `/api/orders/**` |
| Thanh toán | `/api/payments/**` |
| Quản trị | `/api/admin/**` |

Danh sách endpoint đầy đủ, schema request/response và chức năng thử API có trong Swagger UI khi ứng dụng đang chạy. Những endpoint quản trị và thao tác ghi yêu cầu JWT cùng quyền phù hợp.

## Cấu hình tích hợp

Các chức năng AI, email OTP, đăng nhập Google, tải ảnh, thanh toán và thông báo Telegram cần thông tin xác thực tương ứng. Cấu hình các giá trị này bằng biến môi trường hoặc cấu hình cục bộ không được commit:

| Tích hợp | Các thuộc tính cần cấu hình | Chức năng liên quan |
|---|---|---|
| Google Gemini | `SPRING_AI_GOOGLE_GENAI_API_KEY`, `SPRING_AI_GOOGLE_GENAI_EMBEDDING_API_KEY` | Trợ lý AI và tìm kiếm ngữ nghĩa |
| Email SMTP | `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | OTP và thông báo email |
| Google OAuth | `APP_GOOGLE_CLIENT_ID` | Đăng nhập Google |
| Cloudinary | `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Tải ảnh sản phẩm |
| VNPay | `PAYMENT_VNPAY_TMN_CODE`, `PAYMENT_VNPAY_HASH_SECRET` | Tạo và xác thực giao dịch VNPay |
| MoMo | `PAYMENT_MOMO_PARTNER_CODE`, `PAYMENT_MOMO_ACCESS_KEY`, `PAYMENT_MOMO_SECRET_KEY` | Tạo và xác thực giao dịch MoMo |
| Telegram | `TELEGRAM_BOT_TOKEN`, `TELEGRAM_REFUND_BOT_TOKEN`, `TELEGRAM_REFUND_APPROVER_CHAT_ID` | Thông báo và duyệt yêu cầu hoàn tiền |

Các tích hợp thanh toán được cấu hình mặc định cho môi trường thử nghiệm. URL callback thanh toán mặc định hướng đến frontend tại `http://localhost:5173`; cập nhật `payment.return-url` và `payment.ipn-base-url` nếu môi trường chạy khác.

## Bảo mật

- Không đưa API key, mật khẩu, JWT secret, token bot hoặc khóa thanh toán vào commit, issue, log hay ảnh chụp màn hình.
- Chỉ dùng thông tin sandbox và tài khoản thử nghiệm khi chạy dự án tại máy cá nhân.
- Không sử dụng cấu hình mặc định cho môi trường production; cần cấu hình secret riêng, HTTPS, CORS và chính sách database phù hợp.

## License

Chưa khai báo giấy phép sử dụng trong repository.
