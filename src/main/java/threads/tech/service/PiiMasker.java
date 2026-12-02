package threads.tech.service;

import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

@Service
public class PiiMasker {

    private static final Pattern EMAIL =
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    private static final Pattern VIETNAMESE_PHONE =
            Pattern.compile("(?<![A-Za-z0-9])(?:\\+?84|0)(?:[\\s.-]*\\d){9}(?![A-Za-z0-9])");
    private static final Pattern ACCOUNT_NUMBER =
            Pattern.compile("(?<![A-Za-z0-9])\\d{9,19}(?![A-Za-z0-9])");

    public String mask(String text) {
        if (text == null) {
            return "";
        }

        String maskedText = EMAIL.matcher(text).replaceAll("[email đã ẩn]");
        maskedText = VIETNAMESE_PHONE.matcher(maskedText)
                .replaceAll("[số điện thoại đã ẩn]");
        return ACCOUNT_NUMBER.matcher(maskedText)
                .replaceAll("[số tài khoản đã ẩn]");
    }
}
