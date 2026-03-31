package smtp.server;

import smtp.common.EmailMessage;
import smtp.common.EnergyMode;

import java.io.ByteArrayOutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * Adaptive Delivery Engine.
 *
 * Takes an email and an energy mode and produces a DeliveryResult
 * describing exactly what was sent and what was queued.
 *
 * This is what makes the invention work — the server changes its
 * behaviour based on verified device energy state.
 */
public class AdaptiveDelivery {

    private final SessionStore store;

    public AdaptiveDelivery(SessionStore store) {
        this.store = store;
    }

    public DeliveryResult deliver(String deviceId, EmailMessage email, EnergyMode mode) {
        return switch (mode) {
            case FULL     -> deliverFull(deviceId, email);
            case COMPRESS -> deliverCompressed(deviceId, email);
            case DEFER    -> deliverDeferred(deviceId, email);
            case PREVIEW  -> deliverPreview(deviceId, email);
            case CRITICAL -> deliverCritical(deviceId, email);
        };
    }

    // ── FULL — complete delivery, no changes ──────────────────────────────────
    private DeliveryResult deliverFull(String deviceId, EmailMessage email) {
        int bytesSent = email.totalSizeBytes();
        return new DeliveryResult(
            EnergyMode.FULL,
            "DELIVERED COMPLETE",
            "Subject: " + email.subject + "\n" +
            "From: "    + email.from    + "\n" +
            "Body: "    + email.body    + "\n" +
            (email.hasAttachment()
                ? "Attachment: " + email.attachmentName +
                  " (" + email.attachmentData.length + " bytes) INCLUDED"
                : "No attachment"),
            bytesSent, 0
        );
    }

    // ── COMPRESS — zlib compress body, zip attachment ─────────────────────────
    private DeliveryResult deliverCompressed(String deviceId, EmailMessage email) {
        byte[] compressedBody = compress(email.body.getBytes());
        int bytesSent = compressedBody.length;
        int saved     = email.body.length() - compressedBody.length;

        StringBuilder sb = new StringBuilder();
        sb.append("Subject: ").append(email.subject).append("\n");
        sb.append("From: ").append(email.from).append("\n");
        sb.append("Body: [COMPRESSED] original=").append(email.body.length())
          .append("B compressed=").append(compressedBody.length).append("B\n");

        if (email.hasAttachment()) {
            byte[] compAtt = compress(email.attachmentData);
            bytesSent += compAtt.length;
            saved     += email.attachmentData.length - compAtt.length;
            sb.append("Attachment: ").append(email.attachmentName)
              .append(" [COMPRESSED] original=").append(email.attachmentData.length)
              .append("B compressed=").append(compAtt.length).append("B INCLUDED");
        }

        return new DeliveryResult(EnergyMode.COMPRESS, "DELIVERED COMPRESSED",
                sb.toString(), bytesSent, saved);
    }

    // ── DEFER — body only, attachment queued ─────────────────────────────────
    private DeliveryResult deliverDeferred(String deviceId, EmailMessage email) {
        int bytesSent = email.body.length();
        int saved     = email.hasAttachment() ? email.attachmentData.length : 0;

        if (email.hasAttachment()) {
            store.queueAttachment(deviceId, email.subject,
                    email.attachmentName, email.attachmentData);
        }

        String content =
            "Subject: " + email.subject + "\n" +
            "From: "    + email.from    + "\n" +
            "Body: "    + email.body    + "\n" +
            (email.hasAttachment()
                ? "Attachment: " + email.attachmentName +
                  " QUEUED ON SERVER — will auto-deliver when battery recovers"
                : "No attachment");

        return new DeliveryResult(EnergyMode.DEFER, "BODY DELIVERED / ATTACHMENT QUEUED",
                content, bytesSent, saved);
    }

    // ── PREVIEW — subject + sender + first 200 chars ──────────────────────────
    private DeliveryResult deliverPreview(String deviceId, EmailMessage email) {
        String preview = email.body.length() > 200
                ? email.body.substring(0, 200) + "..."
                : email.body;
        int bytesSent = email.subject.length() + email.from.length() + preview.length();
        int saved     = email.totalSizeBytes() - bytesSent;

        // Queue everything for later delivery
        if (email.hasAttachment()) {
            store.queueAttachment(deviceId, email.subject,
                    email.attachmentName, email.attachmentData);
        }
        store.queueFullEmail(deviceId, email);

        String content =
            "Subject: " + email.subject + "\n" +
            "From: "    + email.from    + "\n" +
            "Preview: " + preview       + "\n" +
            "[Full body and attachments queued — auto-delivered on battery recovery]";

        return new DeliveryResult(EnergyMode.PREVIEW, "PREVIEW ONLY DELIVERED",
                content, bytesSent, saved);
    }

    // ── CRITICAL — notification only, everything queued ───────────────────────
    private DeliveryResult deliverCritical(String deviceId, EmailMessage email) {
        store.queueFullEmail(deviceId, email);
        if (email.hasAttachment()) {
            store.queueAttachment(deviceId, email.subject,
                    email.attachmentName, email.attachmentData);
        }

        int bytesSent = 80; // just the notification header
        int saved     = email.totalSizeBytes() - bytesSent;

        String content =
            "NOTIFICATION: New email from " + email.from + "\n" +
            "Subject: " + email.subject + "\n" +
            "[BATTERY CRITICAL — Complete email queued on server]\n" +
            "[Charge your device — full email will auto-deliver when battery > 10%]";

        return new DeliveryResult(EnergyMode.CRITICAL, "NOTIFICATION ONLY",
                content, bytesSent, saved);
    }

    // ── ZLIB compression (Java standard library) ──────────────────────────────
    private byte[] compress(byte[] data) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION);
            try (DeflaterOutputStream dos = new DeflaterOutputStream(bos, deflater)) {
                dos.write(data);
            }
            deflater.end();
            return bos.toByteArray();
        } catch (Exception e) {
            return data; // fallback to uncompressed
        }
    }

    // ── Result class ──────────────────────────────────────────────────────────

    public static class DeliveryResult {
        public final EnergyMode mode;
        public final String     status;
        public final String     deliveredContent;
        public final int        bytesSent;
        public final int        bytesSaved;

        DeliveryResult(EnergyMode mode, String status,
                       String deliveredContent, int bytesSent, int bytesSaved) {
            this.mode             = mode;
            this.status           = status;
            this.deliveredContent = deliveredContent;
            this.bytesSent        = bytesSent;
            this.bytesSaved       = bytesSaved;
        }
    }
}