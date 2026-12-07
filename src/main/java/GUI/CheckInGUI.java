package GUI;

//hi

import service.EventManager;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public class CheckInGUI extends JFrame {

    private static final Color PRIMARY = new Color(0x4A55A2);
    private static final Color PRIMARY_HOVER = new Color(0x5A66B3);
    private static final Color SECONDARY = new Color(0xE9ECF8);
    private static final Color SECONDARY_HOVER = new Color(0xDCE0F2);
    private static final Color CARD_HEADER = new Color(0xE4E8F5);
    private static final Color WINDOW_BG = new Color(0xEDF0F7);
    private static final Color TABLE_HEADER = new Color(0xF1F3FA);
    private static final Color GRID = new Color(0xE1E5F2);
    private static final Color BORDER = new Color(0xCDD3E8);
    private static final Color TITLE = new Color(0x2F3A6E);
    private static final Color TEXT = new Color(0x2B2F45);
    private static final Color HINT = new Color(0x9AA0BC);
    private static final Color RED = new Color(0xE0314B);
    private static final Color GREEN = new Color(0x1E8E3E);

    private static final DateTimeFormatter CHECK_IN_TIME = DateTimeFormatter.ofPattern("hh:mm a");

    private static final Font NORMAL = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font BOLD = new Font("Segoe UI", Font.BOLD, 14);
    private static final Font BIG = new Font("Segoe UI", Font.BOLD, 16);

    private JComboBox<String> searchByCombo = new JComboBox<>(new String[]{"Name", "ID", "Email"});
    private HintTextField searchField = new HintTextField("Enter name...");
    private RoundedButton searchBtn = new RoundedButton("Search", true);
    private RoundedButton checkInBtn = new RoundedButton("Check-in", true);
    private RoundedButton checkOutBtn = new RoundedButton("Check-out", false);
    private RoundedButton cancelBtn = new RoundedButton("Cancel", false);
    private RoundedButton backBtn = new RoundedButton("Back", false);

    private JLabel idValue = new JLabel("-");
    private JLabel nameValue = new JLabel("-");
    private JLabel emailValue = new JLabel("-");
    private JLabel eventValue = new JLabel("-");
    private JLabel statusValue = new JLabel("-");

    private DefaultTableModel tableModel;
    private JTable table;

    // shared with the Registration screen: everyone registered there shows up here
    private final AttendeeStore store = AttendeeStore.getInstance();
    private int lastHandledRegistrationCount = 0;
    // the attendee currently shown in the "Attendee Information" card
    private Attendee currentAttendee;
    // called whenever Registration registers someone: show them here, ready to check in
    private final Consumer<Attendee> onRegistered
            = a -> SwingUtilities.invokeLater(() -> handleNewRegistration(a));

    public CheckInGUI() {
        super("Event Management System");

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            System.out.println("Could not load system look and feel");
        }

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1000, 650);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel leftSide = createLeftSide();
        JPanel rightSide = createRightSide();
        int leftWidth = leftSide.getPreferredSize().width;
        int columnGap = 16;

        JPanel mainPanel = new JPanel() {
            @Override
            public void doLayout() {
                Insets padding = getInsets();
                int availableWidth = getWidth() - padding.left - padding.right;
                int panelHeight = Math.max(0, getHeight() - padding.top - padding.bottom);
                int rightWidth = Math.max(0, availableWidth - leftWidth - columnGap);

                leftSide.setBounds(padding.left, padding.top, leftWidth, panelHeight);
                rightSide.setBounds(padding.left + leftWidth + columnGap, padding.top,
                        rightWidth, panelHeight);
            }
        };
        mainPanel.setLayout(null);
        mainPanel.setBackground(WINDOW_BG);
        mainPanel.setBorder(new EmptyBorder(14, 14, 14, 14));
        mainPanel.add(leftSide);
        mainPanel.add(rightSide);
        setContentPane(mainPanel);

        wireEvents();
        refreshCheckedInTable();

        // opened after registering? show the first waiting attendee, ready to check in
        Attendee next = store.getNextNotCheckedIn();
        if (next != null) {
            showAttendee(next);
        }
        lastHandledRegistrationCount = store.getRegistrationCount();
    }

    // ================= LOGIC =================

    private void wireEvents() {
        searchBtn.addActionListener(e -> searchAttendee());
        searchField.addActionListener(e -> searchAttendee()); // Enter key
        checkInBtn.addActionListener(e -> checkInAttendee());
        checkOutBtn.addActionListener(e -> checkOutAttendee());
        cancelBtn.addActionListener(e -> clearForm());
        backBtn.addActionListener(e -> goBack());

        // clicking a row in the checked-in table loads that attendee for easy check-out
        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) {
                return;
            }
            int row = table.getSelectedRow();
            if (row >= 0) {
                String id = String.valueOf(tableModel.getValueAt(row, 0));
                String event = String.valueOf(tableModel.getValueAt(row, 3));
                for (Attendee a : store.getCheckedIn()) {
                    if (a.getId().equals(id) && a.getEvent().equals(event)) {
                        showAttendee(a);
                        break;
                    }
                }
            }
        });

        // live updates from the Registration screen
        store.addRegistrationListener(onRegistered);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                store.addRegistrationListener(onRegistered);
                syncLatestRegistration();
            }

            @Override
            public void windowActivated(WindowEvent e) {
                store.addRegistrationListener(onRegistered);
                refreshCheckedInTable();
                syncLatestRegistration();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                store.removeRegistrationListener(onRegistered);
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                store.addRegistrationListener(onRegistered);
                refreshCheckedInTable();
                syncLatestRegistration();
            }
        });

        // hint changes with the "Search by" choice
        searchByCombo.addActionListener(e -> {
            String by = String.valueOf(searchByCombo.getSelectedItem());
            searchField.setHint("Enter " + by.toLowerCase() + "...");
            searchField.repaint();
        });
    }

    private void handleNewRegistration(Attendee a) {
        lastHandledRegistrationCount = store.getRegistrationCount();
        if (currentAttendee == null || currentAttendee.isCheckedIn()) {
            showAttendee(a);
        }
    }

    /** Loads the next waiting attendee if someone registered while this window was hidden or inactive. */
    private void syncLatestRegistration() {
        int currentCount = store.getRegistrationCount();
        if (currentCount > lastHandledRegistrationCount) {
            lastHandledRegistrationCount = currentCount;
            if (currentAttendee == null || currentAttendee.isCheckedIn()) {
                Attendee next = store.getNextNotCheckedIn();
                if (next != null) {
                    showAttendee(next);
                }
            }
        }
    }

    private void searchAttendee() {
        String keyword = searchField.getText().trim();
        if (keyword.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Please enter something to search.",
                    "Search", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String by = String.valueOf(searchByCombo.getSelectedItem());
        List<Attendee> results = store.search(by, keyword);

        if (results.isEmpty()) {
            JOptionPane.showMessageDialog(this, "\"" + keyword + "\" is not on the list.",
                    "Not Found", JOptionPane.ERROR_MESSAGE);
            return;
        }

        Attendee chosen;
        if (results.size() == 1) {
            chosen = results.get(0);
        } else {
            // several matches (e.g. two "Maria") -> let the user pick
            Object pick = JOptionPane.showInputDialog(this,
                    "More than one match. Choose one:", "Multiple Results",
                    JOptionPane.QUESTION_MESSAGE, null,
                    results.toArray(), results.get(0));
            if (pick == null) {
                return; // cancelled
            }
            chosen = (Attendee) pick;
        }

        showAttendee(chosen);
        String statusMsg = "";
        if (chosen.isCheckedOut()) {
            statusMsg = "\nAlready checked out at " + chosen.getCheckOutTime() + ".";
        } else if (chosen.isCheckedIn()) {
            statusMsg = "\nAlready checked in at " + chosen.getCheckInTime() + ".";
        }
        JOptionPane.showMessageDialog(this,
                chosen.getName() + " is on the list." + statusMsg,
                "Attendee Found", JOptionPane.INFORMATION_MESSAGE);

        // if currently checked in, highlight them in the right-side table
        if (chosen.isCheckedIn() && !chosen.isCheckedOut()) {
            for (int row = 0; row < tableModel.getRowCount(); row++) {
                if (chosen.getId().equals(tableModel.getValueAt(row, 0))
                        && chosen.getEvent().equals(tableModel.getValueAt(row, 3))) {
                    table.setRowSelectionInterval(row, row);
                    break;
                }
            }
        }
    }

    private void checkInAttendee() {
        Attendee attendee = currentAttendee;
        if (attendee == null) {
            JOptionPane.showMessageDialog(this,
                    "Search for an attendee first.", "Check-in", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (attendee.isCheckedOut()) {
            JOptionPane.showMessageDialog(this,
                    attendee.getName() + " has already checked out.",
                    "Check-in", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (attendee.isCheckedIn()) {
            JOptionPane.showMessageDialog(this,
                    attendee.getName() + " is already checked in.",
                    "Check-in", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        checkInBtn.setEnabled(false);
        new SwingWorker<LocalDateTime, Void>() {
            @Override
            protected LocalDateTime doInBackground() throws Exception {
                return new EventManager().saveCheckIn(
                        attendee.getId(), attendee.getName(), attendee.getEvent());
            }

            @Override
            protected void done() {
                try {
                    store.recordCheckIn(attendee, get().format(CHECK_IN_TIME));
                    if (isDisplayable()) {
                        refreshCheckedInTable();
                        if (currentAttendee == attendee) {
                            showAttendee(attendee);
                        }
                        JOptionPane.showMessageDialog(CheckInGUI.this,
                                attendee.getName() + " checked in at " + attendee.getCheckInTime() + ".",
                                "Check-in Successful", JOptionPane.INFORMATION_MESSAGE);
                        Attendee next = store.getNextNotCheckedIn();
                        if (next != null) {
                            showAttendee(next);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    showCheckInError();
                } catch (ExecutionException e) {
                    e.getCause().printStackTrace();
                    showCheckInError();
                } finally {
                    checkInBtn.setEnabled(true);
                }
            }
        }.execute();
    }

    private void checkOutAttendee() {
        Attendee attendee = currentAttendee;
        if (attendee == null) {
            JOptionPane.showMessageDialog(this,
                    "Search for or select a checked-in attendee first.",
                    "Check-out", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!attendee.isCheckedIn()) {
            JOptionPane.showMessageDialog(this,
                    attendee.getName() + " is not checked in yet.",
                    "Check-out", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (attendee.isCheckedOut()) {
            JOptionPane.showMessageDialog(this,
                    attendee.getName() + " has already checked out at " + attendee.getCheckOutTime() + ".",
                    "Check-out", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        // TODO: Call EventManager here if you add a database check-out method later
        store.checkOut(attendee);
        refreshCheckedInTable();
        showAttendee(attendee);
        JOptionPane.showMessageDialog(this,
                attendee.getName() + " checked out at " + attendee.getCheckOutTime() + ".",
                "Check-out Successful", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showCheckInError() {
        if (isDisplayable()) {
            JOptionPane.showMessageDialog(this,
                    "Could not confirm the check-in in MySQL. Check NetBeans Output and try again.",
                    "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Fills the "Attendee Information" card. */
    private void showAttendee(Attendee a) {
        currentAttendee = a;
        idValue.setText(a.getId());
        nameValue.setText(a.getName());
        emailValue.setText(a.getEmail());
        eventValue.setText(a.getEvent());
        if (a.isCheckedOut()) {
            statusValue.setText("Checked Out (" + a.getCheckOutTime() + ")");
            statusValue.setForeground(HINT);
            table.clearSelection();
        } else if (a.isCheckedIn()) {
            statusValue.setText("Checked In");
            statusValue.setForeground(GREEN);
        } else {
            statusValue.setText("Not Checked In");
            statusValue.setForeground(RED);
            table.clearSelection();
        }
        Container parent = idValue.getParent();
        if (parent != null) {
            parent.revalidate();
            parent.repaint();
        }
    }

    /** Closes this screen and goes back to the Dashboard. */
    private void goBack() {
        dispose();
        new Dashboard(); // Dashboard shows itself in its constructor
    }

    private void clearForm() {
        currentAttendee = null;
        searchField.setText("");
        idValue.setText("-");
        nameValue.setText("-");
        emailValue.setText("-");
        eventValue.setText("-");
        statusValue.setText("-");
        statusValue.setForeground(TEXT);
        table.clearSelection();
    }

    /** Rebuilds the right-side table from the shared data. */
    private void refreshCheckedInTable() {
        tableModel.setRowCount(0);
        for (Attendee a : store.getCheckedIn()) {
            tableModel.addRow(new Object[]{a.getId(), a.getName(), a.getCheckInTime(), a.getEvent()});
        }
    }

    private JPanel createLeftSide() {
        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(Color.WHITE);
        content.setBorder(new EmptyBorder(12, 12, 12, 12));
        content.add(createSearchPanel());
        content.add(Box.createVerticalStrut(14));
        content.add(createInfoCard());

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(Color.WHITE);
        wrapper.add(content, BorderLayout.NORTH);

        backBtn.setPreferredSize(new Dimension(110, 38));
        JPanel bottomRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        bottomRow.setBackground(Color.WHITE);
        bottomRow.setBorder(new EmptyBorder(0, 12, 12, 12));
        bottomRow.add(backBtn);
        wrapper.add(bottomRow, BorderLayout.SOUTH);

        JPanel card = createCard("Check-in Attendee", wrapper, BOLD, 10);
        card.setPreferredSize(new Dimension(430, 0));
        return card;
    }

    private JPanel createSearchPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Color.WHITE);
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        JLabel searchByLabel = new JLabel("Search by:");
        searchByLabel.setFont(NORMAL);
        searchByLabel.setForeground(TEXT);
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        panel.add(searchByLabel, gbc);

        searchByCombo.setFont(NORMAL);
        searchByCombo.setBackground(Color.WHITE);
        gbc.gridx = 1;
        gbc.weightx = 1;
        panel.add(searchByCombo, gbc);

        searchField.setFont(NORMAL);
        searchField.setForeground(TEXT);
        searchField.setBorder(new CompoundBorder(
                new LineBorder(BORDER, 1, true),
                new EmptyBorder(8, 8, 8, 8)));
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.gridwidth = 2;
        panel.add(searchField, gbc);

        searchBtn.setPreferredSize(new Dimension(175, 38));
        gbc.gridy = 2;
        gbc.weightx = 0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.EAST;
        panel.add(searchBtn, gbc);

        return panel;
    }

    private JPanel createInfoCard() {
        JPanel body = new JPanel(new GridBagLayout());
        body.setBackground(Color.WHITE);
        body.setBorder(new EmptyBorder(14, 14, 14, 14));

        addInfoRow(body, 0, "ID:", idValue);
        addInfoRow(body, 1, "Name:", nameValue);
        addInfoRow(body, 2, "Email:", emailValue);
        addInfoRow(body, 3, "Event:", eventValue);
        addInfoRow(body, 4, "Status:", statusValue);

        checkInBtn.setPreferredSize(new Dimension(0, 42));
        checkOutBtn.setPreferredSize(new Dimension(0, 42));
        cancelBtn.setPreferredSize(new Dimension(0, 42));

        JPanel buttonRow = new JPanel(new GridLayout(1, 3, 10, 0));
        buttonRow.setBackground(Color.WHITE);
        buttonRow.add(checkInBtn);
        buttonRow.add(checkOutBtn);
        buttonRow.add(cancelBtn);

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 5;
        gbc.gridwidth = 2;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(18, 4, 4, 4);
        body.add(buttonRow, gbc);

        return createCard("Attendee Information", body, BOLD, 10);
    }

    private void addInfoRow(JPanel panel, int row, String labelText, JLabel valueLabel) {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 4, 6, 4);
        gbc.anchor = GridBagConstraints.WEST;

        JLabel label = new JLabel(labelText);
        label.setFont(NORMAL);
        label.setForeground(TEXT);
        label.setPreferredSize(new Dimension(70, 20));
        gbc.gridx = 0;
        gbc.gridy = row;
        panel.add(label, gbc);

        valueLabel.setFont(NORMAL);
        if (valueLabel != statusValue) {
            valueLabel.setForeground(TEXT);
        }
        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(valueLabel, gbc);
    }

    private JPanel createRightSide() {
        tableModel = new DefaultTableModel(new String[]{"ID", "Name", "Time", "Event"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JTable(tableModel);
        table.setFont(NORMAL);
        table.setForeground(TEXT);
        table.setRowHeight(36);
        table.setGridColor(GRID);
        table.setSelectionBackground(CARD_HEADER);
        table.setSelectionForeground(TEXT);
        table.setFillsViewportHeight(true);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.getColumnModel().getColumn(0).setPreferredWidth(80);
        table.getColumnModel().getColumn(1).setPreferredWidth(160);
        table.getColumnModel().getColumn(2).setPreferredWidth(100);
        table.getColumnModel().getColumn(3).setPreferredWidth(195);

        DefaultTableCellRenderer cellRenderer = new DefaultTableCellRenderer();
        cellRenderer.setBorder(new EmptyBorder(0, 12, 0, 0));
        table.setDefaultRenderer(Object.class, cellRenderer);

        JTableHeader header = table.getTableHeader();
        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(0, 36));
        header.setDefaultRenderer(new HeaderRenderer());

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setBorder(new LineBorder(BORDER, 1, true));
        scrollPane.getViewport().setBackground(Color.WHITE);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(Color.WHITE);
        body.setBorder(new EmptyBorder(10, 10, 14, 10));
        body.add(scrollPane, BorderLayout.CENTER);

        return createCard("Checked-in Attendees", body, BIG, 18);
    }

    private JPanel createCard(String title, JComponent body, Font titleFont, int headerPadding) {
        JLabel header = new JLabel(title);
        header.setFont(titleFont);
        header.setForeground(TITLE);
        header.setOpaque(true);
        header.setBackground(CARD_HEADER);
        header.setBorder(new EmptyBorder(headerPadding, 12, headerPadding, 12));

        JPanel card = new JPanel(new BorderLayout());
        card.setBorder(new LineBorder(BORDER, 1));
        card.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(header, BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    public JComboBox<String> getSearchByCombo() {
        return searchByCombo;
    }

    public JTextField getSearchField() {
        return searchField;
    }

    public JButton getSearchBtn() {
        return searchBtn;
    }

    public JButton getCheckInBtn() {
        return checkInBtn;
    }

    public JButton getCheckOutBtn() {
        return checkOutBtn;
    }

    public JButton getCancelBtn() {
        return cancelBtn;
    }

    public JButton getBackBtn() {
        return backBtn;
    }

    public JLabel getIdValue() {
        return idValue;
    }

    public JLabel getNameValue() {
        return nameValue;
    }

    public JLabel getEmailValue() {
        return emailValue;
    }

    public JLabel getEventValue() {
        return eventValue;
    }

    public JLabel getStatusValue() {
        return statusValue;
    }

    public JTable getTable() {
        return table;
    }

    public DefaultTableModel getTableModel() {
        return tableModel;
    }

    /**
     * Shared list of registered attendees. Registration adds people here,
     * and this screen reads from it, so anyone registered can be checked in.
     */
    public static class AttendeeStore {

        private static final AttendeeStore INSTANCE = new AttendeeStore();

        public static AttendeeStore getInstance() {
            return INSTANCE;
        }

        private final List<Attendee> attendees = new ArrayList<>();
        private final List<Attendee> checkedIn = new ArrayList<>();
        private final List<Consumer<Attendee>> listeners = new ArrayList<>();
        private int registrationCount = 0;

        private AttendeeStore() {
        }

        /** Called by Registration when someone gets a slot in an event. */
        public Attendee register(String id, String name, String email, String event) {
            Attendee a = new Attendee(id, name, email, event);
            attendees.add(a);
            registrationCount++;
            // tell any open Check-in screen, so the new attendee shows up right away
            for (Consumer<Attendee> l : new ArrayList<>(listeners)) {
                l.accept(a);
            }
            return a;
        }

        public int getRegistrationCount() {
            return registrationCount;
        }

        public void addRegistrationListener(Consumer<Attendee> listener) {
            if (!listeners.contains(listener)) {
                listeners.add(listener);
            }
        }

        public void removeRegistrationListener(Consumer<Attendee> listener) {
            listeners.remove(listener);
        }

        /** The next registered attendee in line who has not been checked in yet (or null). */
        public Attendee getNextNotCheckedIn() {
            for (Attendee a : attendees) {
                if (!a.isCheckedIn()) {
                    return a;
                }
            }
            return null;
        }

        /** The most recently registered attendee who has not been checked in yet (or null). */
        public Attendee getLatestNotCheckedIn() {
            for (int i = attendees.size() - 1; i >= 0; i--) {
                if (!attendees.get(i).isCheckedIn()) {
                    return attendees.get(i);
                }
            }
            return null;
        }

        /** Finds attendees by "Name" (partial match), "ID" (exact) or "Email" (partial match). */
        public List<Attendee> search(String by, String keyword) {
            String key = keyword.trim().toLowerCase();
            List<Attendee> found = new ArrayList<>();
            for (Attendee a : attendees) {
                boolean match;
                switch (by) {
                    case "ID":
                        match = a.getId().equalsIgnoreCase(key);
                        break;
                    case "Email":
                        match = a.getEmail().toLowerCase().contains(key);
                        break;
                    default:
                        match = a.getName().toLowerCase().contains(key);
                        break;
                }
                if (match) {
                    found.add(a);
                }
            }
            return found;
        }

        /** Marks the attendee as checked in. Returns false if they already were. */
        public boolean checkIn(Attendee a) {
            if (a.isCheckedIn()) {
                return false;
            }
            recordCheckIn(a, LocalTime.now().format(CHECK_IN_TIME));
            return true;
        }

        private void recordCheckIn(Attendee a, String time) {
            if (!a.isCheckedIn()) {
                checkedIn.add(a);
            }
            a.setCheckInTime(time);
        }

        /** Marks a checked-in attendee as checked out and removes them from the active list. */
        public boolean checkOut(Attendee a) {
            if (!a.isCheckedIn() || a.isCheckedOut()) {
                return false;
            }
            recordCheckOut(a, LocalTime.now().format(CHECK_IN_TIME));
            return true;
        }

        private void recordCheckOut(Attendee a, String time) {
            a.setCheckOutTime(time);
            checkedIn.remove(a);
        }

        public List<Attendee> getAll() {
            return new ArrayList<>(attendees);
        }

        public List<Attendee> getCheckedIn() {
            return new ArrayList<>(checkedIn);
        }
    }

    /** One registered attendee. */
    public static class Attendee {

        private final String id;
        private final String name;
        private final String email;
        private final String event;
        private String checkInTime; // null = not checked in yet
        private String checkOutTime; // null = not checked out yet

        Attendee(String id, String name, String email, String event) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.event = event;
        }

        public String getId() {
            return id;
        }

        public String getName() {
            return name;
        }

        public String getEmail() {
            return email;
        }

        public String getEvent() {
            return event;
        }

        public String getCheckInTime() {
            return checkInTime;
        }

        void setCheckInTime(String checkInTime) {
            this.checkInTime = checkInTime;
        }

        public String getCheckOutTime() {
            return checkOutTime;
        }

        void setCheckOutTime(String checkOutTime) {
            this.checkOutTime = checkOutTime;
        }

        public boolean isCheckedIn() {
            return checkInTime != null;
        }

        public boolean isCheckedOut() {
            return checkOutTime != null;
        }

        @Override
        public String toString() { // shown in the "Multiple Results" dialog
            return name + " (" + id + ")";
        }
    }

    private static class HeaderRenderer extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            JLabel label = (JLabel) super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            label.setFont(BOLD);
            label.setForeground(TEXT);
            label.setBackground(TABLE_HEADER);
            label.setBorder(new CompoundBorder(
                    new MatteBorder(0, 0, 1, 1, GRID),
                    new EmptyBorder(0, 12, 0, 0)));
            return label;
        }
    }

    private static class HintTextField extends JTextField {

        private String hint;

        public HintTextField(String hint) {
            this.hint = hint;
        }

        public void setHint(String hint) {
            this.hint = hint;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);

            if (getText().isEmpty()) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g2.setColor(HINT);
                g2.setFont(getFont());

                FontMetrics metrics = g2.getFontMetrics();
                int x = getInsets().left;
                int y = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
                g2.drawString(hint, x, y);
                g2.dispose();
            }
        }
    }

    private static class RoundedButton extends JButton {

        private final boolean primary;

        public RoundedButton(String text, boolean primary) {
            super(text);
            this.primary = primary;

            setFont(BOLD);
            setForeground(primary ? Color.WHITE : TITLE);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            Color color;
            if (primary) {
                color = getModel().isRollover() ? PRIMARY_HOVER : PRIMARY;
            } else {
                color = getModel().isRollover() ? SECONDARY_HOVER : SECONDARY;
            }
            if (getModel().isPressed()) {
                color = color.darker();
            }

            g2.setColor(color);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);

            if (!primary) {
                g2.setColor(BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 10, 10);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }
}