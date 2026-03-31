package smtp.server;

import smtp.common.EnergyMode;
import smtp.common.EmailMessage;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory session and queue store.
 * Stores: device energy mode, queued attachments, queued full emails.
 *
 * In a production system this would use SQLite or Redis.
 * For the patent demo, in-memory is sufficient and requires zero dependencies.
 */
public class SessionStore {

    // Maps deviceId -> current energy mode
    private final Map<String, EnergyMode> sessionModes = new ConcurrentHashMap<>();

    // Maps deviceId -> list of queued attachment records
    private final Map<String, List<QueuedItem>> attachmentQueue = new ConcurrentHashMap<>();

    // Maps deviceId -> list of fully queued emails (CRITICAL mode)
    private final Map<String, List<EmailMessage>> emailQueue = new ConcurrentHashMap<>();

    // Audit log — every delivery decision recorded
    private final List<AuditRecord> auditLog = Collections.synchronizedList(new ArrayList<>());

    // ── Session mode ──────────────────────────────────────────────────────────

    public void saveMode(String deviceId, EnergyMode mode) {
        sessionModes.put(deviceId, mode);
        log(deviceId, "MODE_SET", mode.name());
    }

    public EnergyMode getMode(String deviceId) {
        return sessionModes.getOrDefault(deviceId, EnergyMode.FULL);
    }

    // ── Attachment queue ──────────────────────────────────────────────────────

    public void queueAttachment(String deviceId, String emailSubject,
                                 String attachmentName, byte[] data) {
        attachmentQueue
            .computeIfAbsent(deviceId, k -> new ArrayList<>())
            .add(new QueuedItem(emailSubject, attachmentName, data));
        log(deviceId, "ATTACHMENT_QUEUED",
                attachmentName + " (" + data.length + " bytes)");
    }

    public List<QueuedItem> drainAttachments(String deviceId) {
        List<QueuedItem> items = attachmentQueue.remove(deviceId);
        if (items != null && !items.isEmpty()) {
            log(deviceId, "ATTACHMENTS_DELIVERED", items.size() + " item(s)");
        }
        return items != null ? items : Collections.emptyList();
    }

    public boolean hasQueuedAttachments(String deviceId) {
        List<QueuedItem> q = attachmentQueue.get(deviceId);
        return q != null && !q.isEmpty();
    }

    // ── Full email queue (CRITICAL mode) ──────────────────────────────────────

    public void queueFullEmail(String deviceId, EmailMessage email) {
        emailQueue
            .computeIfAbsent(deviceId, k -> new ArrayList<>())
            .add(email);
        log(deviceId, "FULL_EMAIL_QUEUED", email.subject);
    }

    public List<EmailMessage> drainEmails(String deviceId) {
        List<EmailMessage> items = emailQueue.remove(deviceId);
        if (items != null && !items.isEmpty()) {
            log(deviceId, "FULL_EMAILS_DELIVERED", items.size() + " email(s)");
        }
        return items != null ? items : Collections.emptyList();
    }

    public boolean hasQueuedEmails(String deviceId) {
        List<EmailMessage> q = emailQueue.get(deviceId);
        return q != null && !q.isEmpty();
    }

    // ── Audit log ─────────────────────────────────────────────────────────────

    private void log(String deviceId, String action, String detail) {
        auditLog.add(new AuditRecord(System.currentTimeMillis(), deviceId, action, detail));
    }

    public List<AuditRecord> getAuditLog() {
        return Collections.unmodifiableList(auditLog);
    }

    // ── Inner classes ─────────────────────────────────────────────────────────

    public static class QueuedItem {
        public final String emailSubject;
        public final String attachmentName;
        public final byte[] data;

        QueuedItem(String emailSubject, String attachmentName, byte[] data) {
            this.emailSubject   = emailSubject;
            this.attachmentName = attachmentName;
            this.data           = data;
        }
    }

    public static class AuditRecord {
        public final long   timestamp;
        public final String deviceId;
        public final String action;
        public final String detail;

        AuditRecord(long timestamp, String deviceId, String action, String detail) {
            this.timestamp = timestamp;
            this.deviceId  = deviceId;
            this.action    = action;
            this.detail    = detail;
        }

        @Override
        public String toString() {
            return String.format("[%tT] %-12s %-25s %s",
                    new Date(timestamp), deviceId, action, detail);
        }
    }
}