package smtp.common;

/**
 * Represents the energy state declared by the mobile client
 * inside the SMTP DEVICE-STATE command.
 */
public class DeviceState {

    public final String deviceId;
    public final int    battery;      // 0-100
    public final String network;      // "strong" | "normal" | "weak"
    public final boolean roaming;
    public final long   timestamp;    // UTC millis — used for replay prevention
    public final String token;        // HMAC-SHA256 hex token

    public DeviceState(String deviceId, int battery, String network,
                       boolean roaming, long timestamp, String token) {
        this.deviceId  = deviceId;
        this.battery   = battery;
        this.network   = network;
        this.roaming   = roaming;
        this.timestamp = timestamp;
        this.token     = token;
    }

    /**
     * Serialises to the SMTP command line format.
     * Example: DEVICE-STATE battery=15 network=weak roaming=true
     *          ts=1711500000000 token=a3f9b2... id=phone-001
     */
    public String toCommandLine() {
        return String.format(
            "DEVICE-STATE battery=%d network=%s roaming=%b ts=%d token=%s id=%s",
            battery, network, roaming, timestamp, token, deviceId);
    }

    /** Parse a DEVICE-STATE command line back into a DeviceState object. */
    public static DeviceState parse(String line) {
        try {
            String[] parts = line.trim().split("\\s+");
            // parts[0] = "DEVICE-STATE"
            int     battery   = 50;
            String  network   = "normal";
            boolean roaming   = false;
            long    timestamp = 0L;
            String  token     = "";
            String  deviceId  = "unknown";

            for (int i = 1; i < parts.length; i++) {
                String[] kv = parts[i].split("=", 2);
                if (kv.length < 2) continue;
                switch (kv[0]) {
                    case "battery"  -> battery   = Integer.parseInt(kv[1]);
                    case "network"  -> network   = kv[1];
                    case "roaming"  -> roaming   = Boolean.parseBoolean(kv[1]);
                    case "ts"       -> timestamp = Long.parseLong(kv[1]);
                    case "token"    -> token     = kv[1];
                    case "id"       -> deviceId  = kv[1];
                }
            }
            return new DeviceState(deviceId, battery, network, roaming, timestamp, token);
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    public String toString() {
        return String.format("[DeviceState id=%s battery=%d%% network=%s roaming=%b]",
                deviceId, battery, network, roaming);
    }
}