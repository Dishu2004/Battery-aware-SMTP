package smtp.common;

/**
 * Five formally defined energy transmission modes.
 * Each mode maps to a specific battery range and server delivery behaviour.
 * This is the core finite state machine of the invention.
 */
public enum EnergyMode {

    FULL     ("Battery > 50%",           "Complete email delivered — no changes"),
    COMPRESS ("Battery 20-50%",          "Body compressed using ZLIB — attachments zipped"),
    DEFER    ("Battery 10-20%",          "Text body only — attachment queued on server"),
    PREVIEW  ("Battery 5-10% or Roaming","Subject + sender + first 200 chars only"),
    CRITICAL ("Battery < 5%",            "Notification only — full email held in queue");

    public final String trigger;
    public final String serverAction;

    EnergyMode(String trigger, String serverAction) {
        this.trigger      = trigger;
        this.serverAction = serverAction;
    }
}