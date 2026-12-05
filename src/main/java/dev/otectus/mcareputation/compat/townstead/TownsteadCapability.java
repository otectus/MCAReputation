package dev.otectus.mcareputation.compat.townstead;

/**
 * The parts of Townstead's public {@code api.v1} surface this mod reports on at server start and in
 * {@code /mcareputation debug townstead}. Each is probed on its own, so one missing facade never hides
 * the others.
 */
public enum TownsteadCapability {

    /** {@code villages()}: exact dimension-and-id village reads, buildings and spirit. */
    VILLAGE_QUERIES("village queries"),

    /** {@code events().subscribe}: the committed-change feed, used here for diagnostics only. */
    EVENTS("events"),

    /** {@code settings()} (API revision 2): the world's effective Switchboard state. */
    SETTINGS("world settings"),

    /** {@code chronicles()}: reachable for reads; the projection of Reputation incidents stays Townstead's. */
    CHRONICLES("Chronicles"),

    /** {@code politics()} (API revision 2): read-only political identity and authority. */
    POLITICS("politics"),

    /**
     * A Standing entry in Townstead's own dialogue screen. Never offered against 0.8.0: its {@code api.v1}
     * has no dialogue action or speaker hook, and replacing its screen is not safe (see {@code docs/TOWNSTEAD.md}).
     */
    CLIENT_UI("dialogue Standing entry");

    private final String label;

    TownsteadCapability(String label) {
        this.label = label;
    }

    /** The operator-facing name. */
    public String label() {
        return label;
    }
}
