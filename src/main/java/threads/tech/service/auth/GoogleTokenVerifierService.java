
package threads.tech.service.auth;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;

import jakarta.annotation.PostConstruct;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;

@Service
public class GoogleTokenVerifierService {

    @Value("${app.google.client-id}")
    private String clientId;

    private GoogleIdTokenVerifier verifier;

    @PostConstruct
    public void init() throws GeneralSecurityException, IOException {

        verifier = new GoogleIdTokenVerifier.Builder(
                GoogleNetHttpTransport.newTrustedTransport(),
                GsonFactory.getDefaultInstance()
        )
                .setAudience(Collections.singletonList(clientId))
                .setIssuers(
                        java.util.Arrays.asList(
                                "https://accounts.google.com",
                                "accounts.google.com"
                        )
                )
                .build();
    }

    public GoogleUserInfo verifyToken(String token) {

        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException(
                    "Google ID Token không được để trống"
            );
        }

        try {
            GoogleIdToken idToken = verifier.verify(token);

            if (idToken == null) {
                throw new IllegalArgumentException(
                        "Google ID Token không hợp lệ hoặc đã hết hạn"
                );
            }

            GoogleIdToken.Payload payload = idToken.getPayload();

            if (!Boolean.TRUE.equals(payload.getEmailVerified())) {
                throw new IllegalArgumentException(
                        "Email Google chưa được xác minh"
                );
            }

            String email = payload.getEmail();

            if (email == null || email.isBlank()) {
                throw new IllegalArgumentException(
                        "Không lấy được email Google"
                );
            }

            return new GoogleUserInfo(
                    payload.getSubject(),
                    email.trim().toLowerCase(),
                    (String) payload.get("name"),
                    (String) payload.get("picture")
            );

        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException(
                    "Không thể xác minh Google ID Token",
                    e
            );
        }
    }

    public record GoogleUserInfo(
            String googleId,
            String email,
            String name,
            String picture
    ) {
    }
}
