<#
.SYNOPSIS
    Builds, deploys, and starts the Intelligent Power Consumption & Theft Detection System on Apache Tomcat.

.PARAMETER Port
    HTTP port to run Tomcat on (defaults to Tomcat's configured port, 8080).
    If the default port is already occupied by another process, the script automatically picks
    the next free port (8081-8090) using an isolated CATALINA_BASE under %TEMP% without modifying
    your global Tomcat server.xml.

.PARAMETER SkipBuild
    Skip `mvn clean package` and deploy the existing target\intelligent-power-system.war.

.PARAMETER Foreground
    Run Tomcat in the current terminal (`catalina.bat run`) instead of opening a separate window.

.PARAMETER OpenBrowser
    Open the application URL in the default browser once Tomcat is ready.
#>
[CmdletBinding()]
param(
    [int]$Port = 0,
    [switch]$SkipBuild,
    [switch]$Foreground,
    [switch]$OpenBrowser
)

$ErrorActionPreference = "Stop"

$ProjectRoot = if ($PSScriptRoot) { $PSScriptRoot } else { (Get-Location).Path }
$PomPath     = Join-Path $ProjectRoot "pom.xml"
$AppContext  = "intelligent-power-system"
$WarPath     = Join-Path $ProjectRoot "target\$AppContext.war"
$DbPropsPath = Join-Path $ProjectRoot "src\main\resources\db.properties"

function Write-Step([string]$Message) {
    Write-Host ""
    Write-Host "==> $Message" -ForegroundColor Cyan
}

function Write-Ok([string]$Message) {
    Write-Host "  [OK] $Message" -ForegroundColor Green
}

function Write-Warn([string]$Message) {
    Write-Host "  [WARN] $Message" -ForegroundColor Yellow
}

function Write-Fail([string]$Message) {
    Write-Host "  [ERROR] $Message" -ForegroundColor Red
}

function Test-TcpPort([string]$HostName, [int]$TargetPort, [int]$TimeoutMs = 1500) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect($HostName, $TargetPort, $null, $null)
        if ($async.AsyncWaitHandle.WaitOne($TimeoutMs, $false)) {
            $client.EndConnect($async)
            return $true
        }
        return $false
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Get-ListeningProcessInfo([int]$TargetPort) {
    try {
        $conn = Get-NetTCPConnection -State Listen -LocalPort $TargetPort -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($conn) {
            $proc = Get-Process -Id $conn.OwningProcess -ErrorAction SilentlyContinue
            if ($proc) {
                return "$($proc.ProcessName) (PID $($conn.OwningProcess))"
            }
            return "PID $($conn.OwningProcess)"
        }
    } catch {
        # Ignore if Get-NetTCPConnection is restricted
    }
    return $null
}

function Find-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        return $env:JAVA_HOME
    }
    $javaCmd = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCmd -and $javaCmd.Source) {
        $binDir = Split-Path -Parent $javaCmd.Source
        $candidate = Split-Path -Parent $binDir
        if (Test-Path (Join-Path $candidate "bin\javac.exe")) {
            return $candidate
        }
    }
    $searchPatterns = @(
        "C:\tools\jdk-*",
        "$env:LOCALAPPDATA\Programs\Eclipse Adoptium\jdk-*",
        "C:\Program Files\Eclipse Adoptium\jdk-*",
        "C:\Program Files\Java\jdk-*"
    )
    foreach ($pattern in $searchPatterns) {
        $found = Get-ChildItem -Path $pattern -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            Where-Object { Test-Path (Join-Path $_.FullName "bin\java.exe") } |
            Select-Object -First 1
        if ($found) {
            return $found.FullName
        }
    }
    return $null
}

function Find-MavenCmd {
    $mvnCmd = Get-Command mvn -ErrorAction SilentlyContinue
    if ($mvnCmd -and $mvnCmd.Source) {
        return $mvnCmd.Source
    }
    if ($env:MAVEN_HOME -and (Test-Path (Join-Path $env:MAVEN_HOME "bin\mvn.cmd"))) {
        return (Join-Path $env:MAVEN_HOME "bin\mvn.cmd")
    }
    if ($env:M2_HOME -and (Test-Path (Join-Path $env:M2_HOME "bin\mvn.cmd"))) {
        return (Join-Path $env:M2_HOME "bin\mvn.cmd")
    }
    $searchPatterns = @(
        "C:\tools\apache-maven-*",
        "C:\Program Files\Apache\maven*",
        "$env:USERPROFILE\tools\apache-maven-*"
    )
    foreach ($pattern in $searchPatterns) {
        $found = Get-ChildItem -Path $pattern -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            Where-Object { Test-Path (Join-Path $_.FullName "bin\mvn.cmd") } |
            Select-Object -First 1
        if ($found) {
            return (Join-Path $found.FullName "bin\mvn.cmd")
        }
    }
    return $null
}

