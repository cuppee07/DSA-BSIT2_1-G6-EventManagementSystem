/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package GUI;

/**
 *
 * @author Carine
 */
import java.awt.*;
import java.awt.image.*;
import java.awt.event.*;

import javax.imageio.ImageIO;
import javax.swing.*;

public class Dashboard extends JFrame implements ActionListener {

    private static final int FRAME_WIDTH = 1000;
    private static final int FRAME_HEIGHT = 600;
    private static final int SIDEBAR_WIDTH = 220;

    private JPanel sidebar;
    private JPanel mainPanel;
    private JPanel topPanel;
    private JPanel contentPanel;
    private JPanel titlePanel;
    private JPanel cardPanel;

    private JLabel lblWelcome;
    private JLabel lblSubtitle;

    private JButton btnMenu;
    private JButton btnDashboard;
    private JButton btnEvents;
    private JButton btnAttendees;
    private JButton btnRegistration;
    private JButton btnCheckIn;
    private JButton btnReports;
    private JButton btnLogout;

    private JButton cardEvents;
    private JButton cardAttendees;
    private JButton cardRegistration;
    private JButton cardCheckIn;
    private JButton cardReports;

    private static String loggedInUser = "Admin";

    Color NAVY = new Color(41, 54, 80);
    Color LAVENDER = new Color(128, 100, 162);
    Color LIGHT_LAVENDER = new Color(240, 235, 247);
    Color SOFT_LAVENDER = new Color(228, 220, 240);
    Color TEXT = new Color(41, 49, 61);
    Color GRAY = new Color(107, 111, 120);
    Color BORDER = new Color(212, 201, 226);

    Dashboard() {
        this(loggedInUser);
    }

    Dashboard(String username) {
        if (username != null && !username.trim().isEmpty()) {
            loggedInUser = username.trim();
        }

        setTitle("EventEase");
        setSize(FRAME_WIDTH, FRAME_HEIGHT);
        setLocationRelativeTo(null);
        setResizable(false);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(null);
        getContentPane().setBackground(Color.WHITE);

        int contentHeight = getContentPane().getHeight() > 0 ? getContentPane().getHeight() : 561;

        sidebar = new JPanel();
        sidebar.setLayout(null);
        sidebar.setBounds(0, 0, SIDEBAR_WIDTH, contentHeight);
        sidebar.setBackground(LIGHT_LAVENDER);

        btnDashboard = createSideBarButton("Dashboard", "dashboard.png", 35);
        btnEvents = createSideBarButton("Manage Events", "events.png", 90);
        btnAttendees = createSideBarButton("Manage Attendees", "attendees.png", 145);
        btnRegistration = createSideBarButton("Registration", "registration.png", 200);
        btnCheckIn = createSideBarButton("Check-in", "check-in.png", 255);
        btnReports = createSideBarButton("Reports", "reports.png", 310);
        btnLogout = createSideBarButton("Logout", "logout.png", 450);

        btnDashboard.setFont(new Font("Arial", Font.BOLD, 14));
        btnDashboard.setBackground(SOFT_LAVENDER);
        btnDashboard.setForeground(NAVY);

        sidebar.add(btnDashboard);
        sidebar.add(btnEvents);
        sidebar.add(btnAttendees);
        sidebar.add(btnRegistration);
        sidebar.add(btnCheckIn);
        sidebar.add(btnReports);
        sidebar.add(btnLogout);

        mainPanel = new JPanel();
        mainPanel.setLayout(null);
        mainPanel.setBackground(Color.WHITE);

        topPanel = new JPanel();
        topPanel.setLayout(null);
        topPanel.setBackground(Color.WHITE);

        btnMenu = new JButton();
        btnMenu.setIcon(resizeIcon("menu.png", 35, 35));
        btnMenu.setBounds(10, 10, 42, 42);
        btnMenu.setBackground(Color.WHITE);
        btnMenu.setBorderPainted(false);
        btnMenu.setFocusPainted(false);
        btnMenu.setContentAreaFilled(false);
        btnMenu.addActionListener(e -> toggleSidebar());
        topPanel.add(btnMenu);

        contentPanel = new JPanel();
        contentPanel.setLayout(null);
        contentPanel.setBackground(Color.WHITE);

        titlePanel = new JPanel();
        titlePanel.setLayout(null);
        titlePanel.setBackground(Color.WHITE);

        lblWelcome = new JLabel("Welcome, " + loggedInUser + "!");
        lblWelcome.setFont(new Font("Arial", Font.BOLD, 24));
        lblWelcome.setForeground(NAVY);
        lblWelcome.setBounds(20, 12, 500, 32);

        lblSubtitle = new JLabel("How can I help you today?");
        lblSubtitle.setFont(new Font("Arial", Font.PLAIN, 14));
        lblSubtitle.setForeground(GRAY);
        lblSubtitle.setBounds(20, 46, 400, 22);

        titlePanel.add(lblWelcome);
        titlePanel.add(lblSubtitle);

        cardPanel = new JPanel();
        cardPanel.setLayout(null);
        cardPanel.setBackground(Color.WHITE);

        cardEvents = createCardButton("Manage Events", "events.png");
        cardAttendees = createCardButton("Manage Attendees", "attendees.png");
        cardRegistration = createCardButton("Registration", "registration.png");
        cardCheckIn = createCardButton("Check-in", "check-in.png");
        cardReports = createCardButton("Reports", "reports.png");

        cardPanel.add(cardEvents);
        cardPanel.add(cardAttendees);
        cardPanel.add(cardRegistration);
        cardPanel.add(cardCheckIn);
        cardPanel.add(cardReports);

        contentPanel.add(titlePanel);
        contentPanel.add(cardPanel);

        mainPanel.add(topPanel);
        mainPanel.add(contentPanel);

        add(sidebar);
        add(mainPanel);

        sidebar.setVisible(false);
        layoutMainArea();

        setVisible(true);
    }

