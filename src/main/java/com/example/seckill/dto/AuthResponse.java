package com.example.seckill.dto;

public class AuthResponse {

    private String token;
    private Long userId;
    private String phone;
    private String nickname;
    private String role;

    public static AuthResponse of(String token, Long userId, String phone, String nickname, String role) {
        AuthResponse r = new AuthResponse();
        r.setToken(token);
        r.setUserId(userId);
        r.setPhone(phone);
        r.setNickname(nickname != null ? nickname : phone);
        r.setRole(role != null ? role : "USER");
        return r;
    }

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
}
