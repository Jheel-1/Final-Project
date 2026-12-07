param([string]$ChromePath = 'C:/Program Files/Google/Chrome/Application/chrome.exe')
$ErrorActionPreference = 'Stop'
$projectDirectory = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path -LiteralPath $ChromePath)) { throw 'Google Chrome is required to export the report HTML to PDF. Pass -ChromePath for another installation.' }
$profileDirectory = Join-Path $projectDirectory '.local/report-chrome'
New-Item -ItemType Directory -Force -Path $profileDirectory | Out-Null
foreach ($report in @('prelim', 'db_design')) {
    $source = Join-Path $projectDirectory ('docs/' + $report + '.html')
    $destination = Join-Path $projectDirectory ($report + '.pdf')
    $sourceUrl = ([Uri]$source).AbsoluteUri
    $arguments = @('--headless=new', '--disable-gpu', '--no-first-run', '--no-default-browser-check', '--allow-file-access-from-files', '--no-pdf-header-footer', ('--user-data-dir="{0}"' -f $profileDirectory), ('--print-to-pdf="{0}"' -f $destination), $sourceUrl)
    $process = Start-Process -FilePath $ChromePath -ArgumentList $arguments -WindowStyle Hidden -PassThru
    if (-not $process.WaitForExit(60000)) { Stop-Process -Id $process.Id; throw "PDF export timed out: $report" }
    if ($process.ExitCode -ne 0 -or -not (Test-Path -LiteralPath $destination)) { throw "PDF export failed: $report" }
    $bytes = [IO.File]::ReadAllBytes($destination)
    if ([Text.Encoding]::ASCII.GetString($bytes, 0, 5) -ne '%PDF-') { throw "Invalid PDF: $report" }
    Write-Output ("Created {0}.pdf ({1:N0} bytes)" -f $report, $bytes.Length)
}