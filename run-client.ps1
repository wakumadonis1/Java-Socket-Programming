param(
    [string]$HostName = "127.0.0.1",
    [int]$Port = 5000
)

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
& (Join-Path $projectRoot "build.ps1")
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

& java -cp (Join-Path $projectRoot "build\classes") chat.ChatClient $HostName $Port
