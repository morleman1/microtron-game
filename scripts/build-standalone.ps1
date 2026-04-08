param(
    [switch]$SkipBuild,
    [switch]$SkipInstaller,
    [switch]$IncludeExeInstaller,
    [switch]$KeepIntermediateFiles
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
$totalSteps = if ($IncludeExeInstaller -and -not $SkipInstaller) { 6 } else { 5 }

$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$repoRoot = (Resolve-Path (Join-Path $scriptDir "..")).Path
Set-Location $repoRoot

$outDir = Join-Path $repoRoot "out"
$inputDir = Join-Path $outDir "jpackage-input"
$portableZip = Join-Path $outDir "MicroTron-portable-win64.zip"
$appName = "MicroTron"
$menuGroup = "MicroTron"
$mainClass = "com.morleman.microtron.Launcher"
$mvnw = Join-Path $repoRoot "mvnw.cmd"
$iconSourcePng = Join-Path $repoRoot "src\main\resources\assets\img\appIcon.png"
$iconFile = Join-Path $outDir "MicroTron.ico"

function Resolve-JPackagePath {
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME "bin\jpackage.exe"
        if (Test-Path $candidate) {
            return $candidate
        }
    }

    $cmd = Get-Command jpackage -ErrorAction SilentlyContinue
    if ($cmd) {
        return $cmd.Source
    }

    throw "jpackage.exe not found. Set JAVA_HOME to a full JDK (21+), or add jpackage to PATH."
}