    private void layoutMainArea() {
        int paneWidth = getContentPane().getWidth() > 0 ? getContentPane().getWidth() : FRAME_WIDTH;
        int paneHeight = getContentPane().getHeight() > 0 ? getContentPane().getHeight() : 561;

        sidebar.setBounds(0, 0, SIDEBAR_WIDTH, paneHeight);

        int mainX = sidebar.isVisible() ? SIDEBAR_WIDTH : 0;
        int mainWidth = paneWidth - mainX;
        mainPanel.setBounds(mainX, 0, mainWidth, paneHeight);

        int topHeight = 56;
        topPanel.setBounds(0, 0, mainWidth, topHeight);

        int contentHeight = Math.max(0, paneHeight - topHeight);
        contentPanel.setBounds(0, topHeight, mainWidth, contentHeight);

        int titleHeight = 74;
        titlePanel.setBounds(0, 0, mainWidth, titleHeight);

        int cardAreaX = 30;
        int cardAreaY = titleHeight + 10;
        int cardAreaW = Math.max(0, mainWidth - (cardAreaX * 2));
        int cardAreaH = Math.max(0, contentHeight - cardAreaY - 24);
        cardPanel.setBounds(cardAreaX, cardAreaY, cardAreaW, cardAreaH);

        int cols = 3;
        int rows = 2;
        int hGap = 20;
        int vGap = 20;
        int cardW = Math.max(100, (cardAreaW - (hGap * (cols - 1))) / cols);
        int cardH = Math.max(80, (cardAreaH - (vGap * (rows - 1))) / rows);

        JButton[] cards = {cardEvents, cardAttendees, cardRegistration, cardCheckIn, cardReports};
        for (int i = 0; i < cards.length; i++) {
            int r = i / cols;
            int c = i % cols;
            cards[i].setBounds(c * (cardW + hGap), r * (cardH + vGap), cardW, cardH);
        }
    }

    private void toggleSidebar() {
        sidebar.setVisible(!sidebar.isVisible());
        layoutMainArea();
        revalidate();
        repaint();
    }

    private void setSelectedButton(JButton selected) {
        JButton[] buttons = {
            btnDashboard,
            btnEvents,
            btnAttendees,
            btnRegistration,
            btnCheckIn,
            btnReports,
            btnLogout
        };

        for (JButton button : buttons) {
            button.setFont(new Font("Arial", Font.PLAIN, 13));
            button.setBackground(LIGHT_LAVENDER);
        }

        selected.setFont(new Font("Arial", Font.BOLD, 13));
        selected.setBackground(SOFT_LAVENDER);
    }

