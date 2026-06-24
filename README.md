# Distributed Whiteboard

A real-time collaborative whiteboard in Java where multiple users draw together on a shared canvas over the network. One user hosts as the **manager** and controls the session; others join as **peers** after manager approval. All edits, chat messages, and user changes propagate live to every connected client, and sessions persist to disk so they can be saved and reopened.

Developed for COMP90015 (Distributed Systems - Assignment 2), Master of Computer Science, University of Melbourne.

## Features

**Collaborative drawing**
- Shared canvas with real-time sync — every user sees the same image as edits happen.
- Shapes (line, rectangle, circle, triangle), freehand draw, erase, and text.
- Colour palette and font customization (family + size) for text annotations.
- Live shape and stroke previews while drawing, so peers can see edits as they happen.

**Session & user management**
- Manager creates the session; peers request to join and are approved or denied from a dedicated waitlist panel.
- Duplicate-username prevention on join.
- Live online-user list shared across all clients.
- Manager can kick peers; when the manager quits, all peers are notified and the session ends.

**File control (manager only)**
- MS Word-style New / Open / Save / Save As, with timestamped session files to prevent accidental overwrites.
- Dual save safety: a save prompt on intentional close, plus an automatic JVM shutdown-hook autosave on crash or force-quit.

**Chat**
- Text chat window for users to communicate during a session.

## Architecture

Centralized client-server model with a **thread-per-client** design and a single shared canvas state:

- **`WhiteBoardServer.java`** — listens for TCP connections, manages connected clients and pending join requests, auto-approves the manager and routes peer requests to the manager for approval via `wait()`/`notifyAll()`.
- **`ClientHandler.java`** — one thread per client; reads JSON messages from the socket and dispatches them to draw/chat/kick/clear handlers, broadcasting actions to all approved clients.
- **`WhiteBoardState.java`** — the shared canvas state (`List<JSONObject>` of draw actions), fully synchronized; serializes to and from JSON for persistence.
- **`WhiteBoardGUI.java`** — the shared Swing interface for both roles; an `isManager` flag toggles manager-only controls (File menu, Kick, Clear, Join Requests panel).
- **`CreateWhiteBoard.java`** — manager entry point; starts the server in a daemon thread and launches the GUI as manager.
- **`JoinWhiteBoard.java`** — peer entry point; connects to a running server and launches the GUI as a client.

**Class diagram**

<img width="688" height="601" alt="image" src="https://github.com/user-attachments/assets/8900c3fc-2909-4c87-adcf-05ddba0a6271" />


**Interaction diagram**

<img width="831" height="922" alt="image" src="https://github.com/user-attachments/assets/179e95f4-f922-40fa-9c59-cd91010a70a2" />


A full design report with detailed design rationale is also included: see [Design Report](report.pdf).

## How to Run

Requires Java (JDK 11 or later recommended). The pre-built jars are included in the repo.

```bash
# Manager creates the whiteboard and hosts the session:
# java -jar CreateWhiteBoard.jar <serverIPAddress> <serverPort> <username>
java -jar CreateWhiteBoard.jar localhost 3005 alice

# Peers join an existing session (manager must approve):
# java -jar JoinWhiteBoard.jar <serverIPAddress> <serverPort> <username>
java -jar JoinWhiteBoard.jar localhost 3005 bob
```

- `<serverIPAddress>` — host running the manager/server (`localhost` if on the same machine).
- `<serverPort>` — port the session runs on (e.g. `3005`).
- `<username>` — display name; must be unique within a session.

Start the manager first, then have peers join. A login dialog also appears if you launch without CLI arguments.

## Design Highlights

- **TCP sockets over RMI and UDP** — raw TCP gives natural, transparent broadcasting (just iterate approved clients and push), full control over the protocol and connection lifecycle, and the reliable, ordered delivery a shared canvas needs. RMI's request-response model made broadcasting awkward; UDP risked permanent canvas divergence on lost or out-of-order packets.
- **JSON protocol** — one consistent, human-readable format for both network messaging and file storage; an `action` field routes each message to the right handler.
- **Synchronized shared state** — draws are write-heavy, so blanket synchronization on the canvas state is simpler and sufficient; `broadcast()` synchronizes on the client list for safe iteration during concurrent join/leave.
- **`wait()`/`notifyAll()` join approval** — decouples the manager's UI decision from the network layer, with a 30-second timeout so a server thread never blocks indefinitely.
- **Thread-per-client** — strong isolation so one slow client never blocks others; appropriate for the 2–10 user scope of a session.

## Tech Stack

Java · TCP Sockets · Multithreading · `wait()`/`notifyAll()` · Java2D / Swing · JSON (`org.json`)

## License

Released under the [MIT License](LICENSE).

## Author

Karthik Kannan - Master of Computer Science, University of Melbourne.