function Find-TomcatHome {
    if ($env:CATALINA_HOME -and (Test-Path (Join-Path $env:CATALINA_HOME "bin\catalina.bat"))) {
        return $env:CATALINA_HOME
    }
    $searchPatterns = @(
        "C:\tools\apache-tomcat-*",
        "C:\Program Files\Apache Software Foundation\Tomcat*",
        "C:\apache-tomcat-*",
        "$env:USERPROFILE\tools\apache-tomcat-*"
    )
    foreach ($pattern in $searchPatterns) {
        $found = Get-ChildItem -Path $pattern -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            Where-Object { Test-Path (Join-Path $_.FullName "bin\catalina.bat") } |
            Select-Object -First 1
        if ($found) {
            return $found.FullName
        }
    }
    return $null
}

function Get-DefaultTomcatPort([string]$TomcatHome) {
    $serverXml = Join-Path $TomcatHome "conf\server.xml"
    if (Test-Path $serverXml) {
        $content = Get-Content -Path $serverXml -Raw
        $match = [regex]::Match($content, '<Connector\s+port="(\d+)"\s+protocol="HTTP/1\.1"')
        if ($match.Success) {
            return [int]$match.Groups[1].Value
        }
    }
    return 8080
}

try {
    Write-Host "==========================================================" -ForegroundColor Cyan
    Write-Host "  Intelligent Power Consumption & Theft Detection System  " -ForegroundColor Cyan
    Write-Host "==========================================================" -ForegroundColor Cyan

    # 1. Verify project structure
    Write-Step "Checking project files and prerequisites"
    if (-not (Test-Path $PomPath)) {
        Write-Fail "pom.xml not found in $ProjectRoot"
        exit 1
    }
    Write-Ok "Project root: $ProjectRoot"

    # 2. Check Java (JDK 11+)
    $JavaHome = Find-JavaHome
    if (-not $JavaHome) {
        Write-Fail "Java JDK 11+ not found. Install JDK 11/17/21 and set JAVA_HOME."
        exit 1
    }
    $env:JAVA_HOME = $JavaHome
    $JavaExe = Join-Path $JavaHome "bin\java.exe"
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $javaVerOutput = (& $JavaExe -version 2>&1 | Select-Object -First 1).ToString()
    } finally {
        $ErrorActionPreference = $prevEap
    }
    $verMatch = [regex]::Match($javaVerOutput, '"(\d+)')
    if ($verMatch.Success -and [int]$verMatch.Groups[1].Value -lt 11) {
        Write-Fail "Java 11+ is required, but found: $javaVerOutput"
        exit 1
    }
    Write-Ok "Java: $javaVerOutput ($JavaHome)"

    # 3. Check Maven
    $MavenCmd = Find-MavenCmd
    if (-not $MavenCmd) {
        Write-Fail "Apache Maven not found. Install Maven and add its bin folder to PATH."
        exit 1
    }
    $prevEap = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $mvnVerLine = (& $MavenCmd -version 2>&1 | Select-Object -First 1).ToString()
    } finally {
        $ErrorActionPreference = $prevEap
    }
    Write-Ok "Maven: $mvnVerLine ($MavenCmd)"

    # 4. Check Apache Tomcat
    $TomcatHome = Find-TomcatHome
    if (-not $TomcatHome) {
        Write-Fail "Apache Tomcat 9 not found. Install Tomcat 9 and set CATALINA_HOME."
        exit 1
    }
    $env:CATALINA_HOME = $TomcatHome
    $releaseNotes = Join-Path $TomcatHome "RELEASE-NOTES"
    $tomcatLabel = $TomcatHome
    if (Test-Path $releaseNotes) {
        $tMatch = Select-String -Path $releaseNotes -Pattern "Apache Tomcat Version\s+[\d\.]+" | Select-Object -First 1
        if ($tMatch) {
            $tomcatLabel = "$($tMatch.Line.Trim()) ($TomcatHome)"
        }
    }
    Write-Ok "Tomcat: $tomcatLabel"

    # 5. Check MySQL connectivity (non-fatal because app supports H2 fallback)
    if (Test-TcpPort -HostName "localhost" -TargetPort 3306) {
        Write-Ok "MySQL port 3306 is reachable"
    } else {
        Write-Warn "MySQL port 3306 is not reachable. App will fall back to embedded H2 (MySQL mode) if db.h2.fallback=true."
    }
    if (Test-Path $DbPropsPath) {
        Write-Ok "Database config found: src\main\resources\db.properties"
    } else {
        Write-Warn "src\main\resources\db.properties not found."
    }

    # 6. Build WAR with Maven
    if ($SkipBuild) {
        Write-Step "Skipping Maven build (-SkipBuild specified)"
    } else {
        Write-Step "Building project with Maven (clean package)"
        Push-Location $ProjectRoot
        try {
            & $MavenCmd clean package
            if ($LASTEXITCODE -ne 0) {
                Write-Fail "Maven build failed with exit code $LASTEXITCODE."
                exit $LASTEXITCODE
            }
        } finally {
            Pop-Location
        }
        Write-Ok "Maven build succeeded"
    }

    if (-not (Test-Path $WarPath)) {
        Write-Fail "Expected WAR file not found: $WarPath"
        exit 1
    }
    $warSizeMb = [math]::Round((Get-Item $WarPath).Length / 1MB, 2)
    Write-Ok "WAR artifact ready: target\$AppContext.war ($warSizeMb MB)"

    # 7. Select port and prepare deployment target
    $DefaultTomcatPort = Get-DefaultTomcatPort -TomcatHome $TomcatHome
    $ExplicitPort = ($Port -gt 0)
    $SelectedPort = if ($ExplicitPort) { $Port } else { $DefaultTomcatPort }

    if (Test-TcpPort -HostName "localhost" -TargetPort $SelectedPort) {
        $owner = Get-ListeningProcessInfo -TargetPort $SelectedPort
        $ownerText = if ($owner) { $owner } else { "another process" }
        if ($ExplicitPort) {
            Write-Fail "Requested port $SelectedPort is already in use by $ownerText."
            Write-Host "  Stop that process or choose another port with: .\run.ps1 -Port 8081" -ForegroundColor Yellow
            exit 1
        }
        Write-Warn "Default port $SelectedPort is already in use by $ownerText."
        $foundFree = $false
        for ($candidate = $DefaultTomcatPort + 1; $candidate -le $DefaultTomcatPort + 10; $candidate++) {
            if (-not (Test-TcpPort -HostName "localhost" -TargetPort $candidate)) {
                $SelectedPort = $candidate
                $foundFree = $true
                break
            }
        }
        if (-not $foundFree) {
            Write-Fail "Could not find a free port between $($DefaultTomcatPort + 1) and $($DefaultTomcatPort + 10)."
            exit 1
        }
        Write-Warn "Using free port $SelectedPort instead (isolated CATALINA_BASE; global Tomcat config unchanged)."
    }

    # 8. Deploy WAR to Tomcat
    Write-Step "Deploying WAR to Apache Tomcat"
    $GlobalWarDest = Join-Path $TomcatHome "webapps\$AppContext.war"
    Copy-Item -Path $WarPath -Destination $GlobalWarDest -Force
    Write-Ok "Deployed to $GlobalWarDest"

    $UseIsolatedBase = ($SelectedPort -ne $DefaultTomcatPort)
    if ($UseIsolatedBase) {
        $CatalinaBase = Join-Path $env:TEMP "$AppContext-tomcat-$SelectedPort"
        $offset = $SelectedPort - $DefaultTomcatPort
        $shutdownPort = 8005 + $offset
        $redirectPort = 8443 + $offset
        $ajpPort      = 8009 + $offset

        foreach ($sub in @("conf", "logs", "temp", "work", "webapps")) {
            New-Item -ItemType Directory -Force -Path (Join-Path $CatalinaBase $sub) | Out-Null
        }
        Copy-Item -Path (Join-Path $TomcatHome "conf\*") -Destination (Join-Path $CatalinaBase "conf") -Recurse -Force

        $baseServerXml = Join-Path $CatalinaBase "conf\server.xml"
        $xml = Get-Content -Path $baseServerXml -Raw
        $xml = $xml.Replace('port="8005"', "port=""$shutdownPort""")
        $xml = $xml.Replace("port=""$DefaultTomcatPort""", "port=""$SelectedPort""")
        $xml = $xml.Replace('redirectPort="8443"', "redirectPort=""$redirectPort""")
        $xml = $xml.Replace('port="8009"', "port=""$ajpPort""")
        Set-Content -Path $baseServerXml -Value $xml -NoNewline

        $baseExploded = Join-Path $CatalinaBase "webapps\$AppContext"
        if (Test-Path $baseExploded) {
            Remove-Item -Path $baseExploded -Recurse -Force
        }
        Copy-Item -Path $WarPath -Destination (Join-Path $CatalinaBase "webapps\$AppContext.war") -Force
        $env:CATALINA_BASE = $CatalinaBase
        Write-Ok "Prepared isolated CATALINA_BASE on port $SelectedPort ($CatalinaBase)"
    } else {
        $globalExploded = Join-Path $TomcatHome "webapps\$AppContext"
        if (Test-Path $globalExploded) {
            Remove-Item -Path $globalExploded -Recurse -Force
        }
        $env:CATALINA_BASE = $TomcatHome
    }

    # 9. Start Tomcat
    $CatalinaBat = Join-Path $TomcatHome "bin\catalina.bat"
    $AppUrl      = "http://localhost:$SelectedPort/$AppContext/"
    $LoginUrl    = "http://localhost:$SelectedPort/$AppContext/login.html"
    $SessionUrl  = "http://localhost:$SelectedPort/$AppContext/api/auth/session"

    if ($Foreground) {
        Write-Step "Starting Apache Tomcat in foreground on $AppUrl (Ctrl+C to stop)"
        & $CatalinaBat run
        exit $LASTEXITCODE
    }

    Write-Step "Starting Apache Tomcat on port $SelectedPort"
    & $CatalinaBat start
    if ($LASTEXITCODE -ne 0) {
        Write-Fail "Failed to start Tomcat (exit code $LASTEXITCODE)."
        exit $LASTEXITCODE
    }

    # 10. Wait for app readiness
    Write-Host "  Waiting for application to respond at $AppUrl ..." -NoNewline
    $ready = $false
    $deadline = (Get-Date).AddSeconds(45)
    while ((Get-Date) -lt $deadline) {
        try {
            $resp = Invoke-WebRequest -Uri $AppUrl -UseBasicParsing -TimeoutSec 5
            if ($resp.StatusCode -eq 200) {
                $ready = $true
                break
            }
        } catch {
            # Still starting up
        }
        Write-Host "." -NoNewline
        Start-Sleep -Seconds 2
    }
    Write-Host ""

    if (-not $ready) {
        Write-Warn "Tomcat started, but $AppUrl did not respond with HTTP 200 within 45s. Check the Tomcat console window or logs in $env:CATALINA_BASE\logs."
        exit 0
    }

    Write-Ok "Application is live!"

    $dbMode = "unknown"
    try {
        $sessionResp = Invoke-RestMethod -Uri $SessionUrl -TimeoutSec 5
        if ($sessionResp -and $sessionResp.data -and $sessionResp.data.databaseMode) {
            $dbMode = $sessionResp.data.databaseMode
        }
    } catch {
        # Ignore probe error
    }

    Write-Host ""
    Write-Host "==========================================================" -ForegroundColor Green
    Write-Host "  App URL       : $AppUrl" -ForegroundColor Green
    Write-Host "  Login URL     : $LoginUrl" -ForegroundColor Green
    Write-Host "  Database Mode : $dbMode" -ForegroundColor Green
    Write-Host "  Admin Login   : admin@powergrid.io / admin123" -ForegroundColor White
    Write-Host "  Customer Login: aarav@powergrid.io / customer123" -ForegroundColor White
    Write-Host "  Tomcat Base   : $env:CATALINA_BASE" -ForegroundColor Gray
    Write-Host "==========================================================" -ForegroundColor Green

    if ($OpenBrowser) {
        Start-Process $AppUrl
    }
} catch {
    Write-Fail $_.Exception.Message
    exit 1
}
