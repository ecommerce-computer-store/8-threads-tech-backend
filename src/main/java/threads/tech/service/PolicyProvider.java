package threads.tech.service;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class PolicyProvider {

    private final String policy;

    public PolicyProvider() {
        try (var input = new ClassPathResource("policy.txt").getInputStream()) {
            this.policy = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Không thể tải chính sách", e);
        }
    }

    public String getPolicy() {
        return policy;
    }
}