function New-WindowsIconFromPng {
    param(
        [Parameter(Mandatory = $true)]
        [string]$SourcePng,

        [Parameter(Mandatory = $true)]
        [string]$DestinationIco
    )

    if (-not (Test-Path $SourcePng)) {
        throw "App icon source not found: $SourcePng"
    }

    Add-Type -AssemblyName System.Drawing

    $sourceBitmap = $null
    $resizedBitmap = $null
    $graphics = $null
    $pngStream = $null
    $fileStream = $null
    $writer = $null

    try {
        $sourceBitmap = [System.Drawing.Bitmap]::FromFile($SourcePng)
        $resizedBitmap = New-Object System.Drawing.Bitmap 256, 256, ([System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
        $graphics = [System.Drawing.Graphics]::FromImage($resizedBitmap)

        $graphics.Clear([System.Drawing.Color]::Transparent)
        $graphics.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
        $graphics.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
        $graphics.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
        $graphics.CompositingQuality = [System.Drawing.Drawing2D.CompositingQuality]::HighQuality
        $graphics.DrawImage($sourceBitmap, 0, 0, 256, 256)

        $pngStream = New-Object System.IO.MemoryStream
        $resizedBitmap.Save($pngStream, [System.Drawing.Imaging.ImageFormat]::Png)
        $pngBytes = $pngStream.ToArray()

        $fileStream = [System.IO.File]::Open($DestinationIco, [System.IO.FileMode]::Create, [System.IO.FileAccess]::Write, [System.IO.FileShare]::None)
        $writer = New-Object System.IO.BinaryWriter($fileStream)

        # ICONDIR header
        $writer.Write([UInt16]0)
        $writer.Write([UInt16]1)
        $writer.Write([UInt16]1)

        # ICONDIRENTRY (single 256x256 PNG image)
        $writer.Write([byte]0)      # width 256
        $writer.Write([byte]0)      # height 256
        $writer.Write([byte]0)      # color count
        $writer.Write([byte]0)      # reserved
        $writer.Write([UInt16]1)    # planes
        $writer.Write([UInt16]32)   # bit count
        $writer.Write([UInt32]$pngBytes.Length)
        $writer.Write([UInt32]22)   # image data offset (6 + 16)
        $writer.Write($pngBytes)
    } finally {
        if ($writer) { $writer.Dispose() }
        if ($fileStream) { $fileStream.Dispose() }
        if ($pngStream) { $pngStream.Dispose() }
        if ($graphics) { $graphics.Dispose() }
        if ($resizedBitmap) { $resizedBitmap.Dispose() }
        if ($sourceBitmap) { $sourceBitmap.Dispose() }
    }

    return $DestinationIco
}

if (-not $SkipBuild) {
    Write-Host "[1/$totalSteps] Building project and copying runtime dependencies..."
    & $mvnw -DskipTests clean package dependency:copy-dependencies -DincludeScope=runtime -DoutputDirectory=target\libs
    if ($LASTEXITCODE -ne 0) {
        throw "Maven build failed with exit code $LASTEXITCODE"
    }
}

Write-Host "[2/$totalSteps] Preparing jpackage input..."
New-Item -ItemType Directory -Force -Path $outDir | Out-Null

if (-not $KeepIntermediateFiles) {
    @("installer-run.log", "msi-install.log", "msi-debug.log") | ForEach-Object {
        $logPath = Join-Path $outDir $_
        if (Test-Path $logPath) {
            Remove-Item -Path $logPath -Force -ErrorAction SilentlyContinue
        }
    }
}

$windowsIcon = New-WindowsIconFromPng -SourcePng $iconSourcePng -DestinationIco $iconFile
if (Test-Path $inputDir) {
    Remove-Item -Recurse -Force $inputDir
}
New-Item -ItemType Directory -Force -Path $inputDir | Out-Null

$mainJar = Get-ChildItem -Path "target" -Filter "*.jar" | Where-Object {
    $_.Name -notmatch "(sources|javadoc|tests|original)"
} | Sort-Object LastWriteTime -Descending | Select-Object -First 1

if (-not $mainJar) {
    throw "No application JAR found in target/. Run build first or remove -SkipBuild."
}

Copy-Item $mainJar.FullName -Destination (Join-Path $inputDir $mainJar.Name) -Force

if (Test-Path "target\libs") {
    Copy-Item "target\libs\*.jar" -Destination $inputDir -Force
}

$jpackage = Resolve-JPackagePath
Write-Host "Using jpackage: $jpackage"
$runtimeImage = Split-Path -Parent (Split-Path -Parent $jpackage)

$appImageArgs = @(
    "--name", $appName,
    "--dest", $outDir,
    "--input", $inputDir,
    "--main-jar", $mainJar.Name,
    "--main-class", $mainClass,
    "--icon", $windowsIcon,
    "--runtime-image", $runtimeImage,
    "--java-options", "--add-opens=java.base/java.lang=com.morleman.microtron",
    "--java-options", "--enable-native-access=javafx.graphics,com.morleman.microtron,jinput",
    "--java-options", "--sun-misc-unsafe-memory-access=allow"
)

Write-Host "[3/$totalSteps] Building portable app-image..."
if (Test-Path (Join-Path $outDir $appName)) {
    Remove-Item -Recurse -Force (Join-Path $outDir $appName)
}
& $jpackage --type app-image @appImageArgs
if ($LASTEXITCODE -ne 0) {
    throw "jpackage app-image failed with exit code $LASTEXITCODE"
}

# Always ship a clean bundled save file for both portable and installer outputs.
$bundledSaveFile = Join-Path (Join-Path $outDir $appName) "microtron_save.dat"
Set-Content -Path $bundledSaveFile -Value "" -NoNewline -Encoding Ascii
$bundledSaveInAppDir = Join-Path (Join-Path (Join-Path $outDir $appName) "app") "microtron_save.dat"
Set-Content -Path $bundledSaveInAppDir -Value "" -NoNewline -Encoding Ascii

Write-Host "[4/$totalSteps] Creating portable ZIP..."
if (Test-Path $portableZip) {
    Remove-Item -Force $portableZip
}
Compress-Archive -Path (Join-Path $outDir "$appName\*") -DestinationPath $portableZip -Force

if (-not $SkipInstaller) {
    Write-Host "[5/$totalSteps] Building Windows installer MSI..."

    $appImageDir = Join-Path $outDir $appName
    $installerPackagingArgs = @(
        "--name", $appName,
        "--dest", $outDir,
        "--app-image", $appImageDir,
        "--icon", $windowsIcon,
        "--win-menu",
        "--win-menu-group", $menuGroup,
        "--win-shortcut",
        "--win-per-user-install"
    )

    # Remove previous installer artifacts (including read-only files) to avoid overwrite failures.
    Get-ChildItem -Path $outDir -Filter "$appName-*.msi" -File -ErrorAction SilentlyContinue | ForEach-Object {
        $_.IsReadOnly = $false
        Remove-Item -Path $_.FullName -Force
    }

    & $jpackage --type msi @installerPackagingArgs
    if ($LASTEXITCODE -ne 0) {
        throw "jpackage MSI installer failed with exit code $LASTEXITCODE"
    }

    if ($IncludeExeInstaller) {
        Write-Host "[6/$totalSteps] Building optional Windows bootstrapper EXE..."

        Get-ChildItem -Path $outDir -Filter "$appName-*.exe" -File -ErrorAction SilentlyContinue | ForEach-Object {
            $_.IsReadOnly = $false
            Remove-Item -Path $_.FullName -Force
        }

        & $jpackage --type exe @installerPackagingArgs
        if ($LASTEXITCODE -ne 0) {
            throw "jpackage EXE installer failed with exit code $LASTEXITCODE"
        }
    }

    $installerHelperCmd = Join-Path $outDir "Install-MicroTron.cmd"
    $legacyInstallerHelperPs1 = Join-Path $outDir "Install-MicroTron.ps1"

    if (Test-Path $legacyInstallerHelperPs1) {
        Remove-Item -Path $legacyInstallerHelperPs1 -Force
    }

    $installerHelperScript = @'
Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$scriptDir = (Get-Location).Path
$msi = Get-ChildItem -Path $scriptDir -Filter "MicroTron-*.msi" -File |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1

if (-not $msi) {
    throw "No MSI installer found in $scriptDir."
}

$installArgs = "/i `"$($msi.FullName)`""
$result = Start-Process -FilePath "msiexec.exe" -ArgumentList $installArgs -Wait -PassThru
if ($result.ExitCode -ne 0) {
    throw "Installer finished with exit code $($result.ExitCode)."
}

$installedExeCandidates = @(
    (Join-Path $env:ProgramFiles "MicroTron\MicroTron.exe"),
    (Join-Path $env:LOCALAPPDATA "Programs\MicroTron\MicroTron.exe")
)
$installedExe = $installedExeCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1

if (-not $installedExe) {
    $registryEntries = Get-ChildItem @(
        "HKLM:\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall",
        "HKLM:\SOFTWARE\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall",
        "HKCU:\SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall"
    ) -ErrorAction SilentlyContinue |
        ForEach-Object { Get-ItemProperty $_.PsPath -ErrorAction SilentlyContinue } |
        Where-Object { $_.DisplayName -like "MicroTron*" -and $_.InstallLocation }

    foreach ($entry in $registryEntries) {
        $candidateExe = Join-Path $entry.InstallLocation "MicroTron.exe"
        if (Test-Path $candidateExe) {
            $installedExe = $candidateExe
            break
        }
    }
}

if ($installedExe -and (Test-Path $installedExe)) {
    $desktopShortcut = Join-Path ([Environment]::GetFolderPath("Desktop")) "MicroTron.lnk"
    $wshShell = New-Object -ComObject WScript.Shell
    $shortcut = $wshShell.CreateShortcut($desktopShortcut)
    $shortcut.TargetPath = $installedExe
    $shortcut.WorkingDirectory = Split-Path -Parent $installedExe
    $shortcut.IconLocation = "$installedExe,0"
    $shortcut.Description = "MicroTron"
    $shortcut.Save()
}

Add-Type -AssemblyName System.Windows.Forms

$form = New-Object System.Windows.Forms.Form
$form.Text = "MicroTron Installation"
$form.StartPosition = "CenterScreen"
$form.Width = 420
$form.Height = 180
$form.FormBorderStyle = "FixedDialog"
$form.MaximizeBox = $false
$form.MinimizeBox = $false
$form.TopMost = $true

$label = New-Object System.Windows.Forms.Label
$label.AutoSize = $true
$label.Left = 20
$label.Top = 20
$label.Text = "Installation abgeschlossen."

$launchCheck = New-Object System.Windows.Forms.CheckBox
$launchCheck.AutoSize = $true
$launchCheck.Left = 20
$launchCheck.Top = 55
$launchCheck.Checked = $true
$launchCheck.Text = "MicroTron jetzt starten"

$okButton = New-Object System.Windows.Forms.Button
$okButton.Text = "Fertig"
$okButton.Width = 100
$okButton.Left = 280
$okButton.Top = 90
$okButton.Add_Click({
    $form.DialogResult = [System.Windows.Forms.DialogResult]::OK
    $form.Close()
})

[void]$form.Controls.Add($label)
[void]$form.Controls.Add($launchCheck)
[void]$form.Controls.Add($okButton)
$form.AcceptButton = $okButton
[void]$form.ShowDialog()

if ($launchCheck.Checked) {
    if (Test-Path $installedExe) {
        Start-Process -FilePath $installedExe | Out-Null
    } else {
        [void][System.Windows.Forms.MessageBox]::Show(
            "MicroTron wurde installiert, aber die EXE wurde nicht gefunden:`n$installedExe",
            "Hinweis",
            [System.Windows.Forms.MessageBoxButtons]::OK,
            [System.Windows.Forms.MessageBoxIcon]::Information
        )
    }
}
'@

    $encodedInstallerHelper = [Convert]::ToBase64String([System.Text.Encoding]::Unicode.GetBytes($installerHelperScript))
    $installerHelperCmdContent = "@echo off`r`ncd /d `"%~dp0`"`r`npowershell -NoProfile -ExecutionPolicy Bypass -EncodedCommand $encodedInstallerHelper`r`n"
    Set-Content -Path $installerHelperCmd -Value $installerHelperCmdContent -Encoding Ascii
} else {
    Write-Host "[5/$totalSteps] Skipped installer build (-SkipInstaller)."
}

if (-not $KeepIntermediateFiles) {
    if (Test-Path $inputDir) {
        Remove-Item -Path $inputDir -Recurse -Force
    }
    if (Test-Path $iconFile) {
        Remove-Item -Path $iconFile -Force
    }
}

Write-Host ""
Write-Host "Build complete. Outputs in: $outDir"
Write-Host "- Portable app launcher: out\\MicroTron\\MicroTron.exe"
Write-Host "- Portable zip: out\\MicroTron-portable-win64.zip"
if (-not $SkipInstaller) {
    Write-Host "- Installer msi: out\\MicroTron-<version>.msi"
    Write-Host "- Installer helper: out\\Install-MicroTron.cmd (abschluss dialog + start checkbox)"
    if ($IncludeExeInstaller) {
        Write-Host "- Installer exe: out\\MicroTron-<version>.exe"
    }
}
