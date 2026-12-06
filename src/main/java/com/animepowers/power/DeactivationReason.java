package com.animepowers.power;

/** Warum eine aktive Power beendet wird. Steuert z.B. ob Cooldown, Sound und Landeschutz gelten. */
public enum DeactivationReason {
    /** Der Spieler hat die Aktivierungstaste erneut gedrueckt. */
    PLAYER(false),
    /** Der Spieler hat im Power Wheel eine andere Power gewaehlt. */
    SWITCH(false),
    /** Der Spieler ist in den Zuschauermodus gewechselt. */
    SPECTATOR(false),
    /** Die Power hat ihren Zweck erfuellt und beendet sich selbst (z.B. Rasengan hat getroffen). */
    COMPLETED(false),
    /** Die Power ist von selbst abgelaufen (z.B. Rasengan hat nach 10 Sekunden nichts getroffen). */
    EXPIRED(false),
    /** Der Spieler ist gestorben (Zustand wird verworfen). */
    DEATH(true),
    /** Der Spieler hat den Server verlassen (Zustand wird verworfen). */
    LOGOUT(true);

    private final boolean quiet;

    DeactivationReason(boolean quiet) {
        this.quiet = quiet;
    }

    /**
     * Ein "stilles" Ende: kein Cooldown, keine Sounds, kein Landeschutz.
     * Nur aufraeumen, der Zustand des Spielers wird danach ohnehin verworfen.
     */
    public boolean isQuiet() {
        return quiet;
    }
}
