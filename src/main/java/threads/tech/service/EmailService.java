
package threads.tech.service;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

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

    public void sendOtp(String email, String otp, String purpose) {
        SimpleMailMessage message = new SimpleMailMessage();

        message.setTo(email);
        message.setSubject("Threads - OTP Verification");

        message.setText(
                "Your OTP: " + otp
                        + "\nPurpose: " + purpose
                        + "\nOTP expires in 5 minutes."
        );

        mailSender.send(message);
    }
}
