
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
}
