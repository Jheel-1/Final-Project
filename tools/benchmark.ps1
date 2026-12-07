$ErrorActionPreference = 'Stop'
$projectDirectory = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $projectDirectory
$started = $false
try {
    $driver = Get-ChildItem -Path '.maven-repository/com/mysql/mysql-connector-j/8.0.33/*.jar' -ErrorAction SilentlyContinue | Select-Object -First 1 -ExpandProperty FullName
    if (-not $driver) {
        mvn -B -ntp '-Dmaven.repo.local=.maven-repository' -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw 'Maven dependency setup failed.' }
        $driver = Get-ChildItem -Path '.maven-repository/com/mysql/mysql-connector-j/8.0.33/*.jar' | Select-Object -First 1 -ExpandProperty FullName
    }
    docker compose -f docs/compose.perf.yaml up -d --wait
    if ($LASTEXITCODE -ne 0) { throw 'The isolated benchmark database failed to start.' }
    $started = $true
    New-Item -ItemType Directory -Force -Path .local/doc-classes | Out-Null
    javac -encoding UTF-8 -d .local/doc-classes src/main/java/edu/studentplanner/data/Sql.java
    if ($LASTEXITCODE -ne 0) { throw 'Could not compile the application SQL catalog.' }
    $benchmarkClasspath = '.local/doc-classes' + [IO.Path]::PathSeparator + $driver
    java --class-path $benchmarkClasspath tools/Benchmark.java
    if ($LASTEXITCODE -ne 0) { throw 'Benchmark failed; no completed report should be claimed.' }
} finally {
    if ($started) { docker compose -f docs/compose.perf.yaml down }
    Pop-Location
}