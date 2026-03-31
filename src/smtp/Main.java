package smtp;

import smtp.client.SMTPClient;
import smtp.common.*;
import smtp.server.AdaptiveDelivery;
import smtp.server.SMTPServer;
import smtp.server.SessionStore;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.*;
import java.util.List;

/**
 * Energy-Aware SMTP — Patent Demo GUI
 *
 * Main window with three panels:
 *   LEFT  — Client controls (battery slider, network, roaming, compose email)
 *   CENTER— Server log (live SMTP conversation)
 *   RIGHT — Inbox / Delivery results + Audit log
 *
 * Built entirely with Java Swing — zero external UI library.
 */
public class Main extends JFrame {

    // ── Server ──
    private SMTPServer server;
    private static final int PORT = 2525;

    // ── Client panel controls ──
    private JSlider  batterySlider;
    private JLabel   batteryValueLabel;
    private JLabel   modePreviewLabel;
    private JComboBox<String> networkCombo;
    private JCheckBox roamingCheck;
    private JTextField subjectField;
    private JTextArea  bodyArea;
    private JCheckBox  attachCheck;
    private JButton    sendButton;
    private JButton    resetButton;

    // ── Server log ──
    private JTextArea serverLog;

    // ── Results panel ──
    private JTextArea       deliveryResultArea;
    private DefaultTableModel auditTableModel;
    private JLabel          statsLabel;

    // ── Counters for stats ──
    private int totalSent  = 0;
    private int totalSaved = 0;

    public Main() {
        super("Energy-Aware SMTP — Patent Demonstration System");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1200, 780);
        setMinimumSize(new Dimension(1100, 700));
        setLayout(new BorderLayout(5, 5));

        buildTitleBar();
        buildMainPanels();
        buildStatusBar();

