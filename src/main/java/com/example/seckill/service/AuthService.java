package com.example.seckill.service;

import com.example.seckill.constant.RedisKey;
import com.example.seckill.dto.AuthResponse;
import com.example.seckill.dto.LoginRequest;
import com.example.seckill.dto.RegisterRequest;
import com.example.seckill.entity.User;
import com.example.seckill.repository.UserRepository;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 用户认证：优先用 Redis 存 Token，Redis 不可用时降级到内存 Map。
 */
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final StringRedisTemplate redis;
    private final RedissonClient redisson;

    /** Redis 不可用时的内存 token 存储（降级方案） */
    private final ConcurrentHashMap<String, Long> memoryTokenStore = new ConcurrentHashMap<>();

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       StringRedisTemplate redis, RedissonClient redisson) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.redis = redis;
        this.redisson = redisson;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String phone = normalizePhone(req.getPhone());
        if (phone == null || phone.length() != 11) {
            throw new IllegalArgumentException("手机号必须为11位数字");
        }
        if (req.getPassword() == null || req.getPassword().length() < 6) {
            throw new IllegalArgumentException("密码至少6位");
        }

        if (isRedisAvailable()) {
            return registerWithRedisLock(req, phone);
        } else {
            return registerDirect(req, phone);
        }
    }

    private AuthResponse registerWithRedisLock(RegisterRequest req, String phone) {
        RLock lock = redisson.getLock(RedisKey.registerLock(phone));
        try {
            if (!lock.tryLock(5, 10, TimeUnit.SECONDS)) {
                throw new IllegalArgumentException("系统繁忙，请稍后重试");
            }
            return doRegister(req, phone, "USER");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException("系统繁忙，请稍后重试");
        } finally {
            if (lock.isHeldByCurrentThread()) lock.unlock();
        }
    }

    private synchronized AuthResponse registerDirect(RegisterRequest req, String phone) {
        return doRegister(req, phone, "USER");
    }

    private AuthResponse doRegister(RegisterRequest req, String phone, String role) {
        if (userRepository.existsByPhone(phone)) {
            throw new IllegalArgumentException("该手机号已注册");
        }
        User user = new User();
        user.setPhone(phone);
        user.setPassword(passwordEncoder.encode(req.getPassword()));
        user.setNickname(req.getNickname() != null && !req.getNickname().isBlank()
                ? req.getNickname().trim() : ("ADMIN".equals(role) ? "管理员" : "用户") + phone.substring(7));
        user.setRole(role);
        user = userRepository.save(user);
        String token = UUID.randomUUID().toString().replace("-", "");
        saveToken(token, user.getId());
        return AuthResponse.of(token, user.getId(), user.getPhone(), user.getNickname(), user.getRole());
    }

    public AuthResponse login(LoginRequest req) {
        String phone = normalizePhone(req.getPhone());
        if (phone == null || req.getPassword() == null) {
            throw new IllegalArgumentException("手机号和密码不能为空");
        }
        User user = userRepository.findByPhone(phone)
                .orElseThrow(() -> new IllegalArgumentException("手机号或密码错误"));
        if (!passwordEncoder.matches(req.getPassword(), user.getPassword())) {
            throw new IllegalArgumentException("手机号或密码错误");
        }
        String token = UUID.randomUUID().toString().replace("-", "");
        saveToken(token, user.getId());
        return AuthResponse.of(token, user.getId(), user.getPhone(), user.getNickname(), user.getRole());
    }

    public Optional<AuthResponse> me(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        Long userId = getUserIdByToken(token).orElse(null);
        if (userId == null) return Optional.empty();
        return userRepository.findById(userId)
                .map(u -> AuthResponse.of(token.trim(), u.getId(), u.getPhone(), u.getNickname(), u.getRole()));
    }

    public void logout(String token) {
        if (token == null || token.isBlank()) return;
        String t = token.trim();
        memoryTokenStore.remove(t);
        try {
            redis.delete(RedisKey.token(t));
        } catch (Exception ignored) {}
    }

    @Transactional
    public AuthResponse registerAdmin(RegisterRequest req) {
        String phone = normalizePhone(req.getPhone());
        if (phone == null || phone.length() != 11) {
            throw new IllegalArgumentException("手机号必须为11位数字");
        }
        if (req.getPassword() == null || req.getPassword().length() < 6) {
            throw new IllegalArgumentException("密码至少6位");
        }
        return doRegister(req, phone, "ADMIN");
    }

    public boolean isAdmin(String token) {
        if (token == null || token.isBlank()) return false;
        Long userId = getUserIdByToken(token).orElse(null);
        if (userId == null) return false;
        return userRepository.findById(userId).map(u -> "ADMIN".equals(u.getRole())).orElse(false);
    }

    public Optional<Long> getUserIdByToken(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        String t = token.trim();

        // 先查 Redis
        try {
            String userIdStr = redis.opsForValue().get(RedisKey.token(t));
            if (userIdStr != null) return Optional.of(Long.parseLong(userIdStr));
        } catch (Exception ignored) {}

        // Redis 不可用时查内存
        Long uid = memoryTokenStore.get(t);
        return Optional.ofNullable(uid);
    }

    private void saveToken(String token, Long userId) {
        memoryTokenStore.put(token, userId);
        try {
            redis.opsForValue().set(RedisKey.token(token), String.valueOf(userId), RedisKey.TOKEN_EXPIRE_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            System.err.println("[AuthService] Redis不可用，Token已存储在内存中: " + e.getMessage());
        }
    }

    private boolean isRedisAvailable() {
        try {
            redis.opsForValue().get("health:check");
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String normalizePhone(String phone) {
        if (phone == null) return null;
        String s = phone.trim().replaceAll("\\s", "");
        return s.matches("1[0-9]{10}") ? s : null;
    }

    /**
     * 根据用户ID获取昵称
     */
    public String getNicknameByUserId(Long userId) {
        if (userId == null) return null;
        return userRepository.findById(userId).map(User::getNickname).orElse("用户" + userId);
    }
}
