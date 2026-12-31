package clamavgui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PortRuleFormTest {
    @Test
    void rejectsEmptyNameAndBadPorts() {
        assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse(" ", "80", "80", "TCP", "ALLOW"));
        assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "0", "0", "TCP", "ALLOW"));
        assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "65536", "65536", "TCP", "ALLOW"));
        assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "90", "80", "TCP", "ALLOW"));
    }

    @Test
    void bothProtocolCreatesTcpAndUdp() {
        List<FirewallRule> rules = PortRuleForm.parse("Web", "80", "80", "BOTH", "ALLOW");
        assertEquals(2, rules.size());
        assertEquals("TCP", rules.get(0).protocol());
        assertEquals("UDP", rules.get(1).protocol());
    }

    @Test
    void singlePortStoresEqualFromAndTo() {
        List<FirewallRule> rules = PortRuleForm.parse("Web", "80", "80", "TCP", "ALLOW");
        assertEquals(1, rules.size());
        FirewallRule rule = rules.get(0);
        assertEquals("Web", rule.name());
        assertEquals(80, rule.portFrom());
        assertEquals(80, rule.portTo());
        assertEquals("TCP", rule.protocol());
        assertEquals("ALLOW", rule.action());
        assertTrue(rule.removable());
    }

    @Test
    void acceptsValidRangeAndBlock() {
        List<FirewallRule> rules = PortRuleForm.parse("Range", "80", "90", "UDP", "BLOCK");
        assertEquals(1, rules.size());
        FirewallRule rule = rules.get(0);
        assertEquals(80, rule.portFrom());
        assertEquals(90, rule.portTo());
        assertEquals("UDP", rule.protocol());
        assertEquals("BLOCK", rule.action());
        assertTrue(rule.removable());
    }

    @Test
    void rejectsNonIntegerPortsAndInvalidProtocolOrAction() {
        assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "abc", "80", "TCP", "ALLOW"));
        assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "80", "80.5", "TCP", "ALLOW"));
        assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "80", "80", "ICMP", "ALLOW"));
        assertThrows(IllegalArgumentException.class, () -> PortRuleForm.parse("Web", "80", "80", "TCP", "DROP"));
    }
}
