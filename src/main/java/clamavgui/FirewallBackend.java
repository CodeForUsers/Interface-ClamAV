package clamavgui;

import java.io.IOException;
import java.util.List;

interface FirewallBackend {
    FirewallStatus status() throws IOException;

    List<FirewallRule> listInbound() throws IOException;

    void add(FirewallRule rule) throws IOException;

    void remove(FirewallRule rule) throws IOException;
}