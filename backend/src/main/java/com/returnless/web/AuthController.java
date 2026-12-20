package com.returnless.web;

import com.returnless.persistence.StoreEntity;
import com.returnless.persistence.StoreRepository;
import com.returnless.persistence.UserEntity;
import com.returnless.persistence.UserRepository;
import com.returnless.security.JwtService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/v1/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(UserRepository userRepository,
                          StoreRepository storeRepository,
                          PasswordEncoder passwordEncoder,
                          JwtService jwtService) {
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String email = body.getOrDefault("email", "").trim().toLowerCase();
        String password = body.getOrDefault("password", "");
        String shopDomain = body.getOrDefault("shop_domain", "").trim().toLowerCase();

        if (email.isEmpty() || password.length() < 6 || shopDomain.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "email, password (>=6 chars), and shop_domain required"));
        }
        if (userRepository.findByEmail(email).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "email_already_registered"));
        }

        StoreEntity store = storeRepository.findByShopDomain(shopDomain).orElseGet(() -> {
            StoreEntity s = new StoreEntity();
            s.setShopDomain(shopDomain);
            return storeRepository.save(s);
        });

        String role = "ADMIN".equalsIgnoreCase(body.getOrDefault("role", "SELLER")) ? "ADMIN" : "SELLER";
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setStoreId(store.getId());
        user.setRole(role);
        userRepository.save(user);

        String token = jwtService.issueToken(email, store.getId(), role);
        return ResponseEntity.ok(Map.of(
            "token", token,
            "email", email,
            "role", role,
            "store_id", store.getId(),
            "shop_domain", store.getShopDomain()
        ));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String email = body.getOrDefault("email", "").trim().toLowerCase();
        String password = body.getOrDefault("password", "");

        var userOpt = userRepository.findByEmail(email);
        if (userOpt.isEmpty() || !passwordEncoder.matches(password, userOpt.get().getPasswordHash())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "invalid_credentials"));
        }

        UserEntity user = userOpt.get();
        String token = jwtService.issueToken(user.getEmail(), user.getStoreId(), user.getRole());
        return ResponseEntity.ok(Map.of(
            "token", token,
            "email", user.getEmail(),
            "role", user.getRole(),
            "store_id", user.getStoreId()
        ));
    }
}
