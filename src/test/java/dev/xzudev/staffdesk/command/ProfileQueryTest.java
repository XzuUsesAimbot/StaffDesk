package dev.xzudev.staffdesk.command;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ProfileQueryTest {
    @Test void acceptsNamesAndFullUuids() {
        for (String query : List.of("_Alex01", "abcdefghijklmnop", "C7C8D411-649B-4698-A0F8-041E0E70BAAE")) {
            assertTrue(ProfileCommand.validQuery(query), query);
        }
    }

    @Test void rejectsMalformedInputBeforePlayerLookup() {
        for (String query : List.of("", "Alex history", "abcdefghijklmnopq", "Alex!", "1-1-1-1-1", "/staffprofile Alex")) {
            assertFalse(ProfileCommand.validQuery(query), query);
        }
    }
}
