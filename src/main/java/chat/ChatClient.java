package chat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public final class ChatClient {
    private static final String DEFAULT_HOST = "127.0.0.1";
    private static final int DEFAULT_PORT = 5000;
    private static final int CONNECT_TIMEOUT_MILLIS = 5000;

    private ChatClient() {
    }

    public static void main(String[] args) {
        if (args.length > 2) {
            System.err.println("Usage: ChatClient [host] [port]");
            System.exit(1);
        }

        String host = args.length > 0 ? args[0] : DEFAULT_HOST;
        int port = DEFAULT_PORT;
        if (args.length == 2) {
            try {
                port = Integer.parseInt(args[1]);
                if (port < 1 || port > 65535) {
                    throw new NumberFormatException("Port is out of range");
                }
            } catch (NumberFormatException exception) {
                System.err.println("Port must be a number between 1 and 65535.");
                System.exit(1);
            }
        }

        try {
            run(host, port);
        } catch (IOException exception) {
            System.err.println("Chat connection failed: " + exception.getMessage());
            System.exit(1);
        }
    }

    private static void run(String host, int port) throws IOException {
        try (Socket socket = new Socket();
             BufferedReader console = new BufferedReader(
                     new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS);
            BufferedReader serverInput = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter serverOutput = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);

            Thread receiver = new Thread(() -> receiveMessages(serverInput, socket), "chat-server-listener");
            receiver.setDaemon(true);
            receiver.start();

            System.out.print("Username: ");
            System.out.flush();
            String username = console.readLine();
            if (username == null) {
                return;
            }
            serverOutput.println(username);

            String message;
            while ((message = console.readLine()) != null) {
                serverOutput.println(message);
                if ("/quit".equalsIgnoreCase(message.trim())) {
                    break;
                }
            }
        }
    }

    private static void receiveMessages(BufferedReader input, Socket socket) {
        try {
            String message;
            while ((message = input.readLine()) != null) {
                System.out.println(message);
            }
            if (!socket.isClosed()) {
                System.out.println("Disconnected from the chat server.");
            }
        } catch (IOException exception) {
            if (!socket.isClosed()) {
                System.err.println("Lost connection to the chat server: " + exception.getMessage());
            }
        }
    }
}
