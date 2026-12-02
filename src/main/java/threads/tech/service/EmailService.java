
package threads.tech.service;

import jakarta.annotation.PostConstruct;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import jakarta.mail.MessagingException;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String mailUsername;

    @Value("${spring.mail.password}")
    private String mailPassword;

    @PostConstruct
    public void checkMailConfig() {
        System.out.println("Mail username: " + mailUsername);
        System.out.println("Password exists: " + (mailPassword != null && !mailPassword.isBlank()));
        System.out.println("Password length: " + (mailPassword == null ? 0 : mailPassword.length()));
    }

    /** Gửi mã OTP dạng HTML (dùng chung sendHtml nên tiếng Việt hiển thị đúng) */
    public void sendOtp(String email, String otp, String purpose) {
        String purposeText = switch (purpose == null ? "" : purpose) {
            case "REGISTER" -> "xác thực đăng ký tài khoản";
            case "RESET_PASSWORD" -> "đặt lại mật khẩu";
            default -> "xác thực tài khoản";
        };

        String html = """
            <div style="font-family:Arial,sans-serif;max-width:480px;margin:auto;color:#222">
              <h2 style="margin-bottom:4px">8ThreadsTech</h2>
              <p style="margin-top:0;color:#555">Mã xác thực của bạn</p>
              <p>Bạn đang thực hiện <b>%s</b>. Nhập mã dưới đây để tiếp tục:</p>
              <div style="margin:20px 0;padding:16px;text-align:center;font-size:32px;font-weight:bold;
                          letter-spacing:8px;background:#f4f4f5;border-radius:8px">%s</div>
              <p>Mã có hiệu lực trong <b>5 phút</b>. Không chia sẻ mã này với bất kỳ ai.</p>
              <p style="color:#888;font-size:12px">Nếu bạn không yêu cầu mã này, hãy bỏ qua email.
                 Email tự động từ 8ThreadsTech, vui lòng không trả lời.</p>
            </div>
            """.formatted(purposeText, HtmlUtils.htmlEscape(otp));

        sendHtml(email, "8ThreadsTech - Mã xác thực OTP", html);
    }

    public void sendHtml(String to, String subject, String html) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(mailUsername);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
        } catch (MessagingException e) {
            throw new IllegalStateException("Không tạo được email: " + e.getMessage(), e);
        }
    }


    public void sendAfterSalesApproved(
            String email,
            String requestCode,
            String requestType
    ) {
        String typeText = getAfterSalesTypeText(requestType);

        String html = """
        <div style="font-family:Arial,sans-serif;max-width:500px;
                    margin:auto;color:#222">
            <h2>8ThreadsTech</h2>

            <h3 style="color:#16a34a">
                Yêu cầu của bạn đã được chấp nhận!
            </h3>

            <p>Xin chào quý khách,</p>

            <p>
                Yêu cầu %s của bạn đã được Admin chấp nhận.
            </p>

            <p>Mã yêu cầu: <b>%s</b></p>

            <p>
                Vui lòng đăng nhập vào 8ThreadsTech
                để theo dõi trạng thái xử lý tiếp theo.
            </p>

            <p style="color:#888;font-size:12px">
                Email tự động từ 8ThreadsTech.
            </p>
        </div>
        """.formatted(
                HtmlUtils.htmlEscape(typeText),
                HtmlUtils.htmlEscape(requestCode)
        );

        sendHtml(
                email,
                "8ThreadsTech - Yêu cầu đã được chấp nhận",
                html
        );
    }

    public void sendAfterSalesRejected(
            String email,
            String requestCode,
            String requestType,
            String rejectReason
    ) {
        String typeText = getAfterSalesTypeText(requestType);

        String safeReason = HtmlUtils.htmlEscape(
                rejectReason == null || rejectReason.isBlank()
                        ? "Admin chưa cung cấp lý do từ chối."
                        : rejectReason
        );

        String html = """
        <div style="font-family:Arial,sans-serif;max-width:500px;
                    margin:auto;color:#222">
            <h2>8ThreadsTech</h2>

            <h3 style="color:#dc2626">
                Yêu cầu của bạn chưa được chấp nhận
            </h3>

            <p>Xin chào quý khách,</p>

            <p>
                Rất tiếc, yêu cầu %s của bạn đã bị Admin từ chối.
            </p>

            <p>Mã yêu cầu: <b>%s</b></p>

            <div style="margin:20px 0;padding:16px;
                        background:#fef2f2;border-radius:8px">
                <b>Lý do từ chối:</b>
                <p style="white-space:pre-line">%s</p>
            </div>

            <p>
                Nếu cần hỗ trợ thêm, vui lòng liên hệ bộ phận
                chăm sóc khách hàng của 8ThreadsTech.
            </p>

            <p style="color:#888;font-size:12px">
                Email tự động từ 8ThreadsTech.
            </p>
        </div>
        """.formatted(
                HtmlUtils.htmlEscape(typeText),
                HtmlUtils.htmlEscape(requestCode),
                safeReason
        );

        sendHtml(
                email,
                "8ThreadsTech - Thông báo từ chối yêu cầu",
                html
        );
    }

    private String getAfterSalesTypeText(String requestType) {
        return switch (requestType == null ? "" : requestType) {
            case "RETURN" -> "trả hàng";
            case "EXCHANGE" -> "đổi hàng";
            default -> "hậu mãi";
        };
    }

}
