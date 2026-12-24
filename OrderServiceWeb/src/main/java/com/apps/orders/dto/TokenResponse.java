package com.apps.orders.dto;

public record TokenResponse(String accessToken, String tokenType, long expiresIn) {}
