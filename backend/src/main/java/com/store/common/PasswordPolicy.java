package com.store.common;

import com.store.user.Role;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;

/** Rules for every newly set password: a minimum length, and for staff also mixed characters. Not applied at login or by the dev seeder. */
public final class PasswordPolicy {

    private static final int MIN_CUSTOMER = 8;
    private static final int MIN_STAFF = 12;
    /** BCrypt ignores (and Spring rejects) anything beyond 72 bytes. */
    private static final int MAX_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String password, Role role) {
        int min = role == Role.CUSTOMER ? MIN_CUSTOMER : MIN_STAFF;
        if (password.codePointCount(0, password.length()) < min) {
            throw weak("The password must have at least " + min + " characters");
        }
        if (role != Role.CUSTOMER && (password.codePoints().noneMatch(Character::isLowerCase)
                || password.codePoints().noneMatch(Character::isUpperCase)
                || password.codePoints().noneMatch(Character::isDigit))) {
            throw weak("A staff password needs a lowercase letter, a capital letter and a digit");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw weak("The password is too long (at most " + MAX_BYTES + " bytes)");
        }
    }

    private static ApiException weak(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "WEAK_PASSWORD", message);
    }
}
