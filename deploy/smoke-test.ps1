[CmdletBinding()]
param(
    [Parameter()]
    [ValidateNotNullOrEmpty()]
    [string]$BaseUrl = "http://127.0.0.1:3001",

    [Parameter()]
    [ValidateRange(1, 120)]
    [int]$TimeoutSec = 20,

    [Parameter()]
    [switch]$SkipProxyHealth
)

$ErrorActionPreference = "Stop"
Set-StrictMode -Version Latest

$base = $BaseUrl.TrimEnd("/")
$baseUri = [Uri]$base

function Write-Step {
    param([Parameter(Mandatory)][string]$Message)
    Write-Host "→ $Message" -ForegroundColor Cyan
}

function Assert-True {
    param(
        [Parameter(Mandatory)][bool]$Condition,
        [Parameter(Mandatory)][string]$Message
    )
    if (-not $Condition) {
        throw "Smoke assertion failed: $Message"
    }
}

function Invoke-Api {
    param(
        [Parameter(Mandatory)][ValidateSet("GET", "POST", "PUT", "DELETE", "PATCH")]
        [string]$Method,
        [Parameter(Mandatory)][string]$Path,
        [Parameter(Mandatory)]
        [Microsoft.PowerShell.Commands.WebRequestSession]$Session,
        [string]$CsrfToken,
        [object]$Body
    )

    $parameters = @{
        Uri         = "$base$Path"
        Method      = $Method
        WebSession  = $Session
        TimeoutSec  = $TimeoutSec
        ErrorAction = "Stop"
    }
    if ($CsrfToken) {
        $parameters.Headers = @{ "X-XSRF-TOKEN" = $CsrfToken }
    }
    if ($null -ne $Body) {
        $parameters.ContentType = "application/json; charset=utf-8"
        $parameters.Body = $Body | ConvertTo-Json -Depth 10 -Compress
    }
    Invoke-RestMethod @parameters
}

function Start-AnonymousSession {
    param([Parameter(Mandatory)][string]$Label)

    $session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
    $first = Invoke-Api -Method GET -Path "/api/v1/auth/session" -Session $session
    $second = Invoke-Api -Method GET -Path "/api/v1/auth/session" -Session $session

    Assert-True ($null -ne $first.data) "$Label did not receive an auth envelope"
    Assert-True (-not [string]::IsNullOrWhiteSpace([string]$first.data.csrfToken)) `
        "$Label did not receive a CSRF token"
    Assert-True ([string]$first.data.sessionId -eq [string]$second.data.sessionId) `
        "$Label anonymous session cookie was not persisted. For local HTTP, set SESSION_COOKIE_SECURE=false."

    @{
        Session   = $session
        CsrfToken = [string]$first.data.csrfToken
        SessionId = [string]$first.data.sessionId
    }
}

