package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class MemoryFirewallTest {
    @Test
    void addAndRemoveUpdateTheListAndAFailedWriteKeepsTheOldList() throws Exception {
        MemoryFirewall firewall = new MemoryFirewall();
        FirewallRule rule = new FirewallRule("Web", 80, 80, "TCP", "ALLOW", true);
        firewall.add(rule);
        assertEquals(1, firewall.listInbound().size());
        firewall.failNextWrite();
        assertThrows(IOException.class, () -> firewall.remove(rule));
        assertEquals(1, firewall.listInbound().size());
        firewall.remove(rule);
        assertTrue(firewall.listInbound().isEmpty());
    }
}