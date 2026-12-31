package clamavgui;

import java.util.ArrayList;
import java.util.List;

final class PortRuleForm {
    private PortRuleForm() {
    }

    static List<FirewallRule> parse(String name, String portFrom, String portTo, String protocol, String action) {
        String trimmedName = name == null ? "" : name.trim();
        if (trimmedName.isEmpty()) {
            throw new IllegalArgumentException("error.portRuleName");
        }
        int from = parsePort(portFrom);
        int to = parsePort(portTo);
        if (to < from) {
            throw new IllegalArgumentException("error.portRuleRange");
        }
        String proto = protocol == null ? "" : protocol.trim();
        if (!"TCP".equals(proto) && !"UDP".equals(proto) && !"BOTH".equals(proto)) {
            throw new IllegalArgumentException("error.portRuleProtocol");
        }
        String act = action == null ? "" : action.trim();
        if (!"ALLOW".equals(act) && !"BLOCK".equals(act)) {
            throw new IllegalArgumentException("error.portRuleAction");
        }
        List<FirewallRule> rules = new ArrayList<>();
        if ("BOTH".equals(proto)) {
            rules.add(new FirewallRule(trimmedName, from, to, "TCP", act, true));
            rules.add(new FirewallRule(trimmedName, from, to, "UDP", act, true));
        } else {
            rules.add(new FirewallRule(trimmedName, from, to, proto, act, true));
        }
        return List.copyOf(rules);
    }

    private static int parsePort(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("error.portRulePort");
        }
        try {
            int port = Integer.parseInt(raw.trim());
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("error.portRulePort");
            }
            return port;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("error.portRulePort");
        }
    }
}
