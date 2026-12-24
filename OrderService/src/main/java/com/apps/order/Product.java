package com.apps.order;

import java.math.BigDecimal;

public record Product(Long id, String name, BigDecimal price) {}
