package dev.remotedesktop.protocol;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuperKeyTypeTest {

    @Test
    void parseIsCaseInsensitive() {
        assertEquals(SuperKeyType.WIN, SuperKeyType.parse("win"));
        assertEquals(SuperKeyType.WIN, SuperKeyType.parse("WIN"));
        assertEquals(SuperKeyType.MAC, SuperKeyType.parse("Mac"));
        assertEquals(SuperKeyType.AUTO, SuperKeyType.parse("auto"));
    }

    @Test
    void parseRejectsUnknownAndNull() {
        assertNull(SuperKeyType.parse("bogus"));
        assertNull(SuperKeyType.parse(""));
        assertNull(SuperKeyType.parse(null));
    }

    @Test
    void resolveKeepsConcreteTypes() {
        assertEquals(SuperKeyType.WIN, SuperKeyType.WIN.resolve());
        assertEquals(SuperKeyType.MAC, SuperKeyType.MAC.resolve());
    }

    @Test
    void resolveAutoPicksConcrete() {
        SuperKeyType resolved = SuperKeyType.AUTO.resolve();
        assertTrue(resolved == SuperKeyType.WIN || resolved == SuperKeyType.MAC);
    }
}
