package dev.xzudev.staffdesk.profile;

import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.UUID;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class PlayerLookupTest {
    @Test void offlineMissesScanOnceAndRenameRejectsStaleCache() {
        var id = UUID.randomUUID();
        var name = new AtomicReference<>("OldName");
        var scans = new AtomicInteger();
        var known = (OfflinePlayer) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{OfflinePlayer.class}, (p,m,a) -> switch (m.getName()) {
            case "getName" -> name.get(); case "getUniqueId" -> id;
            case "isOnline" -> false; case "hasPlayedBefore" -> true;
            default -> throw new AssertionError(m);
        });
        var server = (Server) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Server.class}, (p,m,a) -> switch (m.getName()) {
            case "getPlayerExact" -> null;
            case "getOfflinePlayerIfCached" -> "OldName".equals(a[0]) ? known : null;
            case "getOfflinePlayers" -> { scans.incrementAndGet(); yield new OfflinePlayer[]{known}; }
            case "getOfflinePlayer" -> { assertEquals(id, a[0]); yield known; }
            default -> throw new AssertionError(m);
        });
        var lookup = new PlayerLookup(server);
        assertSame(known, lookup.byName("oldname"));
        assertNull(lookup.byName("missing"));
        name.set("NewName");
        lookup.remember(known);
        assertNull(lookup.byName("OldName"));
        assertSame(known, lookup.byName("NEWNAME"));
        assertEquals(1, scans.get());
    }
}
