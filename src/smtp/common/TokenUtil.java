package smtp.common;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * Generates and verifies HMAC-SHA256 tokens for DEVICE-STATE security.
 * Uses only Java standard library — zero external dependency.
 *
 * The token signs: deviceId + battery + network + roaming + timestamp
 * This prevents:
 *   - Faking a low battery reading to get reduced delivery
 *   - Replay attacks (timestamp included and checked)
 */
public class TokenUtil {

    // Shared secret between client and server — in production, per-device secret
    public static final String SHARED_SECRET = "SmtpEnergyInvention2026SecretKey";

    // Tokens older than 60 seconds are rejected (replay prevention)
    private static final long MAX_AGE_MS = 60_000L;

    /**
     * Generate an HMAC-SHA256 token for the given device state parameters.
     */
    public static String generate(String deviceId, int battery,
                                  String network, boolean roaming, long timestamp) {
        try {
            String message = deviceId + battery + network + roaming + timestamp;
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                SHARED_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] hash = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("Token generation failed: " + e.getMessage());
        }
    }

    /**
     * Verify a token received in a DEVICE-STATE command.
     * Returns true only if signature matches AND timestamp is fresh.
     */
    public static boolean verify(DeviceState state) {
        // Check timestamp freshness first
        long age = System.currentTimeMillis() - state.timestamp;
        if (Math.abs(age) > MAX_AGE_MS) {
            return false;  // replay attack or stale token
        }
        // Recompute expected token
        String expected = generate(state.deviceId, state.battery,
                state.network, state.roaming, state.timestamp);
        return expected.equalsIgnoreCase(state.token);
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}