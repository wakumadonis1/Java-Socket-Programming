$ErrorActionPreference = "Stop"

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$sourceRoot = Join-Path $projectRoot "src\main\java"
$outputDirectory = Join-Path $projectRoot "build\classes"
$sources = Get-ChildItem -Path $sourceRoot -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }

if (-not $sources) {
    throw "No Java source files were found under $sourceRoot."
}

New-Item -ItemType Directory -Path $outputDirectory -Force | Out-Null
& javac -encoding UTF-8 -d $outputDirectory $sources
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

Write-Output "Compiled Java classes to $outputDirectory"
