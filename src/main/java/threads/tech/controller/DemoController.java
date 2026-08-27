package threads.tech.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/demo")
public class DemoController {

    @GetMapping("/password")
    public ResponseEntity<Map<String, String>> getDemoPassword() {
        return ResponseEntity.ok(Map.of("password", "super_secret_123"));
    }
}
