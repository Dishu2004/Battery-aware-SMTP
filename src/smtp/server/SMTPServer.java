package smtp.server;

import smtp.common.*;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Energy-Aware SMTP Server.
 *
 * This is a complete custom SMTP server built from scratch using only
 * Java standard library (ServerSocket, threads) — no external libraries.
 *
 * New commands added to standard SMTP:
 *   - ENERGY-AWARE advertised in EHLO response
 *   - DEVICE-STATE battery=X network=Y roaming=Z ts=T token=H id=I
 *   - SERVER-STATE (bidirectional — server sends its own load info)
 *
 * Standard commands supported:
 *   EHLO, MAIL FROM, RCPT TO, DATA, QUIT, RSET, NOOP
 */
public class SMTPServer {

    private final int            port;
    private final SessionStore   store;
    private final ModeSelector   selector;
    private final AdaptiveDelivery delivery;
    private       ServerSocket   serverSocket;
    private       boolean        running;
    private final ExecutorService threadPool;

    // Callback so GUI can receive server log lines
    private Consumer<String> logCallback;

    // Callback so GUI can receive delivery results
    private Consumer<AdaptiveDelivery.DeliveryResult> resultCallback;

    // All emails ever delivered (for inbox display)
    private final List<InboxItem> inbox = Collections.synchronizedList(new ArrayList<>());

    public SMTPServer(int port) {
        this.port      = port;
        this.store     = new SessionStore();
        this.selector  = new ModeSelector();
        this.delivery  = new AdaptiveDelivery(store);
        this.threadPool= Executors.newCachedThreadPool();
    }

    public void setLogCallback(Consumer<String> cb)    { this.logCallback  = cb; }
    public void setResultCallback(Consumer<AdaptiveDelivery.DeliveryResult> cb) {
        this.resultCallback = cb;
    }
    public SessionStore   getStore()  { return store;  }
    public List<InboxItem> getInbox() { return inbox;  }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running      = true;
        log("=== Energy-Aware SMTP Server started on port " + port + " ===");
        log("Waiting for connections...");

