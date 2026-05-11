package com.example.seckill.controller;

import com.example.seckill.entity.User;
import com.example.seckill.entity.UserAddress;
import com.example.seckill.repository.UserAddressRepository;
import com.example.seckill.repository.UserRepository;
import com.example.seckill.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 个人中心：查看/修改昵称，新增/编辑收货地址。
 */
@RestController
@RequestMapping("/api/user")
public class UserController {

    private final AuthService authService;
    private final UserRepository userRepository;
    private final UserAddressRepository addressRepository;

    public UserController(AuthService authService, UserRepository userRepository,
                          UserAddressRepository addressRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
    }

    @GetMapping("/profile")
    public ResponseEntity<?> profile(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));
        return ResponseEntity.ok(Map.of(
                "id", user.getId(),
                "phone", user.getPhone(),
                "nickname", user.getNickname() != null ? user.getNickname() : "",
                "role", user.getRole() != null ? user.getRole() : "USER"
        ));
    }

    @PutMapping("/profile/nickname")
    public ResponseEntity<?> updateNickname(@RequestHeader(value = "Authorization", required = false) String authorization,
                                            @RequestBody Map<String, String> body) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        String nickname = body != null ? body.get("nickname") : null;
        if (nickname != null) nickname = nickname.trim();
        if (nickname == null || nickname.length() > 50) {
            return ResponseEntity.badRequest().body(Map.of("error", "昵称长度1-50"));
        }
        User user = userRepository.findById(userId).orElse(null);
        if (user == null) return ResponseEntity.status(404).body(Map.of("error", "用户不存在"));
        user.setNickname(nickname);
        userRepository.save(user);
        return ResponseEntity.ok(Map.of("nickname", nickname));
    }

    @GetMapping("/addresses")
    public ResponseEntity<?> listAddresses(@RequestHeader(value = "Authorization", required = false) String authorization) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        List<UserAddress> list = addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtAsc(userId);
        return ResponseEntity.ok(list);
    }

    @PostMapping("/addresses")
    public ResponseEntity<?> addAddress(@RequestHeader(value = "Authorization", required = false) String authorization,
                                        @RequestBody UserAddress addr) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        if (addr.getReceiver() == null || addr.getReceiver().isBlank() || addr.getPhone() == null || addr.getAddress() == null || addr.getAddress().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "收货人、手机号、地址不能为空"));
        }
        addr.setId(null);
        addr.setUserId(userId);
        if (addr.getIsDefault() == null) addr.setIsDefault(false);
        if (Boolean.TRUE.equals(addr.getIsDefault())) {
            addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtAsc(userId).forEach(a -> {
                a.setIsDefault(false);
                addressRepository.save(a);
            });
        }
        addr = addressRepository.save(addr);
        return ResponseEntity.ok(addr);
    }

    @PutMapping("/addresses/{id}")
    public ResponseEntity<?> editAddress(@RequestHeader(value = "Authorization", required = false) String authorization,
                                         @PathVariable Long id, @RequestBody UserAddress addr) {
        Long userId = authService.getUserIdByToken(ControllerUtil.parseBearerToken(authorization)).orElse(null);
        if (userId == null) return ResponseEntity.status(401).body(Map.of("error", "未登录"));
        UserAddress existing = addressRepository.findById(id).filter(a -> a.getUserId().equals(userId)).orElse(null);
        if (existing == null) return ResponseEntity.status(404).body(Map.of("error", "地址不存在"));
        if (addr.getReceiver() != null && !addr.getReceiver().isBlank()) existing.setReceiver(addr.getReceiver());
        if (addr.getPhone() != null) existing.setPhone(addr.getPhone());
        if (addr.getAddress() != null && !addr.getAddress().isBlank()) existing.setAddress(addr.getAddress());
        if (addr.getIsDefault() != null && addr.getIsDefault()) {
            addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtAsc(userId).forEach(a -> {
                a.setIsDefault(a.getId().equals(id));
                addressRepository.save(a);
            });
        }
        addressRepository.save(existing);
        return ResponseEntity.ok(existing);
    }
}
