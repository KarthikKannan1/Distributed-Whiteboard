
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.Socket;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.swing.*;
import javax.swing.border.TitledBorder;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * @author Karthik Kannan (1739619)
 */
public class WhiteBoardGUI extends JFrame {

    private final String username;
    private final boolean isManager;
    private final WhiteBoardServer server;

    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;

    private BufferedImage canvasImage;
    private Graphics2D canvasGraphics;
    private JPanel canvas;

    private String currentTool = "FREEHAND";
    private Color currentColor = Color.BLACK;
    private int brushSize = 3;
    private String currentFont = "Arial";
    private int fontSize = 14;
    private int startX, startY, endX, endY;
    private boolean drawing = false;

    private JTextArea chatArea;
    private JTextField chatInput;
    private DefaultListModel<String> userListModel;
    private DefaultListModel<String> pendingListModel;
    private JList<String> userList;
    private JLabel statusLabel;
    private JLabel drawingIndicator;
    private String currentFilePath;
    private boolean manualClose = false;

    // Constructed the whiteboard GUI, connect to the server, and start the background listener thread.
    public WhiteBoardGUI(String username, boolean isManager, String serverIP,
            int serverPort, WhiteBoardServer server) {
        this.username = username;
        this.isManager = isManager;
        this.server = server;

        if (isManager) {
            String sessionId = LocalDateTime.now()
                    .format(DateTimeFormatter.ofPattern("MMM-dd_HH-mm-ss"));
            currentFilePath = "saves/whiteboard_" + sessionId + ".json";
            new File("saves").mkdirs();
        }

        connectToServer(serverIP, serverPort);
        initializeGUI();

        Thread listenerThread = new Thread(this::listenForMessages);
        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    /**
     * I setup a TCP connection to the server which sends a JOIN_REQUEST. It
     * exits if the connection is refused or the join is denied.
     */
    private void connectToServer(String serverIP, int serverPort) {
        try {
            socket = new Socket(serverIP, serverPort);
            out = new PrintWriter(socket.getOutputStream(), true);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream()));

            JSONObject joinRequest = new JSONObject();
            joinRequest.put("action", "JOIN_REQUEST");
            joinRequest.put("username", username);
            joinRequest.put("isManager", isManager);
            out.println(joinRequest);

            JSONObject response = new JSONObject(in.readLine());
            if (response.getString("action").equals("JOIN_DENIED")) {
                JOptionPane.showMessageDialog(null, response.getString("message"),
                        "Join Denied", JOptionPane.ERROR_MESSAGE);
                System.exit(0);
            }

        } catch (IOException e) {
            JOptionPane.showMessageDialog(null,
                    "The whiteboard session has not started yet. Please try again later.",
                    "Connection Error", JOptionPane.ERROR_MESSAGE);
            System.exit(0);
        }
    }

    // Built and arranged all GUI components.
    private void initializeGUI() {
        setTitle("Distributed Whiteboard - " + username + (isManager ? " (Manager)" : ""));
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setLayout(new BorderLayout());
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                handleClose();
            }
        });

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            if (isManager && server != null && currentFilePath != null && !manualClose) {
                try {
                    String json = server.getWhiteboardState().serialize();
                    BufferedWriter writer = new BufferedWriter(new FileWriter(currentFilePath));
                    writer.write(json);
                    writer.close();
                    System.out.println("[Server] Auto-saved on shutdown: " + currentFilePath);
                } catch (IOException e) {
                    System.err.println("[Server] Auto-save failed: " + e.getMessage());
                }
            }
        }));

        setJMenuBar(createMenuBar());
        add(createToolPanel(), BorderLayout.NORTH);
        JPanel centerPanel = new JPanel(new BorderLayout());
        drawingIndicator = new JLabel("");
        drawingIndicator.setForeground(Color.BLUE);
        drawingIndicator.setFont(new Font("Arial", Font.BOLD, 12));
        drawingIndicator.setBorder(BorderFactory.createEmptyBorder(5, 10, 0, 0));
        centerPanel.add(drawingIndicator, BorderLayout.NORTH);
        centerPanel.add(createCanvas(), BorderLayout.CENTER);
        add(centerPanel, BorderLayout.CENTER);
        add(createLeftPanel(), BorderLayout.WEST);
        add(createRightPanel(), BorderLayout.EAST);
        add(createStatusBar(), BorderLayout.SOUTH);

        setSize(1400, 800);
        setMinimumSize(new Dimension(1000, 700));
        setLocationRelativeTo(null);
        setResizable(true);
    }

    // Created the file menu bar (manager only).
    private JMenuBar createMenuBar() {
        JMenuBar menuBar = new JMenuBar();
        if (!isManager) {
            return menuBar;
        }

        JMenu fileMenu = new JMenu("File");
        String[] items = {"New", "Open", "Save", "Save As"};
        Runnable[] actions = {this::handleNew, this::handleOpen,
            this::handleSave, this::handleSaveAs};

        for (int i = 0; i < items.length; i++) {
            JMenuItem item = new JMenuItem(items[i]);
            final Runnable action = actions[i];
            item.addActionListener(e -> action.run());
            fileMenu.add(item);
        }
        fileMenu.addSeparator();
        JMenuItem closeItem = new JMenuItem("Close");
        closeItem.addActionListener(e -> handleClose());
        fileMenu.add(closeItem);
        menuBar.add(fileMenu);
        return menuBar;
    }

    private JPanel createToolPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        panel.setBorder(new TitledBorder("Tools"));
        panel.setPreferredSize(new Dimension(0, 65));

        String[] tools = {"FREEHAND", "ERASER", "LINE", "RECTANGLE", "CIRCLE", "TRIANGLE", "TEXT"};
        String[] labels = {"Freehand", "Eraser", "Line", "Rectangle", "Circle", "Triangle", "Text"};
        ButtonGroup group = new ButtonGroup();
        for (int i = 0; i < tools.length; i++) {
            final String tool = tools[i];
            JToggleButton btn = new JToggleButton(labels[i]);
            btn.setMaximumSize(new Dimension(90, 50));
            btn.addActionListener(e -> currentTool = tool);
            group.add(btn);
            panel.add(btn);
            panel.add(Box.createHorizontalStrut(3));
            if (i == 0) {
                btn.setSelected(true);
            }
        }

        panel.add(Box.createHorizontalStrut(10));

        JButton colorButton = new JButton("Colour");
        colorButton.setMaximumSize(new Dimension(80, 35));
        colorButton.addActionListener(e -> {
            Color chosen = JColorChooser.showDialog(this, "Choose Colour", currentColor);
            if (chosen != null) {
                currentColor = chosen;
                colorButton.setBackground(chosen);
                colorButton.setForeground(chosen.equals(Color.BLACK) ? Color.WHITE : Color.BLACK);
            }
        });
        panel.add(colorButton);
        panel.add(Box.createHorizontalStrut(5));

        panel.add(new JLabel("Size:"));
        JSlider sizeSlider = new JSlider(1, 20, brushSize);
        sizeSlider.setMaximumSize(new Dimension(100, 50));
        sizeSlider.addChangeListener(e -> brushSize = sizeSlider.getValue());
        panel.add(sizeSlider);
        panel.add(Box.createHorizontalStrut(10));

        panel.add(new JLabel("Font:"));
        JComboBox<String> fontDropdown = new JComboBox<>(
                new String[]{"Arial", "Times New Roman", "Courier New", "Comic Sans MS", "Verdana"});
        fontDropdown.setMaximumSize(new Dimension(160, 30));
        fontDropdown.addActionListener(e -> currentFont = (String) fontDropdown.getSelectedItem());
        panel.add(fontDropdown);
        panel.add(Box.createHorizontalStrut(5));

        panel.add(new JLabel("Font Size:"));
        JSpinner fontSizeSpinner = new JSpinner(new SpinnerNumberModel(14, 8, 72, 1));
        fontSizeSpinner.setMaximumSize(new Dimension(60, 30));
        fontSizeSpinner.addChangeListener(e -> fontSize = (int) fontSizeSpinner.getValue());
        panel.add(fontSizeSpinner);
        panel.add(Box.createHorizontalStrut(10));

        if (isManager) {
            JButton clearBtn = new JButton("Clear");
            clearBtn.setMaximumSize(new Dimension(80, 35));
            clearBtn.setBackground(Color.ORANGE);
            clearBtn.addActionListener(e -> handleClearCanvas());
            panel.add(clearBtn);
        }

        return panel;
    }

    private JPanel createCanvas() {
        canvas = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (canvasImage != null) {
                    g.drawImage(canvasImage, 0, 0, null);
                }
            }
        };
        canvas.setBackground(Color.WHITE);
        canvas.setMinimumSize(new Dimension(800, 600));
        canvas.setPreferredSize(new Dimension(900, 650));
        canvas.addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                initCanvas();
            }
        });

        BufferedImage[] snapshot = {null};

        canvas.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                startX = e.getX();
                startY = e.getY();
                drawing = true;

                if (canvasImage != null) {
                    snapshot[0] = new BufferedImage(canvasImage.getWidth(),
                            canvasImage.getHeight(), BufferedImage.TYPE_INT_ARGB);
                    snapshot[0].getGraphics().drawImage(canvasImage, 0, 0, null);
                }

                if (currentTool.equals("TEXT")) {
                    String text = JOptionPane.showInputDialog(canvas, "Enter text:");
                    if (text != null && !text.isEmpty()) {
                        drawText(startX, startY, text);
                        sendDrawAction("TEXT", startX, startY, startX, startY, text);
                    }
                    drawing = false;
                }
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (!drawing) {
                    return;
                }
                endX = e.getX();
                endY = e.getY();
                switch (currentTool) {
                    case "LINE":
                        drawLine(startX, startY, endX, endY);
                        sendDrawAction("LINE", startX, startY, endX, endY, null);
                        break;
                    case "RECTANGLE":
                        drawRectangle(startX, startY, endX, endY);
                        sendDrawAction("RECTANGLE", startX, startY, endX, endY, null);
                        break;
                    case "CIRCLE":
                        drawCircle(startX, startY, endX, endY);
                        sendDrawAction("CIRCLE", startX, startY, endX, endY, null);
                        break;
                    case "TRIANGLE":
                        drawTriangle(startX, startY, endX, endY);
                        sendDrawAction("TRIANGLE", startX, startY, endX, endY, null);
                        break;
                }
                drawing = false;
                snapshot[0] = null;
            }
        });

        canvas.addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (!drawing) {
                    return;
                }
                endX = e.getX();
                endY = e.getY();

                if (currentTool.equals("FREEHAND")) {
                    drawFreehand(startX, startY, endX, endY);
                    sendDrawAction("FREEHAND", startX, startY, endX, endY, null);
                    startX = endX;
                    startY = endY;
                } else if (currentTool.equals("ERASER")) {
                    erase(endX, endY);
                    sendDrawAction("ERASER", endX, endY, endX, endY, null);
                    startX = endX;
                    startY = endY;
                } else if (snapshot[0] != null && canvasGraphics != null) {
                    canvasGraphics.drawImage(snapshot[0], 0, 0, null);
                    switch (currentTool) {
                        case "LINE":
                            drawLine(startX, startY, endX, endY);
                            break;
                        case "RECTANGLE":
                            drawRectangle(startX, startY, endX, endY);
                            break;
                        case "CIRCLE":
                            drawCircle(startX, startY, endX, endY);
                            break;
                        case "TRIANGLE":
                            drawTriangle(startX, startY, endX, endY);
                            break;
                    }
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                if (currentTool.equals("ERASER")) {
                    int size = brushSize * 6;
                    BufferedImage cursorImg = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
                    Graphics2D g = cursorImg.createGraphics();
                    g.setColor(Color.GRAY);
                    g.drawRect(0, 0, size - 1, size - 1);
                    g.dispose();
                    canvas.setCursor(Toolkit.getDefaultToolkit().createCustomCursor(
                            cursorImg, new Point(size / 2, size / 2), "eraser"));
                } else {
                    canvas.setCursor(Cursor.getDefaultCursor());
                }
            }
        });

        return canvas;
    }

    private void initCanvas() {
        int w = canvas.getWidth(), h = canvas.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        BufferedImage newImage = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = newImage.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        if (canvasImage != null) {
            g.drawImage(canvasImage, 0, 0, null);
        }
        g.dispose();
        canvasImage = newImage;
        canvasGraphics = canvasImage.createGraphics();
        canvasGraphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
    }

    private JPanel createLeftPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setPreferredSize(new Dimension(200, 0));

        JPanel userPanel = new JPanel(new BorderLayout());
        userPanel.setBorder(new TitledBorder("Online Users"));
        userListModel = new DefaultListModel<>();
        userList = new JList<>(userListModel);
        userPanel.add(new JScrollPane(userList), BorderLayout.CENTER);
        if (isManager) {
            JButton kickBtn = new JButton("Kick User");
            kickBtn.setBackground(Color.RED);
            kickBtn.setForeground(Color.WHITE);
            kickBtn.addActionListener(e -> handleKick());
            userPanel.add(kickBtn, BorderLayout.SOUTH);
        }
        userPanel.setPreferredSize(new Dimension(200, 300));
        panel.add(userPanel, BorderLayout.NORTH);

        if (isManager) {
            JPanel waitlistPanel = new JPanel(new BorderLayout());
            waitlistPanel.setBorder(new TitledBorder("Join Requests"));
            pendingListModel = new DefaultListModel<>();
            JList<String> pendingList = new JList<>(pendingListModel);
            waitlistPanel.add(new JScrollPane(pendingList), BorderLayout.CENTER);

            JPanel btnPanel = new JPanel(new GridLayout(1, 2));
            JButton approveBtn = new JButton("Approve");
            JButton denyBtn = new JButton("Deny");
            approveBtn.setBackground(new Color(50, 180, 50));
            approveBtn.setForeground(Color.WHITE);
            denyBtn.setBackground(Color.RED);
            denyBtn.setForeground(Color.WHITE);

            approveBtn.addActionListener(e -> {
                String selected = pendingList.getSelectedValue();
                if (selected == null) {
                    return;
                }
                approveOrDenyRequest(selected, true);
                pendingListModel.removeElement(selected);
            });

            denyBtn.addActionListener(e -> {
                String selected = pendingList.getSelectedValue();
                if (selected == null) {
                    return;
                }
                approveOrDenyRequest(selected, false);
                pendingListModel.removeElement(selected);
            });

            btnPanel.add(approveBtn);
            btnPanel.add(denyBtn);
            waitlistPanel.add(btnPanel, BorderLayout.SOUTH);
            waitlistPanel.setPreferredSize(new Dimension(200, 150));
            panel.add(waitlistPanel, BorderLayout.CENTER);
        }

        return panel;
    }

    private void approveOrDenyRequest(String requestingUser, boolean approve) {
        synchronized (server.getPendingClients()) {
            for (ClientHandler client : server.getPendingClients()) {
                if (client.getUsername().equals(requestingUser) && !client.isApproved()) {
                    if (approve) {
                        server.approveClient(client);
                        chatArea.append(">> " + requestingUser + " has joined the session.\n");
                    } else {
                        server.denyClient(client);
                    }
                    server.getPendingClients().remove(client);
                    break;
                }
            }
        }
    }

    // Chat window.
    private JPanel createRightPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setPreferredSize(new Dimension(220, 0));
        panel.setBorder(new TitledBorder("Chat"));

        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        JScrollPane chatScroll = new JScrollPane(chatArea);
        chatScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_ALWAYS);

        chatInput = new JTextField();
        JButton sendBtn = new JButton("Send");
        sendBtn.addActionListener(e -> sendChatMessage());
        chatInput.addActionListener(e -> sendChatMessage());

        JPanel inputPanel = new JPanel(new BorderLayout());
        inputPanel.add(chatInput, BorderLayout.CENTER);
        inputPanel.add(sendBtn, BorderLayout.EAST);

        panel.add(chatScroll, BorderLayout.CENTER);
        panel.add(inputPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createStatusBar() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        statusLabel = new JLabel("Connected as: " + username + (isManager ? " (Manager)" : " (Peer)"));
        panel.add(statusLabel);
        return panel;
    }

    // DRAWING METHODS //
    private void drawLine(int x1, int y1, int x2, int y2) {
        if (canvasGraphics == null) {
            return;
        }
        canvasGraphics.setColor(currentColor);
        canvasGraphics.setStroke(new BasicStroke(brushSize));
        canvasGraphics.drawLine(x1, y1, x2, y2);
        canvas.repaint();
    }

    private void drawRectangle(int x1, int y1, int x2, int y2) {
        if (canvasGraphics == null) {
            return;
        }
        canvasGraphics.setColor(currentColor);
        canvasGraphics.setStroke(new BasicStroke(brushSize));
        canvasGraphics.drawRect(Math.min(x1, x2), Math.min(y1, y2),
                Math.abs(x2 - x1), Math.abs(y2 - y1));
        canvas.repaint();
    }

    private void drawCircle(int x1, int y1, int x2, int y2) {
        if (canvasGraphics == null) {
            return;
        }
        canvasGraphics.setColor(currentColor);
        canvasGraphics.setStroke(new BasicStroke(brushSize));
        canvasGraphics.drawOval(Math.min(x1, x2), Math.min(y1, y2),
                Math.abs(x2 - x1), Math.abs(y2 - y1));
        canvas.repaint();
    }

    private void drawTriangle(int x1, int y1, int x2, int y2) {
        if (canvasGraphics == null) {
            return;
        }
        canvasGraphics.setColor(currentColor);
        canvasGraphics.setStroke(new BasicStroke(brushSize));
        canvasGraphics.drawPolygon(
                new int[]{x1, x2, x1 - (x2 - x1)},
                new int[]{y1, y2, y2}, 3);
        canvas.repaint();
    }

    private void drawFreehand(int x1, int y1, int x2, int y2) {
        if (canvasGraphics == null) {
            return;
        }
        canvasGraphics.setColor(currentColor);
        canvasGraphics.setStroke(new BasicStroke(brushSize,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        canvasGraphics.drawLine(x1, y1, x2, y2);
        canvas.repaint();
    }

    private void erase(int x, int y) {
        if (canvasGraphics == null) {
            return;
        }
        canvasGraphics.setColor(Color.WHITE);
        canvasGraphics.fillRect(x - brushSize * 3, y - brushSize * 3,
                brushSize * 6, brushSize * 6);
        canvas.repaint();
    }

    private void drawText(int x, int y, String text) {
        if (canvasGraphics == null) {
            return;
        }
        canvasGraphics.setColor(currentColor);
        canvasGraphics.setFont(new Font(currentFont, Font.PLAIN, fontSize));
        canvasGraphics.drawString(text, x, y);
        canvas.repaint();
    }

    private void renderAction(JSONObject json) {
        if (canvasGraphics == null) {
            return;
        }
        String tool = json.getString("tool");
        int x1 = json.getInt("x1"), y1 = json.getInt("y1");
        int x2 = json.getInt("x2"), y2 = json.getInt("y2");
        Color color = new Color(json.getInt("color"));
        int brush = json.getInt("brushSize");

        canvasGraphics.setColor(color);
        canvasGraphics.setStroke(new BasicStroke(brush,
                BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));

        switch (tool) {
            case "LINE":
                canvasGraphics.drawLine(x1, y1, x2, y2);
                break;
            case "RECTANGLE":
                canvasGraphics.drawRect(Math.min(x1, x2), Math.min(y1, y2),
                        Math.abs(x2 - x1), Math.abs(y2 - y1));
                break;
            case "CIRCLE":
                canvasGraphics.drawOval(Math.min(x1, x2), Math.min(y1, y2),
                        Math.abs(x2 - x1), Math.abs(y2 - y1));
                break;
            case "TRIANGLE":
                canvasGraphics.drawPolygon(
                        new int[]{x1, x2, x1 - (x2 - x1)},
                        new int[]{y1, y2, y2}, 3);
                break;
            case "FREEHAND":
                canvasGraphics.drawLine(x1, y1, x2, y2);
                break;
            case "ERASER":
                canvasGraphics.setColor(Color.WHITE);
                canvasGraphics.fillRect(x1 - brush * 3, y1 - brush * 3, brush * 6, brush * 6);
                break;
            case "TEXT":
                canvasGraphics.setFont(new Font(
                        json.optString("font", "Arial"), Font.PLAIN,
                        json.optInt("fontSize", 14)));
                canvasGraphics.drawString(json.getString("text"), x1, y1);
                break;
        }
        canvas.repaint();
    }

    // NETWORK METHODS //
    private void sendDrawAction(String tool, int x1, int y1, int x2, int y2, String text) {
        JSONObject json = new JSONObject();
        json.put("action", "DRAW");
        json.put("username", username);
        json.put("tool", tool);
        json.put("x1", x1);
        json.put("y1", y1);
        json.put("x2", x2);
        json.put("y2", y2);
        json.put("color", currentColor.getRGB());
        json.put("brushSize", brushSize);
        if (text != null) {
            json.put("text", text);
            json.put("font", currentFont);
            json.put("fontSize", fontSize);
        }
        out.println(json);
    }

    private void sendChatMessage() {
        String message = chatInput.getText().trim();
        if (message.isEmpty()) {
            return;
        }
        JSONObject json = new JSONObject();
        json.put("action", "CHAT");
        json.put("username", username);
        json.put("message", message);
        out.println(json);
        chatInput.setText("");
    }

    private void listenForMessages() {
        try {
            String message;
            while ((message = in.readLine()) != null) {
                final String msg = message;
                SwingUtilities.invokeLater(() -> handleServerMessage(msg));
            }
        } catch (IOException e) {
            SwingUtilities.invokeLater(()
                    -> JOptionPane.showMessageDialog(this, "Disconnected from server.",
                            "Connection Lost", JOptionPane.ERROR_MESSAGE));
        }
    }

    private void handleServerMessage(String message) {
        try {
            JSONObject json = new JSONObject(message);
            switch (json.getString("action")) {
                case "DRAW":
                    String drawUser = json.optString("username", "");
                    boolean isOwnDraw = drawUser.equals(username);
                    boolean isReload = drawUser.isEmpty();
                    if (!isOwnDraw || isReload) {
                        renderAction(json);
                        if (!isOwnDraw && !isReload) {
                            drawingIndicator.setText("> " + drawUser + " is drawing...");
                            Timer timer = new Timer(2000, e -> drawingIndicator.setText(""));
                            timer.setRepeats(false);
                            timer.start();
                        }
                    }
                    break;
                case "CHAT":
                    chatArea.append(json.getString("username") + ": "
                            + json.getString("message") + "\n");
                    chatArea.setCaretPosition(chatArea.getDocument().getLength());
                    break;
                case "USER_LIST":
                    updateUserList(json.getJSONArray("users"));
                    break;
                case "JOIN_REQUEST":
                    if (isManager) {
                        addToPendingList(json.getString("username"));
                    }
                    break;
                case "KICKED":
                    JOptionPane.showMessageDialog(this, json.getString("message"),
                            "Kicked", JOptionPane.WARNING_MESSAGE);
                    System.exit(0);
                    break;
                case "SERVER_SHUTDOWN":
                    JOptionPane.showMessageDialog(this, json.getString("message"),
                            "Server Closed", JOptionPane.INFORMATION_MESSAGE);
                    System.exit(0);
                    break;
                case "CLEAR":
                    clearCanvas();
                    break;
                case "ERROR":
                    System.err.println("[Client] " + json.getString("message"));
                    break;
            }
        } catch (Exception e) {
            System.err.println("[Client] Error handling message: " + e.getMessage());
        }
    }

    private void updateUserList(JSONArray users) {
        userListModel.clear();
        for (int i = 0; i < users.length(); i++) {
            String name = users.getString(i);
            if (name.equals(username) || name.equals(username + " (Host)")) {
                name += " (me)";
            }
            userListModel.addElement(name);
        }
    }

    // Waitlist panel.
    private void addToPendingList(String requestingUser) {
        if (!pendingListModel.contains(requestingUser)) {
            pendingListModel.addElement(requestingUser);
        }
    }

    // MANAGER ACTION HANDLERS //
    private void handleKick() {
        String selected = userList.getSelectedValue();
        if (selected == null) {
            JOptionPane.showMessageDialog(this, "Please select a user to kick.");
            return;
        }
        if (selected.startsWith(username)) {
            JOptionPane.showMessageDialog(this, "You cannot kick yourself!");
            return;
        }
        if (JOptionPane.showConfirmDialog(this, "Kick " + selected + " from the session?",
                "Confirm Kick", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            JSONObject json = new JSONObject();
            json.put("action", "KICK");
            // Strip tags like (Host)(me) before sending
            String kickUsername = selected
                    .replace(" (Host)", "")
                    .replace(" (me)", "")
                    .trim();
            json.put("username", kickUsername);
            out.println(json);
        }
    }

    private void handleNew() {
        if (JOptionPane.showConfirmDialog(this,
                "Start a new whiteboard? Unsaved changes will be lost.",
                "New Whiteboard", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            currentFilePath = "saves/whiteboard_"
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMM-dd_HH-mm-ss"))
                    + ".json";
            server.getWhiteboardState().clear();
            JSONObject json = new JSONObject();
            json.put("action", "CLEAR");
            out.println(json);
        }
    }

    private void handleOpen() {
        JFileChooser fc = new JFileChooser("saves/");
        fc.setDialogTitle("Open Whiteboard");
        if (fc.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        try {
            if (currentFilePath != null) {
                saveToFile(currentFilePath);
            }

            BufferedReader reader = new BufferedReader(new FileReader(fc.getSelectedFile()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            reader.close();

            currentFilePath = fc.getSelectedFile().getAbsolutePath();

            JSONObject clearMsg = new JSONObject();
            clearMsg.put("action", "CLEAR");
            out.println(clearMsg);

            server.getWhiteboardState().deserialize(sb.toString());
            Thread.sleep(100);

            JSONArray actions = new JSONArray(sb.toString());
            for (int i = 0; i < actions.length(); i++) {
                JSONObject action = actions.getJSONObject(i);
                action.remove("username");
                out.println(action);
            }

            clearCanvas();
            final JSONArray finalActions = actions;
            SwingUtilities.invokeLater(() -> {
                for (int i = 0; i < finalActions.length(); i++) {
                    renderAction(finalActions.getJSONObject(i));
                }
            });

        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Error opening file: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleSave() {
        if (currentFilePath == null) {
            handleSaveAs();
            return;
        }
        saveToFile(currentFilePath);
    }

    private void handleSaveAs() {
        JFileChooser fc = new JFileChooser("saves/");
        fc.setDialogTitle("Save Whiteboard As");
        if (fc.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        String path = fc.getSelectedFile().getAbsolutePath();
        if (!path.endsWith(".json")) {
            path += ".json";
        }
        currentFilePath = path;
        saveToFile(currentFilePath);
    }

    private void saveToFile(String filePath) {
        try {
            BufferedWriter writer = new BufferedWriter(new FileWriter(filePath));
            writer.write(server.getWhiteboardState().serialize());
            writer.close();
            System.out.println("[Client] Saved to: " + filePath);
            statusLabel.setText("Saved: " + new File(filePath).getName());
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Error saving: " + e.getMessage(),
                    "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleClose() {
        if (isManager) {
            if (JOptionPane.showConfirmDialog(this,
                    "Close the whiteboard? All users will be disconnected.",
                    "Close Whiteboard", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
                return;
            }
            if (JOptionPane.showConfirmDialog(this,
                    "Save before closing?", "Save",
                    JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                handleSave();
            }
            server.shutdown();
        } else {
            if (JOptionPane.showConfirmDialog(this, "Leave the whiteboard session?",
                    "Leave", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
                return;
            }
            JSONObject json = new JSONObject();
            json.put("action", "LEAVE");
            out.println(json);
        }
        manualClose = true;
        System.exit(0);
    }

    private void handleClearCanvas() {
        if (JOptionPane.showConfirmDialog(this, "Clear the entire canvas?",
                "Clear Canvas", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
            JSONObject json = new JSONObject();
            json.put("action", "CLEAR");
            out.println(json);
        }
    }

    private void clearCanvas() {
        if (canvasGraphics != null) {
            canvasGraphics.setColor(Color.WHITE);
            canvasGraphics.fillRect(0, 0, canvasImage.getWidth(), canvasImage.getHeight());
            canvas.repaint();
        }
    }
}
