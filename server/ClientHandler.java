
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * @author Karthik Kannan (1739619)
 */


      public class ClientHandler extends Thread {

        private Socket clientSocket;
        private WhiteBoardState whiteboardState;
        private List<ClientHandler> clients;
        private PrintWriter out;
        private BufferedReader in;
        private String username;
        private boolean isManager;
        private boolean isApproved;

        ClientHandler(Socket clientSocket, WhiteBoardState whiteboardState,
                List<ClientHandler> clients, String username, boolean isManager) {
            this.clientSocket = clientSocket;
            this.whiteboardState = whiteboardState;
            this.clients = clients;
            this.username = username;
            this.isManager = isManager;
            this.isApproved = isManager;
        }

        public String getUsername() {
            return username;
        }

        public boolean isManager() {
            return isManager;
        }

        public boolean isApproved() {
            return isApproved;
        }

        public void setApproved(boolean approved) {
            this.isApproved = approved;
        }

        public void sendMessage(String message) {
            if (out != null) {
                out.println(message);
            }
        }

        @Override
        public void run() {
            try {
                in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
                out = new PrintWriter(clientSocket.getOutputStream(), true);

                String request;
                while ((request = in.readLine()) != null) {
                    JSONObject json = new JSONObject(request);
                    String action = json.getString("action");
                    System.out.println("[Server] Received from " + username + ": " + action);

                    switch (action) {
                        case "DRAW":
                            handleDraw(json);
                            break;
                        case "CHAT":
                            handleChat(json);
                            break;
                        case "CLEAR":
                            handleClear(json);
                            break;
                        case "KICK":
                            handleKick(json);
                            break;
                        case "LEAVE":
                            handleLeave();
                            return;
                        default:
                            JSONObject error = new JSONObject();
                            error.put("action", "ERROR");
                            error.put("message", "Unknown action: " + action);
                            sendMessage(error.toString());
                    }
                }
            } catch (IOException e) {
                System.err.println("[Server] Client disconnected: " + username);
            } finally {
                disconnect();
            }
        }

        private void handleDraw(JSONObject json) {
            if (!isApproved) {
                return;
            }
            whiteboardState.addAction(json);
            broadcast(json.toString());
        }

    private void handleChat(JSONObject json) {
        if (!isApproved) {
            return;
        }
        broadcast(json.toString());
    }

    private void handleClear(JSONObject json) {
        if (!isManager) {
            JSONObject error = new JSONObject();
            error.put("action", "ERROR");
            error.put("message", "Only the manager can clear the canvas.");
            sendMessage(error.toString());
            return;
        }
        whiteboardState.clear();
        broadcast(json.toString());
    }

    // Handle kick request (manager only).
    private void handleKick(JSONObject json) {
        if (!isManager) {
            return;
        }
        String targetUsername = json.getString("username");
        synchronized (clients) {
            for (ClientHandler client : clients) {
                if (client.getUsername().equals(targetUsername) && !client.isManager()) {
                    JSONObject kickMsg = new JSONObject();
                    kickMsg.put("action", "KICKED");
                    kickMsg.put("message", "You have been kicked by the manager.");
                    client.sendMessage(kickMsg.toString());
                    client.disconnect();
                    break;
                }
            }
        }
    }

    public void handleSyncRequest() {
        List<JSONObject> actions = whiteboardState.getActions();
        for (JSONObject action : actions) {
            sendMessage(action.toString());
        }
        broadcastUserList();
    }

    private void handleLeave() {
        System.out.println("[Server] " + username + " has left.");
        disconnect();
    }

    public void broadcast(String message) {
        synchronized (clients) {
            for (ClientHandler client : clients) {
                if (client.isApproved()) {
                    client.sendMessage(message);
                }
            }
        }
    }

    public void broadcastUserList() {
        JSONObject userListMsg = new JSONObject();
        userListMsg.put("action", "USER_LIST");
        JSONArray userArray = new JSONArray();
        synchronized (clients) {
            for (ClientHandler client : clients) {
                if (client.isApproved()) {
                    String displayName = client.isManager() ? client.getUsername() + " (Host)" : client.getUsername();
                    userArray.put(displayName);
                }
            }
        }
        userListMsg.put("users", userArray);
        broadcast(userListMsg.toString());
    }

    // Disconnect this client and remove from client list.
    public void disconnect() {
        try {
            synchronized (clients) {
                clients.remove(this);
            }
            if (clientSocket != null && !clientSocket.isClosed()) {
                clientSocket.close();
            }
            broadcastUserList();
            System.out.println("[Server] " + username + " disconnected. Active clients: " + clients.size());
        } catch (IOException e) {
            System.err.println("[Server] Error closing socket for: " + username);
        }
    }
}
