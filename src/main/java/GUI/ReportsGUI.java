package GUI;

//ali

import service.AttendeeManager;
import service.EventManager;

import javax.swing.*;
import javax.swing.border.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

public class ReportsGUI extends JFrame {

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
    private static final Color RADIO_BORDER = new Color(0xB3B9D6);
    private static final Color GREEN = new Color(0x1E8E3E);
    private static final Color RED = new Color(0xE0314B);

    private static final Font NORMAL = new Font("Segoe UI", Font.PLAIN, 14);
    private static final Font BOLD = new Font("Segoe UI", Font.BOLD, 14);
    private static final Font BIG = new Font("Segoe UI", Font.BOLD, 16);

    private JRadioButton attendanceRadio = createRadio("Attendance Report", true);
    private JRadioButton summaryRadio = createRadio("Event Summary", false);
    private RoundedButton generateBtn = new RoundedButton("Generate");
    private RoundedButton backBtn = new RoundedButton("Back", false);

    private JComboBox<String> eventCombo = new JComboBox<>();
    private JLabel totalRegisteredValue = new JLabel("-");
    private JLabel totalCheckedInValue = new JLabel("-");
    private JLabel attendanceRateValue = new JLabel("-");
    private JLabel waitingListValue = new JLabel("-");

    private static final String ATTENDANCE_VIEW = "Attendance Report";
    private static final String SUMMARY_VIEW = "Event Summary";
    private static final String STATUS_UNAVAILABLE = "Unavailable";
    private static final String CHECKED_IN = "Checked-in";
    private static final String CHECKED_OUT = "Checked Out";
    private static final String REGISTERED = "Registered";
    private static final String DID_NOT_ATTEND = "Did Not Attend";

    private DefaultTableModel tableModel;      // attendee list
    private JTable table;

    // event dropdown of the Attendance Report (Event Summary has its own: eventCombo)
    private JComboBox<String> attendanceEventCombo = new JComboBox<>();
    
    private final dsa.WaitingList waitingList = dsa.WaitingList.getInstance();
    private final List<EventInfo> events = new ArrayList<>();
    private final Map<String, EventInfo> manuallyAddedEvents = new LinkedHashMap<>();
    private SwingWorker<List<String[]>, Void> eventLoad;
    private boolean selectingEvent; // stops the two dropdowns from triggering each other

    private JLabel attendeeHeader; // title of the Attendee List card
    // Attendees supplied through the report API.
    private final Map<String, List<Object[]>> attendeesByEvent = new LinkedHashMap<>();
    private final CheckInGUI.AttendeeStore attendeeStore = CheckInGUI.AttendeeStore.getInstance();
    private final Consumer<CheckInGUI.Attendee> onRegistered = attendee ->
            SwingUtilities.invokeLater(() -> {
                if (isDisplayable()) {
                    refreshSelectedEvent();
                }
            });
    private List<String[]> managedAttendees = Collections.emptyList();
    private List<String[]> savedCheckIns = Collections.emptyList();
    private boolean checkInsLoaded;
    private SwingWorker<List<String[]>, Void> attendeeLoad;
    private final JLabel eventLoadStatus = new JLabel();
    private final JLabel loadStatus = new JLabel();

    private JPanel reportCards;  // switches between the two report views
    private JLabel rightHeader;  // title of the right-side card

    public ReportsGUI() {
        super("Event Management System");

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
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

        backBtn.addActionListener(e -> goBack());
        generateBtn.addActionListener(e -> reloadReports());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                attendeeStore.addRegistrationListener(onRegistered);
            }

