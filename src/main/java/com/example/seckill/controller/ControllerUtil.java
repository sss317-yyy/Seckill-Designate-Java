package com.example.seckill.controller;

public final class ControllerUtil {

    public static String parseBearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return null;
        }
        return authorization.substring(7).trim();
    }

    private ControllerUtil() {}
}
