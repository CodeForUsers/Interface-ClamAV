package clamavgui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

class MemoryFirewall implements FirewallBackend {
    private final List<FirewallRule> rules = new ArrayList<>();
    private boolean failNext;

    @Override
    public FirewallStatus status() {
        return FirewallStatus.READY;
    }

    @Override
    public List<FirewallRule> listInbound() {
        return List.copyOf(rules);
    }

    @Override
    public void add(FirewallRule rule) throws IOException {
        if (failNext) {
            failNext = false;
            throw new IOException("simulated write failure");
        }
        rules.add(rule);
    }

    @Override
    public void remove(FirewallRule rule) throws IOException {
        if (failNext) {
            failNext = false;
            throw new IOException("simulated write failure");
        }
        rules.remove(rule);
    }

    void failNextWrite() {
        failNext = true;
    }
}