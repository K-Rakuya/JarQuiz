package com.jarquiz.live;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Set;

final class PinGenerator {
    private final SecureRandom random = new SecureRandom();

    String nextUniquePin(Set<String> existingPins) {
        for (int attempt = 0; attempt < 100; attempt++) {
            int value = 100_000 + random.nextInt(900_000);
            String pin = Integer.toString(value);
            if (!existingPins.contains(pin)) {
                return pin;
            }
        }
        throw new LiveException(LiveException.Code.INVALID_STATE, "Không thể tạo mã PIN mới");
    }

    String nextToken() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
