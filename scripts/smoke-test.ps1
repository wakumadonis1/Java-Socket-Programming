$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $PSScriptRoot
$buildScript = Join-Path $projectRoot "build.ps1"
& $buildScript
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

$classDirectory = Join-Path $projectRoot "build\classes"
$port = Get-Random -Minimum 51000 -Maximum 59000
$serverOutput = Join-Path $projectRoot "build\smoke-server.log"
$serverError = Join-Path $projectRoot "build\smoke-server-error.log"
$serverArguments = '-cp "{0}" chat.ChatServer {1}' -f $classDirectory, $port
$server = Start-Process -FilePath (Get-Command java).Source `
    -ArgumentList $serverArguments `
    -PassThru `
    -RedirectStandardOutput $serverOutput `
    -RedirectStandardError $serverError
$clients = [System.Collections.Generic.List[object]]::new()

function Read-Until {
    param(
        [System.IO.StreamReader]$Reader,
        [string]$ExpectedText
    )

    while ($true) {
        $line = $Reader.ReadLine()
        if ($null -eq $line) {
            throw "The server closed a client connection before sending '$ExpectedText'."
        }
        if ($line.Contains($ExpectedText)) {
            return $line
        }
    }
}

try {
    $ready = $false
    for ($attempt = 0; $attempt -lt 40; $attempt++) {
        if ($server.HasExited) {
            throw "The server exited during startup. See $serverError."
        }
        $probe = [System.Net.Sockets.TcpClient]::new()
        try {
            $probe.Connect("127.0.0.1", $port)
            $probe.Close()
            $ready = $true
            break
        } catch {
            $probe.Close()
            Start-Sleep -Milliseconds 100
        }
    }
    if (-not $ready) {
        throw "The chat server did not open port $port."
    }

    $utf8 = [System.Text.UTF8Encoding]::new($false)
    for ($index = 1; $index -le 5; $index++) {
        $client = [System.Net.Sockets.TcpClient]::new()
        $client.ReceiveTimeout = 5000
        $client.Connect("127.0.0.1", $port)
        $stream = $client.GetStream()
        $reader = [System.IO.StreamReader]::new($stream, $utf8)
        $writer = [System.IO.StreamWriter]::new($stream, $utf8)
        $writer.AutoFlush = $true
        $writer.NewLine = "`n"
        $prompt = $reader.ReadLine()
        if ($prompt -notlike "Enter your username*") {
            throw "Unexpected server username prompt: $prompt"
        }
        $writer.WriteLine("User$index")
        Read-Until -Reader $reader -ExpectedText "Connected as User$index"
        $clients.Add([pscustomobject]@{
            Socket = $client
            Reader = $reader
            Writer = $writer
        })
    }

    Read-Until -Reader $clients[0].Reader -ExpectedText "* User5 joined the chat *" | Out-Null
    $clients[0].Writer.WriteLine("five-client smoke test")
    foreach ($client in $clients) {
        Read-Until -Reader $client.Reader -ExpectedText "User1: five-client smoke test" | Out-Null
    }

    $clients[2].Socket.Close()
    Read-Until -Reader $clients[0].Reader -ExpectedText "* User3 left the chat *" | Out-Null
    Write-Output "PASS: five clients connected, a message reached all clients, and a disconnect was announced."
} finally {
    foreach ($client in $clients) {
        $client.Socket.Close()
    }
    if (-not $server.HasExited) {
        Stop-Process -Id $server.Id -Force
        Wait-Process -Id $server.Id -ErrorAction SilentlyContinue
    }
}