        setLocationRelativeTo(null);
        startServer();
    }

    // ── Title bar ─────────────────────────────────────────────────────────────
    private void buildTitleBar() {
        JPanel title = new JPanel(new BorderLayout());
        title.setBackground(new Color(30, 30, 30));
        title.setBorder(new EmptyBorder(8, 14, 8, 14));

        JLabel lbl = new JLabel(
            "Energy-Aware SMTP Negotiation for Adaptive Email Transmission");
        lbl.setForeground(Color.WHITE);
        lbl.setFont(new Font("SansSerif", Font.BOLD, 15));

        JLabel sub = new JLabel("Patent Concept Demonstration  |  Pure Java  |  No External APIs");
        sub.setForeground(new Color(180, 180, 180));
        sub.setFont(new Font("SansSerif", Font.PLAIN, 11));

        JPanel text = new JPanel(new GridLayout(2, 1, 0, 2));
        text.setOpaque(false);
        text.add(lbl); text.add(sub);
        title.add(text, BorderLayout.CENTER);
        add(title, BorderLayout.NORTH);
    }

    // ── Three-panel layout ────────────────────────────────────────────────────
    private void buildMainPanels() {
        JSplitPane split1 = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                buildClientPanel(), buildServerLogPanel());
        split1.setDividerLocation(340);

        JSplitPane split2 = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,
                split1, buildResultsPanel());
        split2.setDividerLocation(760);

        add(split2, BorderLayout.CENTER);
    }

    // ── LEFT: Client simulator panel ─────────────────────────────────────────
    private JPanel buildClientPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(new CompoundBorder(
            new TitledBorder(new LineBorder(Color.GRAY), " Mobile Client Simulator "),
            new EmptyBorder(8, 8, 8, 8)));
        panel.setBackground(new Color(248, 248, 248));

        // ── Battery slider ──
        panel.add(sectionLabel("Device Energy State"));
        panel.add(Box.createVerticalStrut(4));

        JPanel battRow = new JPanel(new BorderLayout(4, 0));
        battRow.setOpaque(false);
        battRow.add(new JLabel("Battery:"), BorderLayout.WEST);
        batterySlider = new JSlider(0, 100, 75);
        batterySlider.setMajorTickSpacing(25);
        batterySlider.setMinorTickSpacing(5);
        batterySlider.setPaintTicks(true);
        batterySlider.setPaintLabels(true);
        batterySlider.setOpaque(false);
        battRow.add(batterySlider, BorderLayout.CENTER);
        batteryValueLabel = new JLabel("75%");
        batteryValueLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
        batteryValueLabel.setPreferredSize(new Dimension(38, 20));
        battRow.add(batteryValueLabel, BorderLayout.EAST);
        panel.add(battRow);

        // Mode preview label
        modePreviewLabel = new JLabel("Mode: FULL");
        modePreviewLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        modePreviewLabel.setForeground(new Color(0, 120, 0));
        modePreviewLabel.setBorder(new EmptyBorder(4, 0, 4, 0));
        modePreviewLabel.setAlignmentX(LEFT_ALIGNMENT);
        panel.add(modePreviewLabel);

        // Update label and colour live as slider moves
        batterySlider.addChangeListener(e -> updateModePreview());

        panel.add(Box.createVerticalStrut(6));

        // ── Network ──
        JPanel netRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        netRow.setOpaque(false);
        netRow.add(new JLabel("Network Signal:"));
        networkCombo = new JComboBox<>(new String[]{"strong", "normal", "weak"});
        networkCombo.setSelectedIndex(0);
        networkCombo.addActionListener(e -> updateModePreview());
        netRow.add(networkCombo);
        panel.add(netRow);

        // ── Roaming ──
        JPanel roamRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        roamRow.setOpaque(false);
        roamingCheck = new JCheckBox("Roaming (expensive data)");
        roamingCheck.setOpaque(false);
        roamingCheck.addActionListener(e -> updateModePreview());
        roamRow.add(roamingCheck);
        panel.add(roamRow);

        panel.add(Box.createVerticalStrut(10));
        panel.add(separator());

        // ── Email compose ──
        panel.add(sectionLabel("Compose Email"));
        panel.add(Box.createVerticalStrut(4));

        panel.add(labelFor("From:"));
        JTextField fromField = new JTextField("user@phone.com");
        fromField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        panel.add(fromField);

        panel.add(Box.createVerticalStrut(3));
        panel.add(labelFor("To:"));
        JTextField toField = new JTextField("friend@mail.com");
        toField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        panel.add(toField);

        panel.add(Box.createVerticalStrut(3));
        panel.add(labelFor("Subject:"));
        subjectField = new JTextField("Meeting Tomorrow at 10am");
        subjectField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
        panel.add(subjectField);

        panel.add(Box.createVerticalStrut(3));
        panel.add(labelFor("Message Body:"));
        bodyArea = new JTextArea(4, 20);
        bodyArea.setText("Hi,\n\nPlease join us for the meeting tomorrow at 10am.\n\nRegards,\nSender");
        bodyArea.setLineWrap(true);
        bodyArea.setWrapStyleWord(true);
        bodyArea.setBorder(new LineBorder(Color.LIGHT_GRAY));
        JScrollPane bodyScroll = new JScrollPane(bodyArea);
        bodyScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        panel.add(bodyScroll);

        panel.add(Box.createVerticalStrut(4));
        attachCheck = new JCheckBox("Include attachment (simulated 50KB file)");
        attachCheck.setSelected(true);
        attachCheck.setOpaque(false);
        panel.add(attachCheck);

        panel.add(Box.createVerticalStrut(10));
        panel.add(separator());

        // ── Buttons ──
        sendButton = new JButton("  SEND EMAIL  ");
        sendButton.setBackground(new Color(30, 100, 200));
        sendButton.setForeground(Color.WHITE);
        sendButton.setFont(new Font("SansSerif", Font.BOLD, 13));
        sendButton.setFocusPainted(false);
        sendButton.setAlignmentX(LEFT_ALIGNMENT);
        sendButton.addActionListener(e ->
            sendEmail(fromField.getText(), toField.getText()));
        panel.add(sendButton);

        panel.add(Box.createVerticalStrut(4));

        resetButton = new JButton("Reset Demo");
        resetButton.setAlignmentX(LEFT_ALIGNMENT);
        resetButton.setFocusPainted(false);
        resetButton.addActionListener(e -> resetDemo());
        panel.add(resetButton);

        panel.add(Box.createVerticalGlue());

        // Mode legend
        panel.add(Box.createVerticalStrut(8));
        panel.add(separator());
        panel.add(sectionLabel("Mode Reference"));
        panel.add(Box.createVerticalStrut(3));
        for (EnergyMode m : EnergyMode.values()) {
            JLabel ml = new JLabel(m.name() + " — " + m.trigger);
            ml.setFont(new Font("SansSerif", Font.PLAIN, 10));
            ml.setForeground(modeColor(m));
            panel.add(ml);
        }

        return panel;
    }

    // ── CENTER: Server log ────────────────────────────────────────────────────
    private JPanel buildServerLogPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(new TitledBorder(new LineBorder(Color.GRAY),
            " SMTP Server Log — Live Protocol Conversation "));

        serverLog = new JTextArea();
        serverLog.setEditable(false);
        serverLog.setFont(new Font("Monospaced", Font.PLAIN, 11));
        serverLog.setBackground(new Color(18, 18, 18));
        serverLog.setForeground(new Color(0, 230, 100));
        serverLog.setCaretColor(Color.GREEN);

        JScrollPane scroll = new JScrollPane(serverLog);
        panel.add(scroll, BorderLayout.CENTER);

        JButton clear = new JButton("Clear Log");
        clear.addActionListener(e -> serverLog.setText(""));
        panel.add(clear, BorderLayout.SOUTH);

        return panel;
    }

    // ── RIGHT: Results + Audit ────────────────────────────────────────────────
    private JPanel buildResultsPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 5));
        panel.setBorder(new EmptyBorder(4, 4, 4, 4));

        // Stats bar
        statsLabel = new JLabel("Emails sent: 0  |  Bytes saved: 0");
        statsLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        statsLabel.setBorder(new EmptyBorder(0, 4, 4, 0));
        panel.add(statsLabel, BorderLayout.NORTH);

        // Delivery result area
        JPanel topRight = new JPanel(new BorderLayout());
        topRight.setBorder(new TitledBorder(new LineBorder(Color.GRAY),
            " Last Delivery Result "));
        deliveryResultArea = new JTextArea();
        deliveryResultArea.setEditable(false);
        deliveryResultArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        deliveryResultArea.setBackground(new Color(245, 250, 245));
        deliveryResultArea.setText("Send an email to see the delivery result here.");
        topRight.add(new JScrollPane(deliveryResultArea), BorderLayout.CENTER);

        // Audit log table
        JPanel bottomRight = new JPanel(new BorderLayout());
        bottomRight.setBorder(new TitledBorder(new LineBorder(Color.GRAY),
            " Audit Log — Every Delivery Decision "));
        String[] cols = {"Time", "Device", "Action", "Detail"};
        auditTableModel = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };
        JTable auditTable = new JTable(auditTableModel);
        auditTable.setFont(new Font("Monospaced", Font.PLAIN, 10));
        auditTable.setRowHeight(18);
        auditTable.getColumnModel().getColumn(0).setPreferredWidth(60);
        auditTable.getColumnModel().getColumn(1).setPreferredWidth(80);
        auditTable.getColumnModel().getColumn(2).setPreferredWidth(120);
        auditTable.getColumnModel().getColumn(3).setPreferredWidth(160);
        bottomRight.add(new JScrollPane(auditTable), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
                topRight, bottomRight);
        split.setDividerLocation(320);
        panel.add(split, BorderLayout.CENTER);

        return panel;
    }

    // ── Status bar ────────────────────────────────────────────────────────────
    private void buildStatusBar() {
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 3));
        bar.setBorder(new MatteBorder(1, 0, 0, 0, Color.LIGHT_GRAY));
        bar.setBackground(new Color(240, 240, 240));
        bar.add(new JLabel("Server: localhost:" + PORT));
        bar.add(new JLabel("|"));
        bar.add(new JLabel("Security: HMAC-SHA256 (Java javax.crypto)"));
        bar.add(new JLabel("|"));
        bar.add(new JLabel("Storage: In-memory (patent demo)"));
        bar.add(new JLabel("|"));
        bar.add(new JLabel("Compression: Java zlib (java.util.zip)"));
        add(bar, BorderLayout.SOUTH);
    }

    // ── Start server ──────────────────────────────────────────────────────────
    private void startServer() {
        server = new SMTPServer(PORT);

        // Server log callback — update GUI on EDT
        server.setLogCallback(msg ->
            SwingUtilities.invokeLater(() -> {
                serverLog.append(msg + "\n");
                serverLog.setCaretPosition(serverLog.getDocument().getLength());
            }));

        // Delivery result callback
        server.setResultCallback(result ->
            SwingUtilities.invokeLater(() -> showDeliveryResult(result)));

        try {
            server.start();
            log("Server started on port " + PORT);
        } catch (Exception e) {
            JOptionPane.showMessageDialog(this,
                "Could not start server: " + e.getMessage(),
                "Server Error", JOptionPane.ERROR_MESSAGE);
        }

        // Stop server when window closes
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                if (server != null) server.stop();
            }
        });
    }

    // ── Send email action ─────────────────────────────────────────────────────
    private void sendEmail(String from, String to) {
        int     battery = batterySlider.getValue();
        String  network = (String) networkCombo.getSelectedItem();
        boolean roaming = roamingCheck.isSelected();

        // Build device state with HMAC token
        long   ts    = System.currentTimeMillis();
        String token = TokenUtil.generate("phone-001", battery, network, roaming, ts);
        DeviceState state = new DeviceState(
                "phone-001", battery, network, roaming, ts, token);

        // Build email
        byte[] attachment = null;
        String attName    = null;
        if (attachCheck.isSelected()) {
            // Simulate a ~50KB file
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 1000; i++) {
                sb.append("Attachment line ").append(i)
                  .append(": This is simulated file content for the patent demo.\n");
            }
            attachment = sb.toString().getBytes();
            attName    = "document.txt";
        }

        EmailMessage email = new EmailMessage(
                from, to,
                subjectField.getText(),
                bodyArea.getText(),
                attName, attachment);

        sendButton.setEnabled(false);
        sendButton.setText("Sending...");

        // Run in background thread so GUI stays responsive
        new Thread(() -> {
            try {
                SMTPClient client = new SMTPClient("localhost", PORT);
                client.setLogCallback(msg ->
                    SwingUtilities.invokeLater(() -> {
                        serverLog.append("[CLIENT] " + msg + "\n");
                        serverLog.setCaretPosition(
                            serverLog.getDocument().getLength());
                    }));

                client.sendEmail(state, email);

                SwingUtilities.invokeLater(() -> {
                    totalSent++;
                    sendButton.setEnabled(true);
                    sendButton.setText("  SEND EMAIL  ");
                    refreshAuditLog();
                });

            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    JOptionPane.showMessageDialog(Main.this,
                        "Send error: " + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
                    sendButton.setEnabled(true);
                    sendButton.setText("  SEND EMAIL  ");
                });
            }
        }).start();
    }

    // ── Show delivery result in results panel ─────────────────────────────────
    private void showDeliveryResult(AdaptiveDelivery.DeliveryResult result) {
        totalSaved += result.bytesSaved;
        statsLabel.setText(String.format(
            "Emails sent: %d  |  Total bytes saved: %,d  |  Last mode: %s",
            totalSent + 1, totalSaved, result.mode.name()));

        StringBuilder sb = new StringBuilder();
        sb.append("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n");
        sb.append("STATUS:      ").append(result.status).append("\n");
        sb.append("MODE:        ").append(result.mode.name()).append("\n");
        sb.append("TRIGGER:     ").append(result.mode.trigger).append("\n");
        sb.append("ACTION:      ").append(result.mode.serverAction).append("\n");
        sb.append("BYTES SENT:  ").append(result.bytesSent).append("\n");
        sb.append("BYTES SAVED: ").append(result.bytesSaved).append("\n");
        sb.append("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━\n\n");
        sb.append("DELIVERED CONTENT:\n");
        sb.append(result.deliveredContent);
        deliveryResultArea.setText(sb.toString());
        deliveryResultArea.setCaretPosition(0);
    }

    // ── Refresh audit log table ───────────────────────────────────────────────
    private void refreshAuditLog() {
        if (server == null) return;
        List<SessionStore.AuditRecord> records = server.getStore().getAuditLog();
        auditTableModel.setRowCount(0);
        for (SessionStore.AuditRecord r : records) {
            auditTableModel.addRow(new Object[]{
                String.format("%tT", new java.util.Date(r.timestamp)),
                r.deviceId, r.action, r.detail
            });
        }
        // Scroll to bottom
        int last = auditTableModel.getRowCount() - 1;
        if (last >= 0) {
            // table scroll handled by JScrollPane naturally
        }
    }

    // ── Update mode preview label as slider moves ─────────────────────────────
    private void updateModePreview() {
        int     bat     = batterySlider.getValue();
        String  net     = (String) networkCombo.getSelectedItem();
        boolean roaming = roamingCheck.isSelected();

        batteryValueLabel.setText(bat + "%");

        // Predict mode (same logic as ModeSelector)
        EnergyMode predicted;
        if      (bat < 5)                   predicted = EnergyMode.CRITICAL;
        else if (bat < 10 || roaming)        predicted = EnergyMode.PREVIEW;
        else if (bat < 20)                   predicted = EnergyMode.DEFER;
        else if (bat < 50 || "weak".equals(net)) predicted = EnergyMode.COMPRESS;
        else                                 predicted = EnergyMode.FULL;

        modePreviewLabel.setText("→ Mode: " + predicted.name() +
                "  (" + predicted.serverAction + ")");
        modePreviewLabel.setForeground(modeColor(predicted));

        // Battery level colour on slider
        if      (bat < 10)  batteryValueLabel.setForeground(new Color(200, 0, 0));
        else if (bat < 20)  batteryValueLabel.setForeground(new Color(220, 120, 0));
        else if (bat < 50)  batteryValueLabel.setForeground(new Color(180, 160, 0));
        else                batteryValueLabel.setForeground(new Color(0, 150, 0));
    }

    // ── Reset demo ────────────────────────────────────────────────────────────
    private void resetDemo() {
        batterySlider.setValue(75);
        networkCombo.setSelectedIndex(0);
        roamingCheck.setSelected(false);
        subjectField.setText("Meeting Tomorrow at 10am");
        bodyArea.setText(
            "Hi,\n\nPlease join us for the meeting tomorrow at 10am.\n\nRegards,\nSender");
        attachCheck.setSelected(true);
        serverLog.setText("");
        deliveryResultArea.setText("Send an email to see the delivery result here.");
        auditTableModel.setRowCount(0);
        totalSent  = 0;
        totalSaved = 0;
        statsLabel.setText("Emails sent: 0  |  Bytes saved: 0");
        updateModePreview();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Color modeColor(EnergyMode m) {
        return switch (m) {
            case FULL     -> new Color(0, 140, 0);
            case COMPRESS -> new Color(100, 140, 0);
            case DEFER    -> new Color(200, 130, 0);
            case PREVIEW  -> new Color(210, 80, 0);
            case CRITICAL -> new Color(200, 0, 0);
        };
    }

    private JLabel sectionLabel(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("SansSerif", Font.BOLD, 11));
        l.setForeground(new Color(50, 50, 120));
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private JLabel labelFor(String text) {
        JLabel l = new JLabel(text);
        l.setFont(new Font("SansSerif", Font.PLAIN, 11));
        l.setAlignmentX(LEFT_ALIGNMENT);
        return l;
    }

    private JSeparator separator() {
        JSeparator s = new JSeparator();
        s.setMaximumSize(new Dimension(Integer.MAX_VALUE, 2));
        return s;
    }

    private void log(String msg) {
        System.out.println("[MAIN] " + msg);
    }

    // ── Entry point ───────────────────────────────────────────────────────────
    public static void main(String[] args) {
        // Use system look and feel for clean appearance
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        SwingUtilities.invokeLater(() -> {
            Main app = new Main();
            app.setVisible(true);
        });
    }
}