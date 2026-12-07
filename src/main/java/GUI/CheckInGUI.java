package GUI;

import service.EventManager;
import service.RegistrationService;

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
    private DefaultTableModel checkedOutTableModel;
    private JTable checkedOutTable;

    // Shared with the Registration screen: everyone registered there shows up here
    private final AttendeeStore store = AttendeeStore.getInstance();
    private final RegistrationService registrationService = new RegistrationService();
    private int lastHandledRegistrationCount = 0;
    // The attendee currently shown in the "Attendee Information" card
    private Attendee currentAttendee;
    // Called whenever Registration registers someone: show them here, ready to check in
    private final Consumer<Attendee> onRegistered
            = a -> SwingUtilities.invokeLater(() -> handleNewRegistration(a));

    public CheckInGUI() {
        super("Event Management System");

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1000, 650);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(null);
        mainPanel.setBackground(WINDOW_BG);

        JPanel leftSide = createLeftSide();
        leftSide.setBounds(14, 14, 420, 582);

        JPanel rightSide = createRightSide();
        rightSide.setBounds(450, 14, 522, 582);

        mainPanel.add(leftSide);
        mainPanel.add(rightSide);
        setContentPane(mainPanel);

        wireEvents();
        refreshCheckedInTable();
        refreshCheckedOutTable();

        // Opened after registering? Show the first waiting attendee, ready to check in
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

        // Clicking a row in the checked-in table loads that attendee for easy check-out
        table.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) {
                return;
            }
            int row = table.getSelectedRow();
            if (row >= 0) {
                checkedOutTable.clearSelection();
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

        // Clicking a row in the checked-out table shows that attendee's details
        checkedOutTable.getSelectionModel().addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) {
                return;
            }
            int row = checkedOutTable.getSelectedRow();
            if (row >= 0) {
                table.clearSelection();
                String id = String.valueOf(checkedOutTableModel.getValueAt(row, 0));
                String event = String.valueOf(checkedOutTableModel.getValueAt(row, 3));
                for (Attendee a : store.getCheckedOut()) {
                    if (a.getId().equals(id) && a.getEvent().equals(event)) {
                        showAttendee(a);
                        break;
                    }
                }
            }
        });

        // Live updates from the Registration screen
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
                refreshCheckedOutTable();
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
                refreshCheckedOutTable();
                syncLatestRegistration();
            }
        });

        // Hint changes with the "Search by" choice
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
            Object pick = JOptionPane.showInputDialog(this,
                    "More than one match. Choose one:", "Multiple Results",
                    JOptionPane.QUESTION_MESSAGE, null,
                    results.toArray(), results.get(0));
            if (pick == null) {
                return;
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

        if (chosen.isCheckedOut()) {
            for (int row = 0; row < checkedOutTableModel.getRowCount(); row++) {
                if (chosen.getId().equals(checkedOutTableModel.getValueAt(row, 0))
                        && chosen.getEvent().equals(checkedOutTableModel.getValueAt(row, 3))) {
                    checkedOutTable.setRowSelectionInterval(row, row);
                    break;
                }
            }
        } else if (chosen.isCheckedIn()) {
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
                        refreshCheckedOutTable();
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

        if (!store.checkOut(attendee)) {
            return;
        }

        String outTime = attendee.getCheckOutTime();
        boolean dbUpdated = registrationService.checkOutRegistration(attendee.getId());
        if (!dbUpdated) {
            System.out.println("Note: No matching registration_id in MySQL registrations table for ID: "
                    + attendee.getId() + " (UI check-out still recorded at " + outTime + ").");
        }

        refreshCheckedInTable();
        refreshCheckedOutTable();
        showAttendee(attendee);
        JOptionPane.showMessageDialog(this,
                attendee.getName() + " checked out at " + outTime + ".",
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
            statusValue.setText("Checked In (" + a.getCheckInTime() + ")");
            statusValue.setForeground(GREEN);
            checkedOutTable.clearSelection();
        } else {
            statusValue.setText("Not Checked In");
            statusValue.setForeground(RED);
            table.clearSelection();
            checkedOutTable.clearSelection();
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
        new Dashboard();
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
        checkedOutTable.clearSelection();
    }

    /** Rebuilds the checked-in table from the shared data. */
    private void refreshCheckedInTable() {
        tableModel.setRowCount(0);
        for (Attendee a : store.getCheckedIn()) {
            tableModel.addRow(new Object[]{a.getId(), a.getName(), a.getCheckInTime(), a.getEvent()});
        }
    }

    /** Rebuilds the checked-out table from the shared data. */
    private void refreshCheckedOutTable() {
        if (checkedOutTableModel == null) {
            return;
        }
        checkedOutTableModel.setRowCount(0);
        for (Attendee a : store.getCheckedOut()) {
            checkedOutTableModel.addRow(new Object[]{a.getId(), a.getName(), a.getCheckOutTime(), a.getEvent()});
        }
    }

    private JPanel createLeftSide() {
        JPanel body = new JPanel();
        body.setLayout(null);
        body.setBackground(Color.WHITE);

        JPanel searchPanel = createSearchPanel();
        searchPanel.setBounds(12, 12, 396, 122);
        body.add(searchPanel);

        JPanel infoCard = createInfoCard();
        infoCard.setBounds(12, 144, 396, 316);
        body.add(infoCard);

        backBtn.setBounds(12, 492, 110, 38);
        body.add(backBtn);

        return createCard("Check-in Attendee", body, BOLD, 38);
    }

    private JPanel createSearchPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(null);
        panel.setBackground(Color.WHITE);

        JLabel searchByLabel = new JLabel("Search by:");
        searchByLabel.setFont(NORMAL);
        searchByLabel.setForeground(TEXT);
        searchByLabel.setBounds(4, 6, 85, 28);
        panel.add(searchByLabel);

        searchByCombo.setFont(NORMAL);
        searchByCombo.setBackground(Color.WHITE);
        searchByCombo.setBounds(95, 6, 297, 28);
        panel.add(searchByCombo);

        searchField.setFont(NORMAL);
        searchField.setForeground(TEXT);
        searchField.setBorder(new CompoundBorder(
                new LineBorder(BORDER, 1, true),
                new EmptyBorder(4, 8, 4, 8)));
        searchField.setBounds(4, 42, 388, 34);
        panel.add(searchField);

        searchBtn.setBounds(217, 82, 175, 36);
        panel.add(searchBtn);

        return panel;
    }

    private JPanel createInfoCard() {
        JPanel body = new JPanel();
        body.setLayout(null);
        body.setBackground(Color.WHITE);

        addInfoRow(body, 0, "ID:", idValue);
        addInfoRow(body, 1, "Name:", nameValue);
        addInfoRow(body, 2, "Email:", emailValue);
        addInfoRow(body, 3, "Event:", eventValue);
        addInfoRow(body, 4, "Status:", statusValue);

        checkInBtn.setBounds(12, 212, 116, 40);
        checkOutBtn.setBounds(138, 212, 116, 40);
        cancelBtn.setBounds(264, 212, 118, 40);

        body.add(checkInBtn);
        body.add(checkOutBtn);
        body.add(cancelBtn);

        return createCard("Attendee Information", body, BOLD, 34);
    }

    private void addInfoRow(JPanel panel, int row, String labelText, JLabel valueLabel) {
        int y = 14 + (row * 36);

        JLabel label = new JLabel(labelText);
        label.setFont(NORMAL);
        label.setForeground(TEXT);
        label.setBounds(14, y, 70, 24);
        panel.add(label);

        valueLabel.setFont(NORMAL);
        if (valueLabel != statusValue) {
            valueLabel.setForeground(TEXT);
        }
        valueLabel.setBounds(90, y, 290, 24);
        panel.add(valueLabel);
    }

    private JTable buildAttendeeTable(DefaultTableModel model) {
        JTable t = new JTable(model);
        t.setFont(NORMAL);
        t.setForeground(TEXT);
        t.setRowHeight(32);
        t.setGridColor(GRID);
        t.setSelectionBackground(CARD_HEADER);
        t.setSelectionForeground(TEXT);
        t.setFillsViewportHeight(true);
        t.setIntercellSpacing(new Dimension(0, 1));
        t.getColumnModel().getColumn(0).setPreferredWidth(75);
        t.getColumnModel().getColumn(1).setPreferredWidth(155);
        t.getColumnModel().getColumn(2).setPreferredWidth(105);
        t.getColumnModel().getColumn(3).setPreferredWidth(190);

        DefaultTableCellRenderer cellRenderer = new DefaultTableCellRenderer();
        cellRenderer.setBorder(new EmptyBorder(0, 12, 0, 0));
        t.setDefaultRenderer(Object.class, cellRenderer);

        JTableHeader header = t.getTableHeader();
        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(0, 34));
        header.setDefaultRenderer(new HeaderRenderer());
        return t;
    }

    private JPanel createRightSide() {
        JPanel rightContainer = new JPanel();
        rightContainer.setLayout(null);
        rightContainer.setOpaque(false);

        tableModel = new DefaultTableModel(new String[]{"ID", "Name", "Time", "Event"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = buildAttendeeTable(tableModel);

        JScrollPane checkedInScroll = new JScrollPane(table);
        checkedInScroll.setBorder(new LineBorder(BORDER, 1, true));
        checkedInScroll.getViewport().setBackground(Color.WHITE);
        checkedInScroll.setBounds(8, 8, 504, 198);

        JPanel checkedInBody = new JPanel();
        checkedInBody.setLayout(null);
        checkedInBody.setBackground(Color.WHITE);
        checkedInBody.add(checkedInScroll);

        JPanel checkedInCard = createCard("Checked-in Attendees", checkedInBody, BIG, 44);
        checkedInCard.setBounds(0, 0, 522, 285);

        checkedOutTableModel = new DefaultTableModel(new String[]{"ID", "Name", "Out Time", "Event"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        checkedOutTable = buildAttendeeTable(checkedOutTableModel);

        JScrollPane checkedOutScroll = new JScrollPane(checkedOutTable);
        checkedOutScroll.setBorder(new LineBorder(BORDER, 1, true));
        checkedOutScroll.getViewport().setBackground(Color.WHITE);
        checkedOutScroll.setBounds(8, 8, 504, 198);

        JPanel checkedOutBody = new JPanel();
        checkedOutBody.setLayout(null);
        checkedOutBody.setBackground(Color.WHITE);
        checkedOutBody.add(checkedOutScroll);

        JPanel checkedOutCard = createCard("Checked-out Attendees", checkedOutBody, BIG, 44);
        checkedOutCard.setBounds(0, 297, 522, 285);

        rightContainer.add(checkedInCard);
        rightContainer.add(checkedOutCard);
        return rightContainer;
    }

    private JPanel createCard(String title, JPanel body, Font titleFont, int headerHeight) {
        JPanel card = new JPanel();
        card.setLayout(null);
        card.setBorder(new LineBorder(BORDER, 1));
        card.setBackground(Color.WHITE);

        JLabel header = new JLabel(title);
        header.setFont(titleFont);
        header.setForeground(TITLE);
        header.setOpaque(true);
        header.setBackground(CARD_HEADER);
        header.setBorder(new EmptyBorder(0, 12, 0, 12));
        header.setBounds(1, 1, 520, headerHeight);

        body.setBounds(1, headerHeight + 1, 520, 500);

        card.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                int w = Math.max(0, card.getWidth() - 2);
                int h = Math.max(0, card.getHeight() - headerHeight - 2);
                header.setBounds(1, 1, w, headerHeight);
                body.setBounds(1, headerHeight + 1, w, h);
            }
        });

        card.add(header);
        card.add(body);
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

    public JTable getCheckedOutTable() {
        return checkedOutTable;
    }

    public DefaultTableModel getCheckedOutTableModel() {
        return checkedOutTableModel;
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
        private final List<Attendee> checkedOut = new ArrayList<>();
        private final List<Consumer<Attendee>> listeners = new ArrayList<>();
        private int registrationCount = 0;
        private boolean loadedFromDatabase = false;

        private AttendeeStore() {
            loadFromDatabaseOnce();
        }

        public synchronized void loadFromDatabaseOnce() {
            if (loadedFromDatabase) {
                return;
            }
            loadedFromDatabase = true;

            RegistrationService service = new RegistrationService();
            for (RegistrationService.PersistedAttendee p : service.loadPersistedAttendeesForStore()) {
                boolean alreadyExists = false;
                for (Attendee existing : attendees) {
                    if (existing.getId().equalsIgnoreCase(p.getId())
                            && existing.getEvent().equalsIgnoreCase(p.getEvent())) {
                        alreadyExists = true;
                        break;
                    }
                }
                if (alreadyExists) {
                    continue;
                }

                Attendee a = new Attendee(p.getId(), p.getName(), p.getEmail(), p.getEvent());
                if (p.getCheckInTime() != null) {
                    a.setCheckInTime(p.getCheckInTime());
                }
                if ("Checked-Out".equalsIgnoreCase(p.getStatus())) {
                    a.setCheckOutTime(p.getCheckOutTime() != null ? p.getCheckOutTime() : "Checked Out");
                    if (!checkedOut.contains(a)) {
                        checkedOut.add(a);
                    }
                } else if ("Checked-In".equalsIgnoreCase(p.getStatus())) {
                    if (a.getCheckInTime() == null) {
                        a.setCheckInTime(LocalTime.now().format(CHECK_IN_TIME));
                    }
                    if (!checkedIn.contains(a)) {
                        checkedIn.add(a);
                    }
                }
                attendees.add(a);
            }
        }

        /** Called by Registration when someone gets a slot in an event. */
        public Attendee register(String id, String name, String email, String event) {
            Attendee a = new Attendee(id, name, email, event);
            attendees.add(a);
            registrationCount++;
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

        /** Marks a checked-in attendee as checked out and moves them to the checked-out list. */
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
            if (!checkedOut.contains(a)) {
                checkedOut.add(a);
            }
        }

        public List<Attendee> getAll() {
            return new ArrayList<>(attendees);
        }

        public List<Attendee> getCheckedIn() {
            return new ArrayList<>(checkedIn);
        }

        public List<Attendee> getCheckedOut() {
            return new ArrayList<>(checkedOut);
        }
    }

    /** One registered attendee. */
    public static class Attendee {

        private final String id;
        private final String name;
        private final String email;
        private final String event;
        private String checkInTime;
        private String checkOutTime;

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
        public String toString() {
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

            Color base = primary ? PRIMARY : SECONDARY;
            Color hover = primary ? PRIMARY_HOVER : SECONDARY_HOVER;
            if (!isEnabled()) {
                base = base.darker();
            } else if (getModel().isRollover()) {
                base = hover;
            }

            g2.setColor(base);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
            g2.dispose();

            super.paintComponent(g);
        }
    }
}