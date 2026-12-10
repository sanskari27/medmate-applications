package in.medmate.clinic_server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MessageTest {
    @Test
    void includesTheAppName() {
        assertEquals("Hello from clinic_server", Message.text("clinic_server"));
    }
}
