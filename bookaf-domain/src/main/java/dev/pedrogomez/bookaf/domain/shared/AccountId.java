package dev.pedrogomez.bookaf.domain.shared;

import java.util.Objects;
import java.util.regex.Pattern;

public record AccountId(String value) implements Comparable<AccountId> {

    private static final Pattern FORMAT = Pattern.compile("^[A-Z0-9-]{1,32}$");

    public AccountId {
        Objects.requireNonNull(value, "value");
        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException("Id de cuenta no válido: " + value);
        }
    }

    public static AccountId of(String value) {
        return new AccountId(value);
    }

    @Override
    public int compareTo(AccountId other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value;
    }
}
