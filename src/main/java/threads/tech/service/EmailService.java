
package threads.tech.service;

import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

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