    private JButton createSideBarButton(String text, String iconName, int y) {
        JButton button = new JButton(text);
        button.setBounds(10, y, 200, 40);
        button.setFont(new Font("Arial", Font.PLAIN, 13));

        button.setBackground(LIGHT_LAVENDER);
        button.setForeground(NAVY);

        button.setBorderPainted(false);
        button.setFocusPainted(false);

        button.setHorizontalAlignment(SwingConstants.LEFT);

        ImageIcon icon = resizeIcon(iconName, 30, 30);

        button.setIcon(icon);
        button.setIconTextGap(12);

        button.addActionListener(this);

        return button;
    }

    private JButton createCardButton(String text, String iconName) {
        JButton button = new JButton();
        button.setLayout(null);
        button.setFont(new Font("Arial", Font.BOLD, 16));

        button.setBackground(LIGHT_LAVENDER);
        button.setForeground(NAVY);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createLineBorder(BORDER));

        ImageIcon icon = resizeIcon(iconName, 55, 55);

        button.setIcon(icon);
        button.setText(text);

        button.setHorizontalTextPosition(SwingConstants.CENTER);
        button.setVerticalTextPosition(SwingConstants.BOTTOM);
        button.setIconTextGap(10);

        button.addActionListener(this);

        return button;
    }

    private ImageIcon resizeIcon(String iconName, int width, int height) {
        java.net.URL iconURL = getClass().getResource("/GUIicons/" + iconName);
        if (iconURL == null) {
            System.out.println("Icon not found: " + iconName);
            return null;
        }
        try {
            BufferedImage original = ImageIO.read(iconURL);
            int minX = original.getWidth();
            int minY = original.getHeight();

            int maxX = -1;
            int maxY = -1;

            for (int y = 0; y < original.getHeight(); y++) {
                for (int x = 0; x < original.getWidth(); x++) {
                    int alpha = (original.getRGB(x, y) >> 24) & 0xff;
                    if (alpha > 10) {
                        minX = Math.min(minX, x);
                        minY = Math.min(minY, y);

                        maxX = Math.max(maxX, x);
                        maxY = Math.max(maxY, y);
                    }
                }
            }
            if (maxX == -1) {
                return null;
            }
            BufferedImage cropped = original.getSubimage(minX, minY, maxX - minX + 1, maxY - minY + 1);
            int padding = 2;
            int targetWidth = width - (padding * 2);
            int targetHeight = height - (padding * 2);
            double scale = Math.min((double) targetWidth / cropped.getWidth(), (double) targetHeight / cropped.getHeight());
            int newWidth = (int) (cropped.getWidth() * scale);
            int newHeight = (int) (cropped.getHeight() * scale);
            BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = resized.createGraphics();
            g2.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC
            );
            g2.setRenderingHint(
                    RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY
            );
            g2.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON
            );
            int x = (width - newWidth) / 2;
            int y = (height - newHeight) / 2;
            g2.drawImage(
                    cropped,
                    x,
                    y,
                    newWidth,
                    newHeight,
                    null
            );
            g2.dispose();
            return new ImageIcon(resized);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        if (e.getSource() == btnDashboard) {
            setSelectedButton(btnDashboard);
        } else if (e.getSource() == btnEvents || e.getSource() == cardEvents) {
            setSelectedButton(btnEvents);
            dispose();
            new ManageEventGui().setVisible(true);
        } else if (e.getSource() == btnAttendees || e.getSource() == cardAttendees) {
            setSelectedButton(btnAttendees);
            dispose();
            new AttendeePanel().setVisible(true);
        } else if (e.getSource() == btnRegistration || e.getSource() == cardRegistration) {
            setSelectedButton(btnRegistration);
            dispose();
            new Registration().setVisible(true);
        } else if (e.getSource() == btnCheckIn || e.getSource() == cardCheckIn) {
            setSelectedButton(btnCheckIn);
            dispose();
            new CheckInGUI().setVisible(true);
        } else if (e.getSource() == btnReports || e.getSource() == cardReports) {
            setSelectedButton(btnReports);
            dispose();
            new ReportsGUI().setVisible(true);
        } else if (e.getSource() == btnLogout) {
            setSelectedButton(btnLogout);
            int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to log out?", "Logout", JOptionPane.YES_NO_OPTION);
            if (confirm == JOptionPane.YES_OPTION) {
                dispose();
                new Login().setVisible(true);
            }
        }
    }
}