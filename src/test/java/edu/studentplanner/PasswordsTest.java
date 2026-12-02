package edu.studentplanner;

import edu.studentplanner.security.Passwords;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PasswordsTest {
    @Test void hashesAreSaltedAndVerifyOnlyTheCorrectPassword() {
        String first=Passwords.hash("A long, memorable passphrase!");
        String second=Passwords.hash("A long, memorable passphrase!");
        assertNotEquals(first,second);
        assertTrue(Passwords.verify("A long, memorable passphrase!",first));
        assertFalse(Passwords.verify("A long, memorable passphrase?",first));
        assertFalse(first.contains("memorable"));
        assertFalse(Passwords.verify("anything","pbkdf2_sha256$999999999$bad$bad"));
        assertFalse(Passwords.verify(null,first));
    }
}