            @Override
            public void windowActivated(WindowEvent e) {
                refreshSelectedEvent();
                reloadReports();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                attendeeStore.removeRegistrationListener(onRegistered);
            }
        });

        // switch the right side when a report is selected
        attendanceRadio.addActionListener(e -> showReport(ATTENDANCE_VIEW));
        summaryRadio.addActionListener(e -> showReport(SUMMARY_VIEW));
    }

    /** Shows the chosen report on the right side and updates its title. */
    private void showReport(String view) {
        ((CardLayout) reportCards.getLayout()).show(reportCards, view);
        rightHeader.setText(view);
        refreshSelectedEvent();
    }

    /** Closes this screen and goes back to the Dashboard. */
    private void goBack() {
        dispose();
        new Dashboard(); // Dashboard shows itself in its constructor
    }

    private JPanel createLeftSide() {
        ButtonGroup group = new ButtonGroup();
        group.add(attendanceRadio);
        group.add(summaryRadio);

        generateBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        generateBtn.setPreferredSize(new Dimension(0, 44));
        generateBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(Color.WHITE);
        content.setBorder(new EmptyBorder(20, 20, 20, 20));
        content.add(attendanceRadio);
        content.add(Box.createVerticalStrut(14));
        content.add(summaryRadio);
        content.add(Box.createVerticalStrut(30));
        content.add(generateBtn);
        content.add(Box.createVerticalStrut(10));
        eventLoadStatus.setFont(NORMAL);
        eventLoadStatus.setForeground(TEXT);
        eventLoadStatus.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(eventLoadStatus);
        loadStatus.setFont(NORMAL);
        loadStatus.setForeground(TEXT);
        loadStatus.setAlignmentX(Component.LEFT_ALIGNMENT);
        content.add(loadStatus);

        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(Color.WHITE);
        wrapper.add(content, BorderLayout.NORTH);

        backBtn.setPreferredSize(new Dimension(110, 38));
        JPanel bottomRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        bottomRow.setBackground(Color.WHITE);
        bottomRow.setBorder(new EmptyBorder(0, 20, 20, 20));
        bottomRow.add(backBtn);
        wrapper.add(bottomRow, BorderLayout.SOUTH);

        JPanel card = createCard("Select Report", wrapper, BOLD, 10);
        card.setPreferredSize(new Dimension(300, 0));
        return card;
    }

    private JRadioButton createRadio(String text, boolean selected) {
        JRadioButton radio = new JRadioButton(text, selected);
        radio.setFont(selected ? BOLD : NORMAL);
        radio.setForeground(TEXT);
        radio.setIcon(new RadioIcon());
        radio.setIconTextGap(12);
        radio.setOpaque(false);
        radio.setFocusPainted(false);
        radio.setAlignmentX(Component.LEFT_ALIGNMENT);
        radio.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        radio.addChangeListener(e -> radio.setFont(radio.isSelected() ? BOLD : NORMAL));
        return radio;
    }

    private JPanel createRightSide() {
        reportCards = new JPanel(new CardLayout());
        reportCards.setBackground(Color.WHITE);
        reportCards.add(createAttendanceView(), ATTENDANCE_VIEW);
        reportCards.add(createSummaryView(), SUMMARY_VIEW);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(Color.WHITE);
        body.setBorder(new EmptyBorder(14, 14, 14, 14));
        body.add(reportCards, BorderLayout.CENTER);

        JPanel card = createCard(ATTENDANCE_VIEW, body, BIG, 16);
        rightHeader = (JLabel) ((BorderLayout) card.getLayout()).getLayoutComponent(BorderLayout.NORTH);

        // choosing an event in either dropdown updates both reports
        java.awt.event.ActionListener onPick = e -> {
            if (!selectingEvent) {
                selectEvent(((JComboBox<?>) e.getSource()).getSelectedIndex());
            }
        };
        attendanceEventCombo.addActionListener(onPick);
        eventCombo.addActionListener(onPick);
        selectEvent(-1);

        return card;
    }

    /** Attendance Report: event dropdown on top (like Event Summary), attendee list below. */
    private JPanel createAttendanceView() {
        JPanel view = new JPanel(new BorderLayout(0, 12));
        view.setBackground(Color.WHITE);
        view.add(createEventRow(attendanceEventCombo), BorderLayout.NORTH);
        view.add(createAttendeeList(), BorderLayout.CENTER);
        return view;
    }

    /** Event Summary: event picker and the totals. */
    private JPanel createSummaryView() {
        JPanel top = new JPanel(new BorderLayout(0, 10));
        top.setBackground(Color.WHITE);
        top.add(createEventRow(eventCombo), BorderLayout.NORTH);
        top.add(createStatsBox(), BorderLayout.CENTER);

        JPanel view = new JPanel(new BorderLayout());
        view.setBackground(Color.WHITE);
        view.add(top, BorderLayout.NORTH);
        return view;
    }

    private JPanel createEventRow(JComboBox<String> eventCombo) {
        JLabel eventLabel = new JLabel("Event:");
        eventLabel.setFont(NORMAL);
        eventLabel.setForeground(TEXT);
        eventLabel.setPreferredSize(new Dimension(80, 30));

        eventCombo.setFont(NORMAL);
        eventCombo.setBackground(Color.WHITE);
        eventCombo.setPreferredSize(new Dimension(0, 36));

        JPanel row = new JPanel(new BorderLayout(14, 0));
        row.setBackground(Color.WHITE);
        row.add(eventLabel, BorderLayout.WEST);
        row.add(eventCombo, BorderLayout.CENTER);
        return row;
    }

    private JPanel createStatsBox() {
        JPanel box = new JPanel(new GridBagLayout());
        box.setBackground(Color.WHITE);
        box.setBorder(new CompoundBorder(
                new LineBorder(BORDER, 1, true),
                new EmptyBorder(10, 16, 10, 16)));

        addStatRow(box, 0, "Total Registered:", totalRegisteredValue);
        addStatRow(box, 1, "Total Checked-in:", totalCheckedInValue);
        addStatRow(box, 2, "Attendance Rate:", attendanceRateValue);
        addStatRow(box, 3, "Waiting List:", waitingListValue);
        return box;
    }

    private void addStatRow(JPanel panel, int row, String labelText, JLabel valueLabel) {
        addStatRow(panel, row, labelText, valueLabel, 190);
    }

    private void addStatRow(JPanel panel, int row, String labelText, JLabel valueLabel, int labelWidth) {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 4, 6, 4);
        gbc.anchor = GridBagConstraints.WEST;

        JLabel label = new JLabel(labelText);
        label.setFont(NORMAL);
        label.setForeground(TEXT);
        label.setPreferredSize(new Dimension(labelWidth, 20));
        gbc.gridx = 0;
        gbc.gridy = row;
        panel.add(label, gbc);

        valueLabel.setFont(NORMAL);
        valueLabel.setForeground(TEXT);
        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(valueLabel, gbc);
    }

    private void reloadReports() {
        reloadEvents();
        reloadAttendees();
    }

    private void reloadEvents() {
        if (eventLoad != null) {
            return;
        }
        eventLoadStatus.setText("Loading events...");
        eventLoad = new SwingWorker<List<String[]>, Void>() {
            @Override
            protected List<String[]> doInBackground() {
                List<String[]> rows = new ArrayList<>();
                for (String[] event : new EventManager().getAllEvents()) {
                    rows.add(event);
                }
                return rows;
            }

            @Override
            protected void done() {
                try {
                    Map<String, EventInfo> eventsById = new LinkedHashMap<>();
                    for (String[] row : get()) {
                        eventsById.put(row[0], new EventInfo(row[0], row[1]));
                    }
                    manuallyAddedEvents.forEach(eventsById::putIfAbsent);
                    updateEventChoices(eventsById);
                    eventLoadStatus.setText(events.isEmpty() ? "No events found." : "");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    eventLoadStatus.setText("Could not load events.");
                } catch (ExecutionException e) {
                    eventLoadStatus.setText("Could not load events.");
                } finally {
                    eventLoad = null;
                }
            }
        };
        eventLoad.execute();
    }

    private void updateEventChoices(Map<String, EventInfo> eventsById) {
        int selectedIndex = attendanceEventCombo.getSelectedIndex();
        String selectedId = selectedIndex >= 0 ? events.get(selectedIndex).id : null;
        Map<String, EventInfo> previousEvents = new LinkedHashMap<>();
        for (EventInfo event : events) {
            previousEvents.put(event.id, event);
        }

        events.clear();
        attendeesByEvent.keySet().retainAll(eventsById.keySet());
        DefaultComboBoxModel<String> summaryModel = new DefaultComboBoxModel<>();
        DefaultComboBoxModel<String> attendanceModel = new DefaultComboBoxModel<>();
        int nextIndex = 0;
        for (EventInfo event : eventsById.values()) {
            String id = event.id;
            EventInfo previous = previousEvents.get(id);
            if (previous != null) {
                event.waiting = previous.waiting;
            }
            if (id.equals(selectedId)) {
                nextIndex = events.size();
            }
            events.add(event);
            attendeesByEvent.computeIfAbsent(id, key -> new ArrayList<>());
            String label = event.name + " (" + id + ")";
            summaryModel.addElement(label);
            attendanceModel.addElement(label);
        }

        selectingEvent = true;
        eventCombo.setModel(summaryModel);
        attendanceEventCombo.setModel(attendanceModel);
        selectingEvent = false;
        selectEvent(events.isEmpty() ? -1 : nextIndex);
    }

    private void reloadAttendees() {
        if (attendeeLoad != null) {
            return;
        }
        loadStatus.setText("Loading attendance...");
        attendeeLoad = new SwingWorker<List<String[]>, Void>() {
            private final List<String[]> directory = new ArrayList<>();

            @Override
            protected List<String[]> doInBackground() throws Exception {
                for (String[] attendee : new AttendeeManager().getAllAttendees()) {
                    directory.add(attendee);
                }
                return new EventManager().getCheckedInRegistrations();
            }

            @Override
            protected void done() {
                try {
                    savedCheckIns = get();
                    managedAttendees = directory;
                    checkInsLoaded = true;
                    refreshSelectedEvent();
                    loadStatus.setText("");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    loadStatus.setText("Could not load attendance.");
                } catch (ExecutionException e) {
                    e.getCause().printStackTrace();
                    loadStatus.setText("Could not load attendance.");
                } finally {
                    attendeeLoad = null;
                }
            }
        };
        attendeeLoad.execute();
    }

    private static String eventKey(String eventLabel) {
        String event = eventLabel.trim();
        int idStart = event.lastIndexOf('(');
        String id = idStart >= 0 && event.endsWith(")")
                ? event.substring(idStart + 1, event.length() - 1).trim() : event;
        return id.toUpperCase(Locale.ROOT);
    }

    private void markSavedCheckIns(EventInfo event, Map<String, Object[]> rows) {
        for (String[] checkIn : savedCheckIns) {
            String label = checkIn[3];
            if (!matchesEvent(event, label)) {
                continue;
            }

            String attendeeId = checkIn[1];
            if (attendeeId == null) {
                for (Object[] row : rows.values()) {
                    String candidateId = row[0].toString();
                    if (checkIn[0].equals(EventManager.registrationIdFor(candidateId, label))) {
                        attendeeId = candidateId;
                        break;
                    }
                }
            }

            if (attendeeId == null) {
                rows.put("registration:" + checkIn[0],
                        new Object[]{"-", checkIn[2], "", CHECKED_IN});
            } else {
                String id = attendeeId.toUpperCase(Locale.ROOT);
                Object[] attendee = rows.get(id);
                if (attendee == null) {
                    rows.put(id, new Object[]{attendeeId, checkIn[2], "", CHECKED_IN});
                } else if (!CHECKED_OUT.equals(attendee[3])) {
                    rows.put(id, new Object[]{attendee[0], attendee[1], attendee[2], CHECKED_IN});
                }
            }
        }
    }

    // ================= INPUT (call these to put data in the reports) =================

    /** Adds a new event to both dropdowns. */
    public void addEvent(String id, String name) {
        Map<String, EventInfo> eventsById = new LinkedHashMap<>();
        for (EventInfo event : events) {
            eventsById.put(event.id, event);
        }
        EventInfo event = new EventInfo(id, name);
        if (eventsById.putIfAbsent(id, event) == null) {
            manuallyAddedEvents.put(id, event);
            updateEventChoices(eventsById);
        }
    }

    /** Adds a participant to an event, then refreshes the reports. */
    public void addAttendee(String eventId, String id, String name, String email, boolean checkedIn) {
        List<Object[]> list = attendeesByEvent.get(eventId);
        if (list == null) {
            return; // unknown event
        }
        list.add(new Object[]{id, name, email, checkedIn ? CHECKED_IN : REGISTERED});
        refreshSelectedEvent();
    }

    /** Sets how many people are on an event's waiting list. */
    public void setWaitingList(String eventId, int count) {
        for (EventInfo ev : events) {
            if (ev.id.equals(eventId)) {
                ev.waiting = count;
            }
        }
        refreshSelectedEvent();
    }

    private void refreshSelectedEvent() {
        selectEvent(attendanceEventCombo.getSelectedIndex());
    }

    /** Shows the chosen event everywhere: attendee list, event details and summary totals. */
    private void selectEvent(int index) {
        if (index < 0 || index >= events.size()) {
            tableModel.setRowCount(0);
            attendeeHeader.setText("Attendee List");
            totalRegisteredValue.setText("-");
            totalCheckedInValue.setText("-");
            attendanceRateValue.setText("-");
            waitingListValue.setText("-");
            return;
        }
        EventInfo ev = events.get(index);

        selectingEvent = true;
        attendanceEventCombo.setSelectedIndex(index);
        eventCombo.setSelectedIndex(index);
        selectingEvent = false;

        // Attendee List
        Map<String, Object[]> rows = new LinkedHashMap<>();
        for (Object[] row : attendeesByEvent.get(ev.id)) {
            rows.put(row[0].toString().toUpperCase(Locale.ROOT), row);
        }
        for (String[] attendee : managedAttendees) {
            if (matchesEvent(ev, attendee[3])) {
                String id = attendee[0].toUpperCase(Locale.ROOT);
                rows.putIfAbsent(id, new Object[]{attendee[0], attendee[1], attendee[2], DID_NOT_ATTEND});
            }
        }
        markSavedCheckIns(ev, rows);
        mergeSessionAttendees(ev, rows);

        int registered = 0;
        int checkedIn = 0;
        tableModel.setRowCount(0);
        for (Object[] row : rows.values()) {
            tableModel.addRow(row);
            if (CHECKED_IN.equals(row[3]) || CHECKED_OUT.equals(row[3])) {
                checkedIn++;
                registered++;
            } else if (REGISTERED.equals(row[3])) {
                registered++;
            }
        }
        attendeeHeader.setText("Attendee List - " + ev.name);

        String rate = registered == 0 ? "0%" : Math.round(100.0 * checkedIn / registered) + "%";
        totalRegisteredValue.setText(String.valueOf(registered));
        totalCheckedInValue.setText(checkInsLoaded ? String.valueOf(checkedIn) : STATUS_UNAVAILABLE);
        attendanceRateValue.setText(checkInsLoaded ? rate : STATUS_UNAVAILABLE);
        int waitingCount = Registration.getWaitingListCountForEvent(ev.id);
        if (waitingCount == 0 && ev.waiting > 0) {
            waitingCount = ev.waiting;
        }
        waitingListValue.setText(String.valueOf(waitingCount));
    }

    private void mergeSessionAttendees(EventInfo event, Map<String, Object[]> rows) {
        for (CheckInGUI.Attendee attendee : attendeeStore.getAll()) {
            if (!matchesEvent(event, attendee.getEvent())) {
                continue;
            }
            String id = attendee.getId().toUpperCase(Locale.ROOT);
            Object[] existing = rows.get(id);
            String status;
            if (attendee.isCheckedOut()) {
                status = CHECKED_OUT;
            } else if (attendee.isCheckedIn() || (existing != null && CHECKED_IN.equals(existing[3]))) {
                status = CHECKED_IN;
            } else {
                status = REGISTERED;
            }
            rows.put(id, new Object[]{attendee.getId(), attendee.getName(), attendee.getEmail(), status});
        }
    }

    private JPanel createAttendeeList() {
        tableModel = new DefaultTableModel(new String[]{"ID", "Name", "Email", "Status"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JTable(tableModel);
        styleTable(table, 70, 170, 190, 130);
        table.getColumnModel().getColumn(3).setCellRenderer(new StatusRenderer());

        JPanel card = createTableCard("Attendee List", table);
        attendeeHeader = (JLabel) ((BorderLayout) card.getLayout()).getLayoutComponent(BorderLayout.NORTH);
        return card;
    }

    /** Shared look for both tables. */
    private void styleTable(JTable t, int... columnWidths) {
        t.setFont(NORMAL);
        t.setForeground(TEXT);
        t.setRowHeight(34);
        t.setGridColor(GRID);
        t.setSelectionBackground(CARD_HEADER);
        t.setSelectionForeground(TEXT);
        t.setFillsViewportHeight(true);
        t.setIntercellSpacing(new Dimension(0, 1));
        for (int i = 0; i < columnWidths.length; i++) {
            t.getColumnModel().getColumn(i).setPreferredWidth(columnWidths[i]);
        }

        DefaultTableCellRenderer cellRenderer = new DefaultTableCellRenderer();
        cellRenderer.setBorder(new EmptyBorder(0, 12, 0, 0));
        t.setDefaultRenderer(Object.class, cellRenderer);

        JTableHeader header = t.getTableHeader();
        header.setReorderingAllowed(false);
        header.setPreferredSize(new Dimension(0, 34));
        header.setDefaultRenderer(new HeaderRenderer());
    }

    private JPanel createTableCard(String title, JTable t) {
        JScrollPane scrollPane = new JScrollPane(t);
        scrollPane.setBorder(new LineBorder(BORDER, 1, true));
        scrollPane.getViewport().setBackground(Color.WHITE);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(Color.WHITE);
        body.setBorder(new EmptyBorder(8, 8, 8, 8));
        body.add(scrollPane, BorderLayout.CENTER);

        return createCard(title, body, BOLD, 10);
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
        card.add(header, BorderLayout.NORTH);
        card.add(body, BorderLayout.CENTER);
        return card;
    }

    public JRadioButton getAttendanceRadio() {
        return attendanceRadio;
    }

    public JRadioButton getSummaryRadio() {
        return summaryRadio;
    }

    public JButton getGenerateBtn() {
        return generateBtn;
    }

    public JButton getBackBtn() {
        return backBtn;
    }

    public JComboBox<String> getEventCombo() {
        return eventCombo;
    }

    public JLabel getTotalRegisteredValue() {
        return totalRegisteredValue;
    }

    public JLabel getTotalCheckedInValue() {
        return totalCheckedInValue;
    }

    public JLabel getAttendanceRateValue() {
        return attendanceRateValue;
    }

    public JLabel getWaitingListValue() {
        return waitingListValue;
    }

    public JTable getTable() {
        return table;
    }

    public DefaultTableModel getTableModel() {
        return tableModel;
    }

    public JComboBox<String> getAttendanceEventCombo() {
        return attendanceEventCombo;
    }

    private static boolean matchesEvent(EventInfo event, String label) {
        if (label == null) {
            return false;
        }
        String key = eventKey(label);
        return key.equalsIgnoreCase(event.id) || key.equalsIgnoreCase(event.name.trim());
    }

    private static class EventInfo {

        final String id;
        final String name;
        int waiting = 0; // size of the waiting list

        EventInfo(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static class StatusRenderer extends DefaultTableCellRenderer {

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            JLabel label = (JLabel) super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            label.setBorder(new EmptyBorder(0, 12, 0, 0));
            if (!isSelected) {
                if (CHECKED_IN.equals(value)) {
                    label.setForeground(GREEN);
                } else if (CHECKED_OUT.equals(value)) {
                    label.setForeground(PRIMARY);
                } else if (DID_NOT_ATTEND.equals(value)) {
                    label.setForeground(RED);
                } else {
                    label.setForeground(TEXT);
                }
            }
            return label;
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

    private static class RadioIcon implements Icon {

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            if (((AbstractButton) c).isSelected()) {
                g2.setColor(PRIMARY);
                g2.fillOval(x, y, 16, 16);
                g2.setColor(Color.WHITE);
                g2.fillOval(x + 5, y + 5, 6, 6);
            } else {
                g2.setColor(Color.WHITE);
                g2.fillOval(x, y, 16, 16);
                g2.setColor(RADIO_BORDER);
                g2.drawOval(x, y, 15, 15);
            }
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }
    }

    private static class RoundedButton extends JButton {

        private final boolean primary;

        public RoundedButton(String text) {
            this(text, true);
        }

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