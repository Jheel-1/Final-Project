param([string]$BaseUrl = 'http://localhost:8080')
$ErrorActionPreference = 'Stop'
$projectDirectory = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectDirectory
$jars = Get-ChildItem -LiteralPath '.maven-repository/com/fasterxml/jackson/core' -Filter '*.jar' -Recurse | Select-Object -ExpandProperty FullName
if (-not $jars) { throw 'Build with the project-local Maven cache before running this optional browser check.' }
java --class-path ($jars -join [IO.Path]::PathSeparator) tools/BrowserCheck.java $BaseUrl
exit $LASTEXITCODE
