package com.pixelspark.freebuds;

/**
 * Connection state machine, single source of truth for the UI.
 * Pure logic (no Android deps) so it is unit-testable on the JVM.
 *
 * IDLE --connect--> CONNECTING --socket open--> CONNECTED
 * CONNECTING --fail/cancel--> IDLE / DISCONNECTING
 * CONNECTED --manual disconnect--> DISCONNECTING --reader exits--> IDLE
 * CONNECTED --link lost (EOF/error/ACL)--> IDLE
 */
public enum ConnState {
    IDLE, CONNECTING, CONNECTED, DISCONNECTING;

    public boolean canGoTo(ConnState next) {
        if (next == this) return false;
        switch (this) {
            case IDLE:
                return next == CONNECTING;
            case CONNECTING:
                return next == CONNECTED || next == DISCONNECTING || next == IDLE;
            case CONNECTED:
                return next == DISCONNECTING || next == IDLE;
            case DISCONNECTING:
                return next == IDLE;
            default:
                return false;
        }
    }

    public String labelEn() {
        switch (this) {
            case CONNECTING: return "Connecting";
            case CONNECTED: return "Connected";
            case DISCONNECTING: return "Disconnecting";
            default: return "Disconnected";
        }
    }

    public String labelFa() {
        switch (this) {
            case CONNECTING: return "در حال اتصال";
            case CONNECTED: return "متصل";
            case DISCONNECTING: return "در حال قطع اتصال";
            default: return "قطع";
        }
    }
}
