package clamavgui;

record FirewallRule(String name, int portFrom, int portTo, String protocol, String action, boolean removable) {
}
