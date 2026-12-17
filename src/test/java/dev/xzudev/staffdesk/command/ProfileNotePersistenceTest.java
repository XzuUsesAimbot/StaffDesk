package dev.xzudev.staffdesk.command;

import dev.xzudev.staffdesk.profile.PlayerNoteStore;
import dev.xzudev.staffdesk.report.ReportWriter;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;
import static org.junit.jupiter.api.Assertions.*;

class ProfileNotePersistenceTest {
    @TempDir Path dir;
    final Clock clock = Clock.systemUTC();
    final UUID id = UUID.randomUUID();
    final Queue<Runnable> feedback = new ConcurrentLinkedQueue<>();
    final List<String> messages = new ArrayList<>();
    final Player staff = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
            (self, method, args) -> switch (method.getName()) {
                case "getName" -> "Alex";
                case "getUniqueId" -> id;
                case "isOnline", "hasPermission" -> true;
                case "sendMessage" -> { messages.add((String) args[0]); yield null; }
                default -> throw new AssertionError(method);
            });

    ProfileCommand command(PlayerNoteStore store, ReportWriter writer) {
        Server server = (Server) Proxy.newProxyInstance(Server.class.getClassLoader(), new Class<?>[]{Server.class},
                (self, method, args) -> {
                    if (method.getName().equals("getPlayerExact")) return staff;
                    throw new AssertionError(method);
                });
        return new ProfileCommand(server, null, store, Logger.getAnonymousLogger(), writer, feedback::add);
    }

    void add(ProfileCommand command, String text) {
        assertTrue(command.onCommand(staff, null, "staffprofile", new String[]{"Alex", "addnote", text}));
    }

    @Test void queuedAddsConfirmOnlyAfterCommitAndSurviveShutdown() throws Exception {
        var store = new PlayerNoteStore(dir, clock);
        var gate = new CountDownLatch(1);
        try (var writer = new ReportWriter()) {
            var blocker = writer.submit(() -> gate.await(5, TimeUnit.SECONDS));
            try {
                var command = command(store, writer);
                add(command, "first");
                add(command, "second");
                assertTrue(store.newestFirst(id).isEmpty());
                assertTrue(feedback.isEmpty());
                assertTrue(messages.isEmpty());
            } finally { gate.countDown(); }
            assertTrue(blocker.get(5, TimeUnit.SECONDS));
        }
        assertEquals(List.of("second", "first"), new PlayerNoteStore(dir, clock).newestFirst(id).stream()
                .map(PlayerNoteStore.Note::text).toList());
        feedback.forEach(Runnable::run);
        assertEquals(List.of("Player note saved.", "Player note saved."), messages);
    }

    @Test void failedReplacementReportsFailureWithoutPublishingNote() throws Exception {
        var store = new PlayerNoteStore(dir, clock);
        Files.createDirectory(dir.resolve("player-notes.dat"));
        try (var writer = new ReportWriter()) { add(command(store, writer), "unsaved"); }
        feedback.forEach(Runnable::run);
        assertEquals(List.of("Player note could not be saved."), messages);
        assertTrue(store.newestFirst(id).isEmpty());
    }
}
