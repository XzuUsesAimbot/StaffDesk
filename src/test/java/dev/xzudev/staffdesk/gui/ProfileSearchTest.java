package dev.xzudev.staffdesk.gui;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class ProfileSearchTest {
    @Test
    void onlyAcceptedInputSuppressesDeliveryEvenBeforeMainThreadCleanup() {
        var prompt = new ProfileSearch.Prompt();
        var suppressed = new AtomicInteger();
        long accepted = IntStream.range(0, 32).parallel()
                .filter(i -> prompt.consume(suppressed::incrementAndGet)).count();
        assertEquals(1, accepted);
        assertFalse(prompt.consume(() -> fail("Subsequent normal chat must pass through")));
        assertEquals(1, suppressed.get());
    }
}
