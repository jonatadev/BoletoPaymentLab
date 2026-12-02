param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('help', 'fmt-check', 'test', 'test-one', 'integration', 'docs-check', 'security-check', 'verify-fast', 'verify')]
    [string] $Task
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root

if ($Task -eq 'help') {
    @'
Windows verification targets (Java 25, Node.js 22+, and project dependencies):
  make fmt-check              Check formatting for the API and MCP
  make test                   Run API and MCP unit tests
  make test-one TEST=<filter> Run a selected API test (Gradle filter)
  make integration            Run integration tests (Docker required)
  make docs-check             Type-check and build the documentation
  make security-check         Analyze API and MCP dependencies for known CVEs
  make verify-fast            Check formatting and unit tests
  make verify                 Run formatting, tests, integration, and docs checks
Set VERBOSE=1 to display complete output. Logs: .make-logs/

Local DefectDojo (Docker and .env values required; see README.md):
  make defectdojo-up          Start DefectDojo on 127.0.0.1
  make defectdojo-import      Import the Dependency-Check XML report (REPORT=<file>)
  make defectdojo-down        Stop DefectDojo and keep its data
'@ | Write-Output
    exit 0
}

if ($Task -eq 'test-one' -and [string]::IsNullOrWhiteSpace($env:TEST)) {
    [Console]::Error.WriteLine('FAIL test-one: set TEST to a Gradle test filter.')
    exit 2
}

$logDir = Join-Path $root '.make-logs'
New-Item -ItemType Directory -Force -Path $logDir | Out-Null
$gradle = Join-Path $root 'gradlew.bat'

function Invoke-Check {
    param([string] $Name, [string] $Executable, [string[]] $Arguments)
    $stdout = Join-Path $logDir "$Name.stdout.log"
    $stderr = Join-Path $logDir "$Name.stderr.log"
    try {
        $process = Start-Process -FilePath $Executable -ArgumentList $Arguments -WorkingDirectory $root `
            -NoNewWindow -PassThru -RedirectStandardOutput $stdout -RedirectStandardError $stderr
        $null = $process.Handle
        $process.WaitForExit()
        $process.Refresh()
        $code = $process.ExitCode
        if ($null -eq $code) { throw 'The process exit code was unavailable.' }
    } catch {
        [Console]::Error.WriteLine("FAIL ${Name}: could not start verification: $($_.Exception.Message)")
        exit 1
    }
    if ($env:VERBOSE -eq '1') {
        Get-Content -LiteralPath $stdout, $stderr | Write-Output
    }
    if ($code -ne 0) {
        [Console]::Error.WriteLine("FAIL $Name (exit $code). Logs: $stdout ; $stderr")
        if ($env:VERBOSE -ne '1') {
            [Console]::Error.WriteLine('Last 20 lines from each non-empty log:')
            foreach ($file in @($stdout, $stderr)) {
                if ((Get-Item -LiteralPath $file).Length -gt 0) {
                    [Console]::Error.WriteLine("--- $([IO.Path]::GetFileName($file)) ---")
                    Get-Content -LiteralPath $file -Tail 20 | ForEach-Object { [Console]::Error.WriteLine($_) }
                }
            }
        }
        exit $code
    }
    Write-Output "PASS $Name"
}

function Invoke-Format { Invoke-Check 'fmt-check' $gradle @('spotlessCheck', '--console=plain') }
function Invoke-Tests { Invoke-Check 'test' $gradle @(':test', ':boleto-analytics-mcp:test', '--console=plain') }
function Invoke-Integration { Invoke-Check 'integration' $gradle @(':integrationTest', '--console=plain') }
# Passes the key to Gradle through the environment only; its value is never printed.
function Import-NvdApiKey {
    $file = Join-Path $root '.env'
    if (-not [string]::IsNullOrWhiteSpace($env:NVD_API_KEY) -or -not (Test-Path -LiteralPath $file)) { return }
    foreach ($line in Get-Content -LiteralPath $file) {
        if ($line -match '^\s*NVD_API_KEY\s*=\s*(.+?)\s*$') {
            $env:NVD_API_KEY = $Matches[1].Trim('"', "'")
            return
        }
    }
}
function Invoke-Docs {
    $npm = (Get-Command npm.cmd -ErrorAction Stop).Source
    Invoke-Check 'docs-typecheck' $npm @('--prefix', 'docs-site', 'run', 'typecheck')
    Invoke-Check 'docs-build' $npm @('--prefix', 'docs-site', 'run', 'build')
}

switch ($Task) {
    'fmt-check' { Invoke-Format }
    'test' { Invoke-Tests }
    'test-one' { Invoke-Check 'test-one' $gradle @(':test', '--tests', ('"' + $env:TEST.Replace('"', '\"') + '"'), '--console=plain') }
    'integration' { Invoke-Integration }
    'docs-check' { Invoke-Docs }
    'security-check' { Import-NvdApiKey; Invoke-Check 'security-check' $gradle @(':dependencyCheckAggregate', '--rerun-tasks', '--no-daemon', '-Dorg.gradle.jvmargs=-Xmx2g', '--console=plain') }
    'verify-fast' { Invoke-Format; Invoke-Tests }
    'verify' { Invoke-Format; Invoke-Tests; Invoke-Integration; Invoke-Docs }
}
