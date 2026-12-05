package dev.otectus.mcareputation.compat.townstead;

import java.util.Optional;

/**
 * The committed Townstead changes this mod saw this session, from the {@code api.v1} event feed.
 *
 * <p>Diagnostics only: nothing is recorded, paid or replayed from these. Their use is the comparison
 * with {@link TownsteadIntake}: Townstead credits a building or spirit change to whoever reported it, and
 * a change nobody reported is nobody's deed, so more upward changes than deeds received is expected, not
 * a fault. Fixed-size counters and one bounded description of the latest event.
 *
 * @param lastEvent short operator-facing description of the most recent event, at most 160 characters
 */
public record TownsteadObservations(long buildingsEstablished, long buildingsUpgraded, long buildingTierUps,
                                    long buildingsRemoved, long spiritChanges, long spiritTierUps,
                                    long settingsChanges, Optional<String> lastEvent, long lastEventGameTime) {

    public static final TownsteadObservations NONE = new TownsteadObservations(0, 0, 0, 0, 0, 0, 0,
            Optional.empty(), -1L);

    public TownsteadObservations {
        lastEvent = lastEvent == null ? Optional.empty()
                : lastEvent.map(text -> text.length() > 160 ? text.substring(0, 160) : text);
    }

    /** Changes Townstead 0.8.0 would credit as a deed had a player reported them. */
    public long creditableChanges() {
        return buildingsEstablished + buildingTierUps + spiritTierUps;
    }
}
