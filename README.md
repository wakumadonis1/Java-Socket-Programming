# Java Real-Time Chat

A small TCP chat application built with Java sockets and threads. The server accepts multiple clients, broadcasts messages immediately, announces joins and departures, and reports unexpected disconnections. It uses only the Java standard library.

## Requirements

- JDK 17 or newer
- Windows PowerShell (the included scripts use `.ps1`)

## Run locally

Open a PowerShell window in the project directory and start the server:

```powershell
.\run-server.ps1
```

Open another PowerShell window for each participant:

```powershell
.\run-client.ps1
```

Enter a unique username, then type messages. Enter `/quit` to leave gracefully; closing a client window also notifies the other participants. The server defaults to port `5000`. To choose another port:

```powershell
.\run-server.ps1 -Port 6000
.\run-client.ps1 -Port 6000
```

The first client argument can be the server's host name or IP address. For example, connect to a server on the local network with:

```powershell
.\run-client.ps1 -HostName 192.168.1.25 -Port 5000
```

For LAN use, allow inbound TCP traffic on the server's chosen port in Windows Firewall. Keep the server running while clients are connected.

## Build manually

```powershell
.\build.ps1
java -cp .\build\classes chat.ChatServer 5000
java -cp .\build\classes chat.ChatClient 127.0.0.1 5000
```

Run the socket integration check (requires JDK 17+):

```powershell
.\scripts\smoke-test.ps1
```

## Short demonstration

1. Start one server window.
2. Start five client windows, using different usernames.
3. Send a message from one client and show it arriving in the other four.
4. Type `/quit` in one client and show the departure notification. Close another client window to demonstrate unexpected-disconnect handling.

For the assignment screenshots, capture the server and at least two clients after the join notifications and a broadcast are visible. Save them in `screenshots\` before submitting.

## How it works

- `ChatServer` listens with `ServerSocket` and starts a dedicated Java thread for each accepted socket.
- `ChatClient` connects with `Socket`; a background reader thread receives messages while the main thread accepts keyboard input.
- Messages are UTF-8, line-delimited text. Usernames are limited to 20 characters and unique without regard to case.
- The server broadcasts to all connected clients and removes disconnected clients when their socket closes.

## Project files

- `src\main\java\chat\ChatServer.java` — multithreaded chat server
- `src\main\java\chat\ChatClient.java` — console client
- `build.ps1` — compile source with `javac`
- `run-server.ps1` and `run-client.ps1` — build and launch scripts
- `scripts\smoke-test.ps1` — verify five simultaneous clients, message broadcast, and disconnect notification
- `.github\workflows\ci.yml` — compile and run the smoke test on pushes and pull requests
