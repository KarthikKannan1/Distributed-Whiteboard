import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.net.ServerSocketFactory;
import org.json.JSONObject;

/**
 * @author Karthik Kannan (1739619)
 */
public class WhiteBoardServer {

    private int port;
    private WhiteBoardState whiteboardState = new WhiteBoardState();
    private List<ClientHandler> clients = Collections.synchronizedList(new ArrayList<>());
    private List<ClientHandler> pendingClients = Collections.synchronizedList(new ArrayList<>());
    private ClientHandler managerHandler;
    private ServerSocket serverSocket;
    private int counter = 0;
    private WhiteBoardGUI managerGUI;

    public WhiteBoardServer(int port) {
        this.port = port;
    }

    public void setManagerGUI(WhiteBoardGUI gui) {
        this.managerGUI = gui;
    }

    // Starting the server and listening.
    public void start(String managerUsername) {
        ServerSocketFactory factory = ServerSocketFactory.getDefault();
        try {
            serverSocket = factory.createServerSocket(port);
            System.out.println("[Server] Whiteboard server started on port " + port);
            System.out.println("[Server] Manager: " + managerUsername);

            while (true) {
                Socket clientSocket = serverSocket.accept();
                counter++;
                System.out.println("[Server] Client " + counter + " connecting from: "
                        + clientSocket.getInetAddress().getHostName());

                // Handle each join request in a new thread [as exhibited in Workshop 3]
                Thread t = new Thread(() -> handleJoinRequest(clientSocket));
                t.start();
            }

        } catch (IOException e) {
            if (serverSocket != null && !serverSocket.isClosed()) {
                System.err.println("[Server] Server error: " + e.getMessage());
            } else {
                System.out.println("[Server] Server shut down.");
            }
        }
    }

    // Handle a new clients join request.
    private void handleJoinRequest(Socket clientSocket) {
        try {
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(clientSocket.getInputStream()));
            PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true);

            String request = in.readLine();
            JSONObject json = new JSONObject(request);
            String username = json.getString("username");
            boolean isManager = json.getBoolean("isManager");

            System.out.println("[Server] Join request from: " + username);

            boolean isDuplicate = false;
            synchronized (clients) {
                for (ClientHandler client : clients) {
                    if (client.getUsername().equalsIgnoreCase(username)) {
                        isDuplicate = true;
                        break;
                    }
                }
            }

            if (isDuplicate) {
                JSONObject response = new JSONObject();
                response.put("action", "JOIN_DENIED");
                response.put("message", "Username '" + username + "' is already taken. Please choose a different name.");
                out.println(response.toString());
                clientSocket.close();
                return;
            }

            if (isManager) {
                JSONObject response = new JSONObject();
                response.put("action", "JOIN_APPROVED");
                response.put("message", "Welcome, Manager " + username + "!");
                out.println(response.toString());

                ClientHandler handler = new ClientHandler(clientSocket, whiteboardState,
                        clients, username, true);
                managerHandler = handler;
                synchronized (clients) {
                    clients.add(handler);
                }
                handler.start();
                System.out.println("[Server] Manager " + username + " connected.");

                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                handler.broadcastUserList();

            } else {
                if (managerHandler == null) {
                    JSONObject response = new JSONObject();
                    response.put("action", "JOIN_DENIED");
                    response.put("message", "No manager available for this session please try again later");
                    out.println(response.toString());
                    clientSocket.close();
                    return;
                }

                ClientHandler handler = new ClientHandler(clientSocket, whiteboardState, clients, username, false);
                pendingClients.add(handler);

                // Notify manager GUI to show approval dialog
                JSONObject approvalRequest = new JSONObject();
                approvalRequest.put("action", "JOIN_REQUEST");
                approvalRequest.put("username", username);
                managerHandler.sendMessage(approvalRequest.toString());

                System.out.println("[Server] Awaiting manager approval for: " + username);

                synchronized (handler) {
                    try {
                        handler.wait(30000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }

                if (handler.isApproved()) {
                    JSONObject response = new JSONObject();
                    response.put("action", "JOIN_APPROVED");
                    response.put("message", "Welcome, " + username + "!");
                    out.println(response.toString());

                    synchronized (clients) {
                        clients.add(handler);
                    }
                    handler.start();
                    // Small delay to let handler initialize streams before syncing which allows the online member list to be updated when clients join.
                    try {
                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    handler.handleSyncRequest();
                    System.out.println("[Server] " + username + " approved and joined.");

                } else {
                    JSONObject response = new JSONObject();
                    response.put("action", "JOIN_DENIED");
                    response.put("message", "Your request to join was denied.");
                    out.println(response.toString());
                    clientSocket.close();
                    System.out.println("[Server] " + username + " was denied.");
                }
            }

        } catch (IOException e) {
            System.err.println("[Server] Error handling join request: " + e.getMessage());
        }
    }

    public void approveClient(ClientHandler handler) {
        handler.setApproved(true);
        synchronized (handler) {
            handler.notifyAll();
        }
        System.out.println("[Server] Approved: " + handler.getUsername());
    }

    public void denyClient(ClientHandler handler) {
        handler.setApproved(false);
        synchronized (handler) {
            handler.notifyAll();
        }
        System.out.println("[Server] Denied: " + handler.getUsername());
    }

    // Shut down server when the manager closes the application
    public void shutdown() {
        try {
            JSONObject shutdownMsg = new JSONObject();
            shutdownMsg.put("action", "SERVER_SHUTDOWN");
            shutdownMsg.put("message", "The manager has closed the whiteboard.");

            synchronized (clients) {
                for (ClientHandler client : clients) {
                    client.sendMessage(shutdownMsg.toString());
                }
            }

            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
            System.out.println("[Server] Server shut down by manager.");
        } catch (IOException e) {
            System.err.println("[Server] Error shutting down: " + e.getMessage());
        }
    }

    public WhiteBoardState getWhiteboardState() {
        return whiteboardState;
    }

    public List<ClientHandler> getClients() {
        return clients;
    }

    public List<ClientHandler> getPendingClients() {
        return pendingClients;
    }

    public ClientHandler getManagerHandler() {
        return managerHandler;
    }
}