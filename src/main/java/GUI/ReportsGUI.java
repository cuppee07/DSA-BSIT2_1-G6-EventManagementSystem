package GUI;

import service.AttendeeManager;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
    private JRadioButton feedbackRadio = createRadio("Feedback Report", false);
    private RoundedButton generateBtn = new RoundedButton("Generate");
    private RoundedButton backBtn = new RoundedButton("Back", false);

    private JComboBox<String> eventCombo = new JComboBox<>();
    private JLabel totalRegisteredValue = new JLabel("-");
    private JLabel totalCheckedInValue = new JLabel("-");
    private JLabel attendanceRateValue = new JLabel("-");
    private JLabel waitingListValue = new JLabel("-");

    private static final String ATTENDANCE_VIEW = "Attendance Report";
    private static final String SUMMARY_VIEW = "Event Summary";
    private static final String FEEDBACK_VIEW = "Feedback Report";
    private static final String STATUS_UNAVAILABLE = "Unavailable";
    private static final String CHECKED_IN = "Checked-in";
    private static final String CHECKED_OUT = "Checked Out";
    private static final String REGISTERED = "Registered";
    private static final String DID_NOT_ATTEND = "Did Not Attend";

    private DefaultTableModel tableModel;      // attendee list
    private JTable table;

    private JComboBox<String> feedbackEventCombo = new JComboBox<>();
    private DefaultTableModel feedbackTableModel;
    private JTable feedbackTable;

    // event dropdown of the Attendance Report (Event Summary has its own: eventCombo)
    private JComboBox<String> attendanceEventCombo = new JComboBox<>();

    private final RegistrationService registrationService = new RegistrationService();
    private final List<EventInfo> events = new ArrayList<>();
    private final Map<String, EventInfo> manuallyAddedEvents = new LinkedHashMap<>();
    private SwingWorker<List<String[]>, Void> eventLoad;
    private boolean selectingEvent; // stops the dropdowns from triggering each other

    private JLabel attendeeHeader; // title of the Attendee List card
    // Attendees supplied through the report API.
    private final Map<String, List<Object[]>> attendeesByEvent = new LinkedHashMap<>();
    private final CheckInGUI.AttendeeStore attendeeStore = CheckInGUI.AttendeeStore.getInstance();
    private final Consumer<CheckInGUI.Attendee> onRegistered = attendee ->
            SwingUtilities.invokeLater(() -> {
                if (isDisplayable()) {
                    refreshSelectedEvent();
                    refreshFeedbackReport();
                }
            });
    private List<String[]> managedAttendees = Collections.emptyList();
    private List<String[]> savedCheckIns = Collections.emptyList();
    private boolean checkInsLoaded;
    private SwingWorker<List<String[]>, Void> attendeeLoad;
    private final JLabel eventLoadStatus = new JLabel();
    private final JLabel loadStatus = new JLabel();

    private JPanel reportCards;  // switches between the report views
    private JPanel attendanceView;
    private JPanel summaryView;
    private JPanel feedbackView;
    private JLabel rightHeader;  // title of the right-side card

    public ReportsGUI() {
        super("Event Management System");

        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setSize(1000, 650);
        setLocationRelativeTo(null);
        setResizable(false);

        JPanel mainPanel = new JPanel();
        mainPanel.setLayout(null);
        mainPanel.setBackground(WINDOW_BG);

        JPanel leftSide = createLeftSide();
        leftSide.setBounds(14, 14, 290, 582);

        JPanel rightSide = createRightSide();
        rightSide.setBounds(320, 14, 652, 582);

        mainPanel.add(leftSide);
        mainPanel.add(rightSide);
        setContentPane(mainPanel);

        backBtn.addActionListener(e -> goBack());
        generateBtn.addActionListener(e -> reloadReports());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                attendeeStore.addRegistrationListener(onRegistered);
                reloadReports();
            }

            @Override
            public void windowActivated(WindowEvent e) {
                refreshSelectedEvent();
                refreshFeedbackReport();
            }

            @Override
            public void windowClosed(WindowEvent e) {
                attendeeStore.removeRegistrationListener(onRegistered);
            }
        });

        // switch the right side when a report is selected
        attendanceRadio.addActionListener(e -> showReport(ATTENDANCE_VIEW));
        summaryRadio.addActionListener(e -> showReport(SUMMARY_VIEW));
        feedbackRadio.addActionListener(e -> showReport(FEEDBACK_VIEW));
    }

    /** Shows the chosen report on the right side and updates its title. */
    private void showReport(String view) {
        attendanceView.setVisible(ATTENDANCE_VIEW.equals(view));
        summaryView.setVisible(SUMMARY_VIEW.equals(view));
        feedbackView.setVisible(FEEDBACK_VIEW.equals(view));
        rightHeader.setText(view);
        if (FEEDBACK_VIEW.equals(view)) {
            refreshFeedbackReport();
        } else {
            refreshSelectedEvent();
        }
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
        group.add(feedbackRadio);

        JPanel body = new JPanel();
        body.setLayout(null);
        body.setBackground(Color.WHITE);

        attendanceRadio.setBounds(20, 20, 240, 28);
        summaryRadio.setBounds(20, 60, 240, 28);
        feedbackRadio.setBounds(20, 100, 240, 28);
        generateBtn.setBounds(20, 150, 248, 44);

        eventLoadStatus.setFont(NORMAL);
        eventLoadStatus.setForeground(TEXT);
        eventLoadStatus.setBounds(20, 204, 248, 22);

        loadStatus.setFont(NORMAL);
        loadStatus.setForeground(TEXT);
        loadStatus.setBounds(20, 228, 248, 22);

        backBtn.setBounds(20, 476, 110, 38);

        body.add(attendanceRadio);
        body.add(summaryRadio);
        body.add(feedbackRadio);
        body.add(generateBtn);
        body.add(eventLoadStatus);
        body.add(loadStatus);
        body.add(backBtn);

        return createCard("Select Report", body, BOLD, 38);
    }

    private JRadioButton createRadio(String text, boolean selected) {
        JRadioButton radio = new JRadioButton(text, selected);
        radio.setFont(selected ? BOLD : NORMAL);
        radio.setForeground(TEXT);
        radio.setIcon(new RadioIcon());
        radio.setIconTextGap(12);
        radio.setOpaque(false);
        radio.setFocusPainted(false);
        radio.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        radio.addChangeListener(e -> radio.setFont(radio.isSelected() ? BOLD : NORMAL));
        return radio;
    }

    private JPanel createRightSide() {
        reportCards = new JPanel();
        reportCards.setLayout(null);
        reportCards.setBackground(Color.WHITE);

        attendanceView = createAttendanceView();
        attendanceView.setBounds(0, 0, 622, 496);
        attendanceView.setVisible(true);

        summaryView = createSummaryView();
        summaryView.setBounds(0, 0, 622, 496);
        summaryView.setVisible(false);

        feedbackView = createFeedbackView();
        feedbackView.setBounds(0, 0, 622, 496);
        feedbackView.setVisible(false);

        reportCards.add(attendanceView);
        reportCards.add(summaryView);
        reportCards.add(feedbackView);
        reportCards.setBounds(14, 14, 622, 496);

        JPanel body = new JPanel();
        body.setLayout(null);
        body.setBackground(Color.WHITE);
        body.add(reportCards);

        JPanel card = createCard(ATTENDANCE_VIEW, body, BIG, 44);
        rightHeader = (JLabel) card.getComponent(0);

        // choosing an event in either attendance/summary dropdown updates both reports
        java.awt.event.ActionListener onPick = e -> {
            if (!selectingEvent) {
                selectEvent(((JComboBox<?>) e.getSource()).getSelectedIndex());
            }
        };
        attendanceEventCombo.addActionListener(onPick);
        eventCombo.addActionListener(onPick);
        feedbackEventCombo.addActionListener(e -> refreshFeedbackReport());
        selectEvent(-1);
        refreshFeedbackReport();

        return card;
    }

    /** Attendance Report: event dropdown on top (like Event Summary), attendee list below. */
    private JPanel createAttendanceView() {
        JPanel view = new JPanel();
        view.setLayout(null);
        view.setBackground(Color.WHITE);

        JPanel eventRow = createEventRow(attendanceEventCombo);
        eventRow.setBounds(0, 0, 622, 36);

        JPanel listCard = createAttendeeList();
        listCard.setBounds(0, 48, 622, 448);

        view.add(eventRow);
        view.add(listCard);
        return view;
    }

    /** Event Summary: event picker and the totals. */
    private JPanel createSummaryView() {
        JPanel view = new JPanel();
        view.setLayout(null);
        view.setBackground(Color.WHITE);

        JPanel eventRow = createEventRow(eventCombo);
        eventRow.setBounds(0, 0, 622, 36);

        JPanel statsBox = createStatsBox();
        statsBox.setBounds(0, 48, 622, 185);

        view.add(eventRow);
        view.add(statsBox);
        return view;
    }

    /** Feedback Report: event filter dropdown and feedback table. */
    private JPanel createFeedbackView() {
        JPanel view = new JPanel();
        view.setLayout(null);
        view.setBackground(Color.WHITE);

        JPanel eventRow = createEventRow(feedbackEventCombo);
        eventRow.setBounds(0, 0, 622, 36);

        feedbackTableModel = new DefaultTableModel(
                new String[]{"Attendee", "Event", "Rating", "Comments", "Submitted"}, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        feedbackTable = new JTable(feedbackTableModel);
        styleTable(feedbackTable, 110, 145, 75, 165, 125);

        JPanel tableCard = createTableCard("Attendee Feedback", feedbackTable);
        tableCard.setBounds(0, 48, 622, 448);

        view.add(eventRow);
        view.add(tableCard);
        return view;
    }

    private JPanel createEventRow(JComboBox<String> combo) {
        JLabel eventLabel = new JLabel("Event:");
        eventLabel.setFont(NORMAL);
        eventLabel.setForeground(TEXT);
        eventLabel.setBounds(0, 3, 80, 30);

        combo.setFont(NORMAL);
        combo.setBackground(Color.WHITE);
        combo.setBounds(86, 0, 536, 36);

        JPanel row = new JPanel();
        row.setLayout(null);
        row.setBackground(Color.WHITE);
        row.add(eventLabel);
        row.add(combo);
        return row;
    }

    private JPanel createStatsBox() {
        JPanel box = new JPanel();
        box.setLayout(null);
        box.setBackground(Color.WHITE);
        box.setBorder(new LineBorder(BORDER, 1, true));

        addStatRow(box, 0, "Total Registered:", totalRegisteredValue);
        addStatRow(box, 1, "Total Checked-in:", totalCheckedInValue);
        addStatRow(box, 2, "Attendance Rate:", attendanceRateValue);
        addStatRow(box, 3, "Waiting List:", waitingListValue);
        return box;
    }

    private void addStatRow(JPanel panel, int row, String labelText, JLabel valueLabel) {
        int y = 16 + (row * 38);

        JLabel label = new JLabel(labelText);
        label.setFont(NORMAL);
        label.setForeground(TEXT);
        label.setBounds(18, y, 190, 24);
        panel.add(label);

        valueLabel.setFont(NORMAL);
        valueLabel.setForeground(TEXT);
        valueLabel.setBounds(216, y, 380, 24);
        panel.add(valueLabel);
    }

    private void reloadReports() {
        reloadEvents();
        reloadAttendees();
        refreshFeedbackReport();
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
        String selectedId = selectedIndex >= 0 && selectedIndex < events.size()
                ? events.get(selectedIndex).id : null;
        String previousFeedbackFilter = (String) feedbackEventCombo.getSelectedItem();

        Map<String, EventInfo> previousEvents = new LinkedHashMap<>();
        for (EventInfo event : events) {
            previousEvents.put(event.id, event);
        }

        events.clear();
        attendeesByEvent.keySet().retainAll(eventsById.keySet());
        DefaultComboBoxModel<String> summaryModel = new DefaultComboBoxModel<>();
        DefaultComboBoxModel<String> attendanceModel = new DefaultComboBoxModel<>();
        DefaultComboBoxModel<String> feedbackModel = new DefaultComboBoxModel<>();
        feedbackModel.addElement("All Events");

        Set<String> seenLabels = new LinkedHashSet<>();
        seenLabels.add("All Events");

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
            if (seenLabels.add(label)) {
                feedbackModel.addElement(label);
            }
        }

        for (Object[] fbRow : registrationService.getFeedbackRows("All Events")) {
            String fbEvent = fbRow[1] != null ? fbRow[1].toString().trim() : "";
            if (!fbEvent.isEmpty() && seenLabels.add(fbEvent)) {
                feedbackModel.addElement(fbEvent);
            }
        }

        selectingEvent = true;
        eventCombo.setModel(summaryModel);
        attendanceEventCombo.setModel(attendanceModel);
        feedbackEventCombo.setModel(feedbackModel);
        if (previousFeedbackFilter != null && seenLabels.contains(previousFeedbackFilter)) {
            feedbackEventCombo.setSelectedItem(previousFeedbackFilter);
        }
        selectingEvent = false;

        selectEvent(events.isEmpty() ? -1 : nextIndex);
        refreshFeedbackReport();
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

    private void refreshFeedbackReport() {
        if (feedbackTableModel == null) {
            return;
        }
        feedbackTableModel.setRowCount(0);
        Object selected = feedbackEventCombo.getSelectedItem();
        String filter = selected != null ? selected.toString() : "All Events";
        for (Object[] row : registrationService.getFeedbackRows(filter)) {
            feedbackTableModel.addRow(row);
        }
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

        String eventLabel = ev.name + " (" + ev.id + ")";
        int dbWaiting = registrationService.getWaitingListCountForEvent(eventLabel);
        if (dbWaiting == 0) {
            dbWaiting = registrationService.getWaitingListCountForEvent(ev.id);
        }
        int memWaiting = Registration.getWaitingListCountForEvent(eventLabel);
        if (memWaiting == 0) {
            memWaiting = Registration.getWaitingListCountForEvent(ev.id);
        }
        int waitingCount = Math.max(ev.waiting, Math.max(dbWaiting, memWaiting));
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
        attendeeHeader = (JLabel) card.getComponent(0);
        return card;
    }

    /** Shared look for tables. */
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
        scrollPane.setBounds(8, 8, 604, 392);

        JPanel body = new JPanel();
        body.setLayout(null);
        body.setBackground(Color.WHITE);
        body.add(scrollPane);

        return createCard(title, body, BOLD, 36);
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
        header.setBounds(1, 1, 620, headerHeight);

        body.setBounds(1, headerHeight + 1, 620, 460);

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

    public JRadioButton getAttendanceRadio() {
        return attendanceRadio;
    }

    public JRadioButton getSummaryRadio() {
        return summaryRadio;
    }

    public JRadioButton getFeedbackRadio() {
        return feedbackRadio;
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

    public JComboBox<String> getFeedbackEventCombo() {
        return feedbackEventCombo;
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

    public JTable getFeedbackTable() {
        return feedbackTable;
    }

    public DefaultTableModel getFeedbackTableModel() {
        return feedbackTableModel;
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
            if (!isEnabled()) {
                color = (primary ? PRIMARY : SECONDARY).darker();
            } else if (getModel().isRollover()) {
                color = primary ? PRIMARY_HOVER : SECONDARY_HOVER;
            } else {
                color = primary ? PRIMARY : SECONDARY;
            }

            g2.setColor(color);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
            g2.dispose();

            super.paintComponent(g);
        }
    }
}