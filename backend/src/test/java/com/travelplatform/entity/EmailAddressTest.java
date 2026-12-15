package com.travelplatform.entity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class EmailAddressTest {

    @ParameterizedTest
    @ValueSource(strings = {"Ada+travel@Example.org", "deniz.sipahi@sub.example.com"})
    void preservesTheMailboxExactly(String mailbox) {
        EmailAddress address = new EmailAddress(mailbox);
        EmailAddressConverter converter = new EmailAddressConverter();

        assertThat(address.value()).isEqualTo(mailbox);
        assertThat(converter.convertToDatabaseColumn(address)).isEqualTo(mailbox);
        assertThat(converter.convertToEntityAttribute(mailbox)).isEqualTo(address);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "ada", "ada@", "@example.org", "ada@@example.org",
            "Ada <ada@example.org>", "<ada@example.org>", "ada@example.org, bob@example.org",
            "group:ada@example.org;", "ada@example.org\r\nBcc: bob@example.org"})
    void rejectsAnythingOtherThanOneMailbox(String input) {
        assertThatIllegalArgumentException().isThrownBy(() -> new EmailAddress(input));
    }

    @Test
    void rejectsValuesTooLongForTheRecipientColumn() {
        String overlong = "a".repeat(64) + "@" + ("b".repeat(63) + ".").repeat(3) + "org";
        assertThatIllegalArgumentException().isThrownBy(() -> new EmailAddress(overlong));
    }
}
