package chat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class ChatServer {
    private static final int DEFAULT_PORT = 5000;
    private static final int MAX_MESSAGE_LENGTH = 1000;
    private static final int MAX_USERNAME_LENGTH = 20;

    private final int port;
    private final Set<ClientConnection> clients = ConcurrentHashMap.newKeySet();
    private final Set<String> usernames = ConcurrentHashMap.newKeySet();
    private final Object broadcastLock = new Object();
    private final AtomicInteger clientNumber = new AtomicInteger();
    private volatile boolean running = true;
    private volatile ServerSocket serverSocket;

    private ChatServer(int port) {
        this.port = port;
    }

    public static void main(String[] args) {
        int port = DEFAULT_PORT;
        if (args.length > 1) {
            System.err.println("Usage: ChatServer [port]");
            System.exit(1);
        }
        if (args.length == 1) {
            try {
                port = Integer.parseInt(args[0]);
                if (port < 1 || port > 65535) {
                    throw new NumberFormatException("Port is out of range");
                }
            } catch (NumberFormatException exception) {
                System.err.println("Port must be a number between 1 and 65535.");
                System.exit(1);
            }
        }

        ChatServer server = new ChatServer(port);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop, "chat-server-shutdown"));
        try {
            server.start();
        } catch (IOException exception) {
            System.err.println("Chat server stopped: " + exception.getMessage());
            System.exit(1);
        }
    }

    private void start() throws IOException {
        try (ServerSocket listener = new ServerSocket(port)) {
            serverSocket = listener;
            System.out.println("Chat server listening on port " + port + ".");
            while (running) {
                Socket socket = listener.accept();
                Thread worker = new Thread(
                        () -> handleClient(socket),
                        "chat-client-" + clientNumber.incrementAndGet());
                worker.start();
            }
        } catch (IOException exception) {
            if (running) {
                throw exception;
            }
        } finally {
            running = false;
            for (ClientConnection client : clients) {
                closeSocket(client.socket);
            }
        }
    }

    private void handleClient(Socket socket) {
        ClientConnection client = null;
        try (Socket clientSocket = socket;
             BufferedReader input = new BufferedReader(
                     new InputStreamReader(clientSocket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter output = new PrintWriter(clientSocket.getOutputStream(), true, StandardCharsets.UTF_8)) {
            clientSocket.setKeepAlive(true);
            output.println("Enter your username (up to 20 characters):");
            String username = input.readLine();
            if (!isValidUsername(username)) {
                output.println("Invalid username. Use 1-20 characters without control characters.");
                return;
            }

            String usernameKey = username.toLowerCase(Locale.ROOT);
            if (!usernames.add(usernameKey)) {
                output.println("That username is already in use.");
                return;
            }

            client = new ClientConnection(username, usernameKey, clientSocket, output);
            clients.add(client);
            client.send("Connected as " + username + ". Type /quit to leave.");
            broadcast("* " + username + " joined the chat *");
            System.out.println(username + " joined from " + clientSocket.getRemoteSocketAddress() + ".");

            String message;
            while ((message = input.readLine()) != null) {
                if ("/quit".equalsIgnoreCase(message.trim())) {
                    break;
                }
                if (message.length() > MAX_MESSAGE_LENGTH) {
                    client.send("Message too long (maximum " + MAX_MESSAGE_LENGTH + " characters).");
                    continue;
                }
                if (!message.isBlank()) {
                    broadcast(username + ": " + message);
                }
            }
        } catch (IOException exception) {
            if (running) {
                System.out.println("Connection ended unexpectedly: " + exception.getMessage());
            }
        } finally {
            if (client != null && clients.remove(client)) {
                usernames.remove(client.usernameKey);
                if (running) {
                    broadcast("* " + client.username + " left the chat *");
                }
                System.out.println(client.username + " left the chat.");
            }
        }
    }

    private static boolean isValidUsername(String username) {
        if (username == null || username.isBlank()
                || username.codePointCount(0, username.length()) > MAX_USERNAME_LENGTH) {
            return false;
        }
        return username.codePoints().noneMatch(Character::isISOControl);
    }

    private void broadcast(String message) {
        synchronized (broadcastLock) {
            List<ClientConnection> failedConnections = new ArrayList<>();
            for (ClientConnection client : clients) {
                if (!client.send(message)) {
                    failedConnections.add(client);
                }
            }
            for (ClientConnection client : failedConnections) {
                closeSocket(client.socket);
            }
        }
    }

    private void stop() {
        running = false;
        ServerSocket listener = serverSocket;
        if (listener != null) {
            closeSocket(listener);
        }
        for (ClientConnection client : clients) {
            closeSocket(client.socket);
        }
    }

    private static void closeSocket(Socket socket) {
        try {
            socket.close();
        } catch (IOException exception) {
            System.err.println("Could not close a client socket: " + exception.getMessage());
        }
    }

    private static void closeSocket(ServerSocket socket) {
        try {
            socket.close();
        } catch (IOException exception) {
            System.err.println("Could not close the server socket: " + exception.getMessage());
        }
    }

    private static final class ClientConnection {
        private final String username;
        private final String usernameKey;
        private final Socket socket;
        private final PrintWriter output;

        private ClientConnection(String username, String usernameKey, Socket socket, PrintWriter output) {
            this.username = username;
            this.usernameKey = usernameKey;
            this.socket = socket;
            this.output = output;
        }

        private synchronized boolean send(String message) {
            output.println(message);
            return !output.checkError();
        }
    }
}