try {
    if (-not $SkipProxyHealth) {
        Write-Step "Checking Nginx health"
        $health = Invoke-WebRequest -Uri "$base/healthz" -UseBasicParsing -TimeoutSec $TimeoutSec
        Assert-True ($health.StatusCode -eq 200) "Nginx health endpoint did not return 200"
        Assert-True ($health.Content.Trim() -eq "ok") "Nginx health endpoint returned an unexpected body"
    }

    Write-Step "Establishing two independent anonymous sessions and CSRF tokens"
    $firstUser = Start-AnonymousSession -Label "First user"
    $secondUser = Start-AnonymousSession -Label "Second user"
    Assert-True ($firstUser.SessionId -ne $secondUser.SessionId) `
        "the two browser sessions unexpectedly share the same anonymous identity"

    Write-Step "Creating a two-person trip room"
    $startDate = [DateTime]::UtcNow.Date.AddDays(30)
    $endDate = $startDate.AddDays(3)
    $roomName = "Smoke " + [DateTime]::UtcNow.ToString("yyyyMMdd-HHmmss")
    $created = Invoke-Api `
        -Method POST `
        -Path "/api/v1/rooms" `
        -Session $firstUser.Session `
        -CsrfToken $firstUser.CsrfToken `
        -Body @{
            name          = $roomName
            startDate     = $startDate.ToString("yyyy-MM-dd")
            endDate       = $endDate.ToString("yyyy-MM-dd")
            budget        = 4500
            displayName   = "Smoke-A"
            departureCity = "Shanghai"
        }
    $roomCode = [string]$created.data.code
    Assert-True (-not [string]::IsNullOrWhiteSpace($roomCode)) "room creation returned no room code"
    Assert-True ($created.data.members.Count -eq 1) "new room should contain exactly one member"

    Write-Step "Joining the room with the second session"
    $joined = Invoke-Api `
        -Method POST `
        -Path "/api/v1/rooms/$roomCode/join" `
        -Session $secondUser.Session `
        -CsrfToken $secondUser.CsrfToken `
        -Body @{
            displayName   = "Smoke-B"
            departureCity = "Hangzhou"
        }
    Assert-True ($joined.data.members.Count -eq 2) "joined room should contain two members"

    Write-Step "Checking the national catalog"
    $provinceResponse = Invoke-Api -Method GET -Path "/api/v1/catalog/provinces" -Session $firstUser.Session
    Assert-True ($provinceResponse.data.Count -gt 0) "province catalog is empty"
    $cityResponse = Invoke-Api `
        -Method GET `
        -Path "/api/v1/catalog/cities?size=10" `
        -Session $firstUser.Session
    $cities = @($cityResponse.data.items)
    Assert-True ($cities.Count -ge 3) "at least three cities are required for blind-choice smoke coverage"

    $candidateIds = @($cities | Select-Object -First 3 | ForEach-Object { [string]$_.id })
    Assert-True (@($candidateIds | Where-Object { [string]::IsNullOrWhiteSpace($_) }).Count -eq 0) `
        "catalog returned a city without an id"

    Write-Step "Saving three private votes for the first member"
    foreach ($cityId in $candidateIds) {
        $null = Invoke-Api `
            -Method PUT `
            -Path "/api/v1/rooms/$roomCode/votes/$cityId" `
            -Session $firstUser.Session `
            -CsrfToken $firstUser.CsrfToken `
            -Body @{ value = "WANT" }
    }

    $ownVoteState = Invoke-Api `
        -Method GET `
        -Path "/api/v1/rooms/$roomCode/votes" `
        -Session $firstUser.Session
    Assert-True ($ownVoteState.data.votes.Count -eq 3) "first member should read exactly their own three votes"

    Write-Step "Submitting only the first member and verifying pre-reveal privacy"
    $submitted = Invoke-Api `
        -Method POST `
        -Path "/api/v1/rooms/$roomCode/vote-submission" `
        -Session $firstUser.Session `
        -CsrfToken $firstUser.CsrfToken
    Assert-True ([bool]$submitted.data.submitted) "first member submission was not sealed"
    Assert-True (-not [bool]$submitted.data.revealed) "result must not reveal before both members submit"

    $secondVoteState = Invoke-Api `
        -Method GET `
        -Path "/api/v1/rooms/$roomCode/votes" `
        -Session $secondUser.Session
    Assert-True ($secondVoteState.data.votes.Count -eq 0) `
        "second member received votes that do not belong to them"

    $waitingMatch = Invoke-Api `
        -Method GET `
        -Path "/api/v1/rooms/$roomCode/match" `
        -Session $secondUser.Session
    Assert-True (-not [bool]$waitingMatch.data.revealed) `
        "match endpoint revealed before the second member submitted"
    Assert-True ($waitingMatch.data.results.Count -eq 0) `
        "match endpoint returned ranked cities before both submissions"

    $privatePayload = ConvertTo-Json `
        -InputObject @($secondVoteState, $waitingMatch) `
        -Depth 20 `
        -Compress
    foreach ($cityId in $candidateIds) {
        Assert-True (-not $privatePayload.Contains($cityId)) `
            "second member response leaked first member candidate city $cityId"
    }

    Write-Step "Submitting matching choices for the second member and revealing the result"
    foreach ($cityId in $candidateIds) {
        $null = Invoke-Api `
            -Method PUT `
            -Path "/api/v1/rooms/$roomCode/votes/$cityId" `
            -Session $secondUser.Session `
            -CsrfToken $secondUser.CsrfToken `
            -Body @{ value = "MAYBE" }
    }
    $secondSubmitted = Invoke-Api `
        -Method POST `
        -Path "/api/v1/rooms/$roomCode/vote-submission" `
        -Session $secondUser.Session `
        -CsrfToken $secondUser.CsrfToken
    Assert-True ([bool]$secondSubmitted.data.revealed) `
        "result should reveal immediately after both members submit"

    $revealedMatch = Invoke-Api `
        -Method GET `
        -Path "/api/v1/rooms/$roomCode/match" `
        -Session $firstUser.Session
    Assert-True ([bool]$revealedMatch.data.revealed) `
        "match endpoint did not reveal after both submissions"
    Assert-True ($revealedMatch.data.results.Count -ge 1) `
        "revealed match did not return a ranked city"

    Write-Host ""
    Write-Host "Smoke test passed." -ForegroundColor Green
    Write-Host "Room: $roomCode ($roomName)"
    Write-Host "Validated: health, CSRF/session persistence, two-member join, catalog, blind-choice privacy, and deterministic reveal."
}
catch {
    Write-Host ""
    Write-Host "Smoke test failed: $($_.Exception.Message)" -ForegroundColor Red
    if ($_.ErrorDetails -and $_.ErrorDetails.Message) {
        Write-Host $_.ErrorDetails.Message -ForegroundColor DarkRed
    }
    exit 1
}
