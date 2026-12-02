param(
    [string]$JavaHome,
    [string]$JavaFxHome = $env:JAVAFX_HOME,
    [switch]$Console,
    [switch]$Debug,
    [switch]$Verify,
    [switch]$Synthetic,
    [switch]$Quadratic,
    [switch]$Compare,
    [switch]$Real,
    [switch]$Gui,
    [switch]$VerifyGui,
    [string]$DataPath
)

$ErrorActionPreference = 'Stop'
$requestedModes = @(
    $Verify.IsPresent
    $Synthetic.IsPresent
    $Quadratic.IsPresent
    $Compare.IsPresent
    $Real.IsPresent
    $Gui.IsPresent
    $VerifyGui.IsPresent
    $Console.IsPresent
    $Debug.IsPresent
)

$selectedModeCount = 0
foreach ($modeIsSelected in $requestedModes) {
    if ($modeIsSelected) {
        $selectedModeCount++
    }
}

if ($selectedModeCount -gt 1) {
    throw 'Choose only one demonstration mode.'
}
if ($DataPath -and -not $Real) {
    throw '-DataPath is only supported with -Real.'
}

& (Join-Path $PSScriptRoot 'build.ps1') -JavaHome $JavaHome

if ($JavaHome) {
    $javaRuntimePath = Join-Path $JavaHome 'bin\java.exe'
} elseif ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
    $javaRuntimePath = Join-Path $env:JAVA_HOME 'bin\java.exe'
} else {
    $compilerCommand = Get-Command javac -ErrorAction Stop
    $javaRuntimePath = Join-Path (Split-Path -Parent $compilerCommand.Source) 'java.exe'
}

$javaRuntimePath = (Resolve-Path -LiteralPath $javaRuntimePath -ErrorAction Stop).Path
$programArguments = @()
$launchAdvisor = $Gui -or $selectedModeCount -eq 0

if ($Debug) {
    $programArguments = @('--gui')
} elseif ($VerifyGui) {
    $programArguments = @('--verify-gui')
} elseif ($Verify) {
    $programArguments = @('--verify')
} elseif ($Synthetic) {
    $programArguments = @('--synthetic')
} elseif ($Quadratic) {
    $programArguments = @('--quadratic')
} elseif ($Compare) {
    $programArguments = @('--compare')
} elseif ($Real) {
    $programArguments = @('--real')
    if ($DataPath) {
        $absoluteDataPath = (Resolve-Path -LiteralPath $DataPath -ErrorAction Stop).Path
        $programArguments += $absoluteDataPath
    }
}

$classOutputDirectory = Join-Path $PSScriptRoot 'build\classes'
$mainClass = 'auk.sdt202.team4.app.RetentionRadarApp'
$javaFxArguments = @()
if ($launchAdvisor) {
    if (-not $JavaFxHome) {
        throw 'Set JAVAFX_HOME to a JavaFX SDK directory, or pass -JavaFxHome. Use -Console for the terminal menu.'
    }
    $javaFxLib = Join-Path $JavaFxHome 'lib'
    if (-not (Test-Path -LiteralPath (Join-Path $javaFxLib 'javafx.controls.jar'))) {
        throw "JavaFX controls were not found in $javaFxLib. Pass the extracted SDK directory."
    }
    $javaFxLib = (Resolve-Path -LiteralPath $javaFxLib).Path
    $javaFxArguments = @('--module-path', $javaFxLib, '--add-modules', 'javafx.controls')
    $compilerPath = Join-Path (Split-Path -Parent $javaRuntimePath) 'javac.exe'
    $advisorSource = Join-Path $PSScriptRoot 'advisor-src\auk\sdt202\team4\app\AdvisorApplication.java'
    & $compilerPath @javaFxArguments --release 17 -encoding UTF-8 -cp $classOutputDirectory -d $classOutputDirectory $advisorSource
    if ($LASTEXITCODE -ne 0) {
        throw "Advisor View compilation failed (exit code $LASTEXITCODE)."
    }
    $mainClass = 'auk.sdt202.team4.app.AdvisorApplication'
}
$runtimeArguments = $javaFxArguments + @(
    '-Dfile.encoding=UTF-8'
    '-cp', $classOutputDirectory
    $mainClass
) + $programArguments

Push-Location -LiteralPath $PSScriptRoot
try {
    & $javaRuntimePath @runtimeArguments
    if ($LASTEXITCODE -ne 0) {
        throw "Program failed (exit code $LASTEXITCODE)."
    }
} finally {
    Pop-Location
}
