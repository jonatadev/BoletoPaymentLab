# Imports a Dependency-Check XML report into the local DefectDojo instance.
# The API token is read from the environment or the ignored .env file and is never printed.
param([string] $Report = $env:REPORT)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

function Stop-Import {
    param([string] $Message)
    [Console]::Error.WriteLine("FAIL defectdojo-import: $Message")
    exit 1
}

function Get-Setting {
    param([string] $Name, [string] $Default = '')
    $value = [Environment]::GetEnvironmentVariable($Name)
    if (-not [string]::IsNullOrWhiteSpace($value)) { return $value.Trim() }
    $file = Join-Path $root '.env'
    if (Test-Path -LiteralPath $file) {
        foreach ($line in Get-Content -LiteralPath $file) {
            if ($line -match "^\s*$Name\s*=\s*(.+?)\s*$") { return $Matches[1].Trim('"', "'") }
        }
    }
    return $Default
}

# The token must not leave this machine.
$address = Get-Setting 'DEFECTDOJO_URL' "http://127.0.0.1:$(Get-Setting 'DD_PORT' '8088')"
$server = $null
if (-not [Uri]::TryCreate($address, [UriKind]::Absolute, [ref] $server) -or
    $server.Scheme -notin @('http', 'https') -or
    $server.Host -notin @('127.0.0.1', 'localhost', '[::1]')) {
    Stop-Import 'DEFECTDOJO_URL must be an http(s) loopback address, such as http://127.0.0.1:8088.'
}

if ([string]::IsNullOrWhiteSpace($Report)) { $Report = 'build/reports/dependency-check/dependency-check-report.xml' }
if (-not [IO.Path]::IsPathRooted($Report)) { $Report = Join-Path $root $Report }
if (-not (Test-Path -LiteralPath $Report -PathType Leaf)) {
    Stop-Import "report not found: $Report. Run make security-check or set REPORT to an XML report."
}

$xml = New-Object System.Xml.XmlDocument
$xml.XmlResolver = $null
try { $xml.Load($Report) } catch { Stop-Import "the report is not valid XML: $Report" }
if ($xml.DocumentElement.LocalName -ne 'analysis' -or $xml.DocumentElement.NamespaceURI -notlike '*dependency-check*') {
    Stop-Import "the file is not a Dependency-Check XML report: $Report"
}
# An empty report would close every finding recorded so far.
if ($xml.SelectNodes("/*/*[local-name()='dependencies']/*[local-name()='dependency']").Count -eq 0) {
    Stop-Import 'the report lists no dependencies, so the scan is probably incomplete.'
}
$reportDate = $xml.SelectSingleNode("/*/*[local-name()='projectInfo']/*[local-name()='reportDate']").InnerText

$token = Get-Setting 'DEFECTDOJO_API_TOKEN'
if (-not $token) { Stop-Import 'set DEFECTDOJO_API_TOKEN in the ignored .env file.' }

Write-Output "Importing the report of $reportDate into $($server.GetLeftPart([UriPartial]::Authority))"

Add-Type -AssemblyName System.Net.Http
$handler = New-Object System.Net.Http.HttpClientHandler
$handler.AllowAutoRedirect = $false
$handler.UseProxy = $false
$client = New-Object System.Net.Http.HttpClient($handler)
$client.Timeout = [TimeSpan]::FromMinutes(10)
$form = New-Object System.Net.Http.MultipartFormDataContent
$stream = $null
try {
    if (-not $client.DefaultRequestHeaders.TryAddWithoutValidation('Authorization', "Token $token")) {
        Stop-Import 'DEFECTDOJO_API_TOKEN has an invalid format.'
    }
    $fields = [ordered] @{
        scan_type           = 'Dependency Check Scan'
        product_type_name   = 'Boleto Payment Lab'
        product_name        = 'BoletoPaymentLab'
        engagement_name     = 'Local dependency review'
        test_title          = 'Gradle dependencies'
        auto_create_context = 'true'
        close_old_findings  = 'true'
    }
    foreach ($name in $fields.Keys) {
        $form.Add((New-Object System.Net.Http.StringContent($fields[$name])), $name)
    }
    $stream = [IO.File]::OpenRead($Report)
    $file = New-Object System.Net.Http.StreamContent($stream)
    $file.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::Parse('application/xml')
    $form.Add($file, 'file', 'dependency-check-report.xml')

    try {
        $response = $client.PostAsync((New-Object Uri($server, '/api/v2/reimport-scan/')), $form).GetAwaiter().GetResult()
        $body = $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
    } catch {
        Stop-Import 'DefectDojo did not answer. Start it with make defectdojo-up and wait for the sign-in page.'
    }
    $status = [int] $response.StatusCode
    if ($status -in 401, 403) { Stop-Import "DefectDojo refused the token or its permissions (HTTP $status)." }
    if (-not $response.IsSuccessStatusCode) {
        $detail = $body.Replace($token, '[REDACTED]')
        Stop-Import "HTTP ${status}: $($detail.Substring(0, [Math]::Min(500, $detail.Length)))"
    }
    $result = $body | ConvertFrom-Json
} finally {
    if ($stream) { $stream.Dispose() }
    $form.Dispose()
    $client.Dispose()
}

$delta = $result.statistics.delta
if ($delta) {
    Write-Output ('New: {0}  Closed: {1}  Reactivated: {2}  Unchanged: {3}' -f $delta.created.total.total,
        $delta.closed.total.total, $delta.reactivated.total.total, $delta.untouched.total.total)
}
Write-Output "PASS defectdojo-import: $($server.GetLeftPart([UriPartial]::Authority))/test/$($result.test)"
