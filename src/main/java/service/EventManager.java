package service;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class EventManager {

    private final String URL =
            "jdbc:mysql://localhost:3306/event_db";

    private final String USER = "root";

    private final String PASSWORD = "*Cuppee07*";

    // Database connection
    private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(
                URL, USER, PASSWORD);
    }

    // Add event
    public boolean addEvent(
            String id, String name, String date,
            String category, int attendees) {

        String sql = "INSERT INTO events "
                + "(event_id, event_name, event_date, category, attendees) "
                + "VALUES (?, ?, ?, ?, ?)";

        try (Connection conn = getConnection();
             PreparedStatement pst = conn.prepareStatement(sql)) {

            pst.setString(1, id);
            pst.setString(2, name);
            pst.setString(3, date);
            pst.setString(4, category);
            pst.setInt(5, attendees);

            pst.executeUpdate();

            return true;

        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // Retrieve all events
    public List<String[]> getAllEvents() {

        List<String[]> events = new ArrayList<>();

        String sql = "SELECT * FROM events";

        try (Connection conn = getConnection();
             PreparedStatement pst = conn.prepareStatement(sql);
             ResultSet rs = pst.executeQuery()) {

            while (rs.next()) {

                events.add(new String[]{
                    rs.getString("event_id"),
                    rs.getString("event_name"),
                    rs.getString("event_date"),
                    rs.getString("category"),
                    rs.getString("attendees")
                });
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return events;
    }

    public LocalDateTime saveCheckIn(String attendeeId, String attendeeName, String eventName)
            throws SQLException {
        String registrationId = registrationIdFor(attendeeId, eventName);
        String insert = "INSERT INTO registrations "
                + "(registration_id, attendee_id, attendee_name, event_name, status) "
                + "VALUES (?, ?, ?, ?, 'Checked-In') "
                + "ON DUPLICATE KEY UPDATE attendee_id = COALESCE(attendee_id, ?)";
        String select = "SELECT checked_in_at FROM registrations WHERE registration_id = ?";

        try (Connection conn = getConnection();
             PreparedStatement save = conn.prepareStatement(insert);
             PreparedStatement read = conn.prepareStatement(select)) {
            save.setString(1, registrationId);
            save.setString(2, attendeeId);
            save.setString(3, attendeeName);
            save.setString(4, eventName);
            save.setString(5, attendeeId);
            save.executeUpdate();

            read.setString(1, registrationId);
            try (ResultSet result = read.executeQuery()) {
                if (result.next()) {
                    Timestamp checkedInAt = result.getTimestamp("checked_in_at");
                    if (checkedInAt != null) {
                        return checkedInAt.toLocalDateTime();
                    }
                }
            }
        }
        throw new SQLException("Check-in time was missing for registration " + registrationId);
    }

    /** Matches older saved check-ins that have a registration ID but no attendee ID. */
    public static String registrationIdFor(String attendeeId, String eventName) {
        String id = attendeeId.toUpperCase(Locale.ROOT);
        String key = id.length() + ":" + id + eventName;
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** Returns registration ID, attendee ID, attendee name and event label for each check-in. */
    public List<String[]> getCheckedInRegistrations() throws SQLException {
        List<String[]> checkIns = new ArrayList<>();
        String sql = "SELECT registration_id, attendee_id, attendee_name, event_name "
                + "FROM registrations WHERE status = ?";
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, "Checked-In");
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    checkIns.add(new String[]{
                        rows.getString("registration_id"), rows.getString("attendee_id"),
                        rows.getString("attendee_name"), rows.getString("event_name")
                    });
                }
            }
        }
        return checkIns;
    }

    // Update event
    public boolean updateEvent(
            String oldId, String id, String name,
            String date, String category) {

        String sql = "UPDATE events SET event_id=?, "
                + "event_name=?, event_date=?, category=? "
                + "WHERE event_id=?";

        try (Connection conn = getConnection();
             PreparedStatement pst = conn.prepareStatement(sql)) {

            pst.setString(1, id);
            pst.setString(2, name);
            pst.setString(3, date);
            pst.setString(4, category);
            pst.setString(5, oldId);

            return pst.executeUpdate() > 0;

        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

    // Delete event
    public boolean deleteEvent(String id) {

        String sql = "DELETE FROM events WHERE event_id=?";

        try (Connection conn = getConnection();
             PreparedStatement pst = conn.prepareStatement(sql)) {

            pst.setString(1, id);

            return pst.executeUpdate() > 0;

        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        }
    }

}