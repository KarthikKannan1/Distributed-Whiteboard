import javax.swing.*;
import javax.swing.JTextField;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

/**
 * @author Karthik Kannan (1739619)
 */
public class CreateWhiteBoard {

    public static void main(String[] args) {
        String username;
        String serverIP;
        int serverPort;

        if (args.length >= 3) {
            serverIP = args[0];
            try {
                serverPort = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                System.err.println("ERROR: Invalid port number.");
                return;
            }
            username = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        } else {
            JTextField usernameField = new JTextField();
            JTextField ipField = new JTextField("localhost");
            JTextField portField = new JTextField("5000");
            Object[] fields = {
                "Username:", usernameField,
                "Server IP:", ipField,
                "Server Port:", portField
            };

            int option = JOptionPane.showConfirmDialog(null, fields,
                    "Create Whiteboard", JOptionPane.OK_CANCEL_OPTION,
                    JOptionPane.PLAIN_MESSAGE);

            if (option != JOptionPane.OK_OPTION || usernameField.getText().trim().isEmpty()) {
                JOptionPane.showMessageDialog(null, "Username cannot be empty.");
                return;
            }

            username = usernameField.getText().trim();
            serverIP = ipField.getText().trim();
            try {
                serverPort = Integer.parseInt(portField.getText().trim());
            } catch (NumberFormatException e) {
                JOptionPane.showMessageDialog(null, "Invalid port number.");
                return;
            }
        }

        if (username.isEmpty() || serverIP.isEmpty()) {
            JOptionPane.showMessageDialog(null, "All fields are required.");
            return;
        }

        WhiteBoardServer server = new WhiteBoardServer(serverPort);
        Thread serverThread = new Thread(() -> server.start(username));
        serverThread.setDaemon(true);
        serverThread.start();

        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        final String finalUsername = username;
        final String finalIP = serverIP;
        final int finalPort = serverPort;
        SwingUtilities.invokeLater(() -> {
            WhiteBoardGUI gui = new WhiteBoardGUI(finalUsername, true, finalIP, finalPort, server);
            server.setManagerGUI(gui);
            gui.setVisible(true);
        });
    }
}
