package smtp.client;

import smtp.common.*;

import java.io.*;
import java.net.*;
import java.util.function.Consumer;

/**
 * Energy-Aware SMTP Client.
 *
 * Connects to the SMTPServer and demonstrates the full protocol flow:
 * 1. EHLO — checks if server is ENERGY-AWARE
 * 2. DEVICE-STATE — sends battery/network/roaming with HMAC token
 * 3. MAIL FROM / RCPT TO / DATA — sends the email
 *
 * Uses only Java standard library — no external SMTP library needed.
 */
public class SMTPClient {

    private final String host;
    private final int    port;

    private Consumer<String> logCallback;

    public SMTPClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    public void setLogCallback(Consumer<String> cb) {
        this.logCallback = cb;
    }

    /**
     * Send an email with device state declared.
     * This is the core method demonstrating the invention.
     */
    public ClientResult sendEmail(DeviceState state, EmailMessage email)
            throws IOException {

        log("Connecting to " + host + ":" + port + "...");

        try (
            Socket socket = new Socket(host, port);
            BufferedReader  in  = new BufferedReader(
                                    new InputStreamReader(socket.getInputStream()));
            PrintWriter     out = new PrintWriter(socket.getOutputStream(), true)
        ) {
            // ── Read greeting ──
            String greeting = in.readLine();
            log("S: " + greeting);

            boolean energyAware = false;
            EnergyMode agreedMode = EnergyMode.FULL;
            String sessionToken = "";

            // ── EHLO ──
            send(out, "EHLO mobile-client.example.com");
            String response;
            while ((response = in.readLine()) != null) {
                log("S: " + response);
                if (response.contains("ENERGY-AWARE")) energyAware = true;
                if (!response.startsWith("250-")) break; // last EHLO line
            }

            log("\nServer is ENERGY-AWARE: " + energyAware);

            // ── Send DEVICE-STATE if server supports it ──
            if (energyAware && state != null) {
                log("\nSending DEVICE-STATE command...");
                log("C: " + state.toCommandLine());
                send(out, state.toCommandLine());

                // Read server's energy response lines
                while ((response = in.readLine()) != null) {
                    log("S: " + response);
                    if (response.contains("ENERGY-MODE:")) {
                        String modeName = response.split("ENERGY-MODE:")[1].trim();
                        try { agreedMode = EnergyMode.valueOf(modeName); }
                        catch (Exception ignored) {}
                    }
                    if (response.contains("SESSION-TOKEN:")) {
                        sessionToken = response.split("SESSION-TOKEN:")[1].trim();
                    }
                    if (!response.startsWith("250")) break;
                    // stop after final 250 line
                    if (!response.startsWith("250-")) break;
                }
                log("\nAgreed energy mode: " + agreedMode.name());
                log("Trigger: " + agreedMode.trigger);
                log("Expected action: " + agreedMode.serverAction);
            }

            // ── MAIL FROM ──
            send(out, "MAIL FROM:<" + email.from + ">");
            response = in.readLine(); log("S: " + response);

            // ── RCPT TO ──
            send(out, "RCPT TO:<" + email.to + ">");
            response = in.readLine(); log("S: " + response);

            // ── DATA ──
            send(out, "DATA");
            response = in.readLine(); log("S: " + response);

            // ── Email headers ──
            send(out, "From: " + email.from);
            send(out, "To: "   + email.to);
            send(out, "Subject: " + email.subject);
            send(out, "");  // blank line = start of body

            // ── Body ──
            send(out, email.body);

            // ── Attachment (simulated as tagged text block) ──
            if (email.hasAttachment()) {
                send(out, "ATTACHMENT:" + email.attachmentName);
                // Simulate attachment content as repeated bytes
                send(out, new String(email.attachmentData));
            }

            // ── End of data ──
            send(out, ".");
            response = in.readLine(); log("S: " + response);

            // ── QUIT ──
            send(out, "QUIT");
            response = in.readLine(); log("S: " + response);

            log("\nEmail sent successfully in " + agreedMode.name() + " mode.");
            return new ClientResult(agreedMode, sessionToken, energyAware);
        }
    }

    private void send(PrintWriter out, String line) {
        out.println(line);
        if (!line.startsWith("ATTACHMENT:") && line.length() < 200) {
            log("C: " + line);
        } else if (line.startsWith("ATTACHMENT:")) {
            log("C: " + line);
        }
    }

    private void log(String msg) {
        String timestamped = String.format("[%tT] %s", new java.util.Date(), msg);
        System.out.println(timestamped);
        if (logCallback != null) logCallback.accept(timestamped);
    }

    // ── Result ────────────────────────────────────────────────────────────────

    public static class ClientResult {
        public final EnergyMode agreedMode;
        public final String     sessionToken;
        public final boolean    serverWasEnergyAware;

        ClientResult(EnergyMode mode, String token, boolean aware) {
            this.agreedMode           = mode;
            this.sessionToken         = token;
            this.serverWasEnergyAware = aware;
        }
    }
}