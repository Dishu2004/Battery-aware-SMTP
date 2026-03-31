package smtp.common;

/**
 * Represents a simple email message with optional attachment.
 */
public class EmailMessage {

    public final String from;
    public final String to;
    public final String subject;
    public final String body;
    public final String attachmentName;   // null = no attachment
    public final byte[] attachmentData;   // null = no attachment

    public EmailMessage(String from, String to, String subject,
                        String body, String attachmentName, byte[] attachmentData) {
        this.from           = from;
        this.to             = to;
        this.subject        = subject;
        this.body           = body;
        this.attachmentName = attachmentName;
        this.attachmentData = attachmentData;
    }

    public boolean hasAttachment() {
        return attachmentData != null && attachmentData.length > 0;
    }

    public int totalSizeBytes() {
        int base = (body != null ? body.length() : 0);
        int att  = (attachmentData != null ? attachmentData.length : 0);
        return base + att;
    }
}