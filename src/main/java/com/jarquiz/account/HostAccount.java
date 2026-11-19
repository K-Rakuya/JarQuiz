package com.jarquiz.account;

import java.time.Instant;

public record HostAccount(
    long id,
    String username,
    String displayName,
    Instant createdAt
) {
}
