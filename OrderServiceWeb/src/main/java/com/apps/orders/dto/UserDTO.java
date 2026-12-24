package com.apps.orders.dto;

import jakarta.validation.constraints.*;

public record UserDTO(
    @NotBlank @Size(min = 3, max = 64) @Pattern(regexp = "[A-Za-z0-9_.-]+") String username,
    @NotBlank @Size(min = 12, max = 72) String password,
    @NotBlank @Email @Size(max = 254) String email
) {}