        threadPool.submit(() -> {
            while (running) {
                try {
                    Socket client = serverSocket.accept();
                    threadPool.submit(() -> handleClient(client));
                } catch (IOException e) {
                    if (running) log("Accept error: " + e.getMessage());
                }
            }
        });
    }

    public void stop() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (IOException ignored) {}
        threadPool.shutdown();
        log("=== Server stopped ===");
    }

    // ── Handle one SMTP client connection ────────────────────────────────────
    private void handleClient(Socket socket) {
        String clientAddr = socket.getInetAddress().getHostAddress();
        log("--- New connection from " + clientAddr + " ---");

        // Per-session state
        String[]          from       = {null};
        String[]          to         = {null};
        DeviceState[]     deviceState= {null};
        EnergyMode[]      mode       = {EnergyMode.FULL};
        boolean[]         verified   = {false};

        try (
            BufferedReader  in  = new BufferedReader(
                                    new InputStreamReader(socket.getInputStream()));
            PrintWriter     out = new PrintWriter(
                                    socket.getOutputStream(), true)
        ) {
            // ── Greeting ──
            send(out, "220 energy-aware-smtp-server ESMTP EnergyAware/1.0");

            String line;
            boolean inData = false;
            StringBuilder emailData = new StringBuilder();

            while ((line = in.readLine()) != null) {
                String upper = line.trim().toUpperCase();
                log("C: " + line);

                // ── DATA mode — collect email body ──
                if (inData) {
                    if (line.equals(".")) {
                        inData = false;
                        // Parse and deliver the email
                        EmailMessage email = parseEmail(emailData.toString(),
                                from[0], to[0]);
                        processDelivery(deviceState[0], mode[0], verified[0],
                                email, out, socket);
                        emailData.setLength(0);
                    } else {
                        emailData.append(line).append("\n");
                    }
                    continue;
                }

                // ── Standard SMTP commands ──
                if (upper.startsWith("EHLO") || upper.startsWith("HELO")) {
                    String domain = line.substring(4).trim();
                    send(out, "250-energy-smtp-server Hello " + domain);
                    send(out, "250-ENERGY-AWARE");          // OUR INVENTION
                    send(out, "250-SIZE 52428800");
                    send(out, "250-8BITMIME");
                    send(out, "250 OK");
                    log("S: Advertised ENERGY-AWARE capability");

                    // Check if device has pending queued items from prior session
                    checkAndDeliverQueued("default-device", out);

                } else if (upper.startsWith("DEVICE-STATE")) {
                    // ── OUR NEW COMMAND ──────────────────────────────────
                    log("S: Processing DEVICE-STATE command...");
                    DeviceState ds = DeviceState.parse(line);

                    if (ds == null) {
                        send(out, "500 DEVICE-STATE parse error");
                        continue;
                    }

                    deviceState[0] = ds;
                    log("S: Received " + ds);

                    // Verify HMAC token
                    boolean valid = TokenUtil.verify(ds);
                    verified[0]   = valid;

                    if (valid) {
                        EnergyMode selected = selector.select(ds);
                        mode[0] = selected;
                        store.saveMode(ds.deviceId, selected);

                        send(out, "250 ENERGY-STATE ACCEPTED");
                        send(out, "250 ENERGY-MODE: " + selected.name());
                        send(out, "250 SESSION-TOKEN: " + generateSessionToken(ds));
                        // Bidirectional: server sends its own state
                        send(out, "250 SERVER-STATE load=normal storage=available");
                        log("S: Token VERIFIED — Mode selected: " + selected.name());
                        log("S: Trigger condition: " + selected.trigger);
                        log("S: Server action: " + selected.serverAction);

                        // Auto-deliver any queued items from previous session
                        checkAndDeliverQueued(ds.deviceId, out);

                    } else {
                        send(out, "250 ENERGY-STATE IGNORED (invalid token)");
                        send(out, "250 ENERGY-MODE: FULL (defaulting to normal delivery)");
                        log("S: Token REJECTED — delivering normally");
                    }

                } else if (upper.startsWith("MAIL FROM")) {
                    from[0] = extractAngle(line);
                    send(out, "250 OK");

                } else if (upper.startsWith("RCPT TO")) {
                    to[0] = extractAngle(line);
                    send(out, "250 OK");

                } else if (upper.equals("DATA")) {
                    send(out, "354 Start mail input; end with <CRLF>.<CRLF>");
                    inData = true;

                } else if (upper.equals("QUIT")) {
                    send(out, "221 Bye");
                    break;

                } else if (upper.equals("RSET")) {
                    from[0] = null; to[0] = null;
                    send(out, "250 OK");

                } else if (upper.equals("NOOP")) {
                    send(out, "250 OK");

                } else {
                    send(out, "500 Unknown command");
                }
            }

        } catch (IOException e) {
            log("Connection error: " + e.getMessage());
        } finally {
            try { socket.close(); } catch (IOException ignored) {}
            log("--- Connection closed ---\n");
        }
    }

    // ── Process email delivery with adaptive engine ───────────────────────────
    private void processDelivery(DeviceState ds, EnergyMode mode,
                                  boolean verified, EmailMessage email,
                                  PrintWriter out, Socket socket) {
        log("\n>>> DELIVERING EMAIL <<<");
        log("Subject: " + email.subject);
        log("Mode: "    + mode.name() + " | Verified: " + verified);

        AdaptiveDelivery.DeliveryResult result =
                delivery.deliver(ds != null ? ds.deviceId : "default", email, mode);

        log("\n--- DELIVERY RESULT ---");
        log("Status: "      + result.status);
        log("Bytes sent: "  + result.bytesSent);
        log("Bytes saved: " + result.bytesSaved);
        log("Content delivered:\n" + result.deliveredContent);
        log("-----------------------\n");

        // Store in inbox
        inbox.add(new InboxItem(email, result, System.currentTimeMillis()));

        // Notify GUI
        if (resultCallback != null) resultCallback.accept(result);

        send(out, "250 OK: Message delivered in " + mode.name() + " mode");
    }

    // ── Auto-deliver queued items when battery recovers ───────────────────────
    private void checkAndDeliverQueued(String deviceId, PrintWriter out) {
        EnergyMode currentMode = store.getMode(deviceId);

        // Only auto-deliver if battery has recovered above DEFER threshold
        if (currentMode == EnergyMode.FULL || currentMode == EnergyMode.COMPRESS) {

            List<SessionStore.QueuedItem> atts = store.drainAttachments(deviceId);
            if (!atts.isEmpty()) {
                log("\n>>> AUTO-DELIVERING " + atts.size() +
                        " QUEUED ATTACHMENT(S) — battery recovered <<<");
                for (SessionStore.QueuedItem item : atts) {
                    log("  Delivering: " + item.attachmentName +
                            " for email: " + item.emailSubject);
                }
            }

            List<EmailMessage> emails = store.drainEmails(deviceId);
            if (!emails.isEmpty()) {
                log("\n>>> AUTO-DELIVERING " + emails.size() +
                        " QUEUED EMAIL(S) <<<");
                for (EmailMessage em : emails) {
                    log("  Delivering full email: " + em.subject);
                }
            }
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void send(PrintWriter out, String line) {
        out.println(line);
        log("S: " + line);
    }

    private void log(String msg) {
        String timestamped = String.format("[%tT] %s", new Date(), msg);
        System.out.println(timestamped);
        if (logCallback != null) logCallback.accept(timestamped);
    }

    private String extractAngle(String line) {
        int s = line.indexOf('<');
        int e = line.indexOf('>');
        if (s >= 0 && e > s) return line.substring(s + 1, e);
        return line.substring(line.indexOf(':') + 1).trim();
    }

    private String generateSessionToken(DeviceState ds) {
        return TokenUtil.generate(ds.deviceId, ds.battery,
                ds.network, ds.roaming, ds.timestamp).substring(0, 16);
    }

    private EmailMessage parseEmail(String raw, String from, String to) {
        String subject = "No Subject";
        StringBuilder body = new StringBuilder();
        String attName = null;
        byte[] attData = null;

        boolean inBody = false;
        boolean inAtt  = false;
        StringBuilder attContent = new StringBuilder();

        for (String line : raw.split("\n")) {
            if (!inBody && line.trim().isEmpty()) {
                inBody = true;
                continue;
            }
            if (!inBody) {
                if (line.toLowerCase().startsWith("subject:")) {
                    subject = line.substring(8).trim();
                }
                continue;
            }
            // Body
            if (line.startsWith("ATTACHMENT:")) {
                inAtt   = true;
                attName = line.substring(11).trim();
                continue;
            }
            if (inAtt) {
                attContent.append(line).append("\n");
            } else {
                body.append(line).append("\n");
            }
        }

        if (attName != null && attContent.length() > 0) {
            attData = attContent.toString().getBytes();
        }

        return new EmailMessage(
            from != null ? from : "unknown@client.com",
            to   != null ? to   : "inbox@server.com",
            subject,
            body.toString().trim(),
            attName, attData
        );
    }

    // ── InboxItem ─────────────────────────────────────────────────────────────

    public static class InboxItem {
        public final EmailMessage email;
        public final AdaptiveDelivery.DeliveryResult result;
        public final long receivedAt;

        InboxItem(EmailMessage email, AdaptiveDelivery.DeliveryResult result, long ts) {
            this.email      = email;
            this.result     = result;
            this.receivedAt = ts;
        }
    }
}