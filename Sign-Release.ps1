#requires -Version 7.0
# Run after :app:assembleRelease. Only the verified APK is promoted to outputs.
param(
    [Parameter(Mandatory)][ValidatePattern('^[A-Za-z0-9][A-Za-z0-9.-]*$')][string]$Version,
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$BuildTools = '36.0.0'
)
$ErrorActionPreference = 'Stop'
$identity = Join-Path $HOME '.ldac-manager-signing'
$store = Join-Path $identity 'production.p12'
$protected = Join-Path $identity 'production.dpapi'
foreach ($path in $store, $protected) {
    if (!(Test-Path -LiteralPath $path -PathType Leaf)) {
        throw 'Production signing credentials missing. Restore the keystore and account-protected password.'
    }
}
if (!$Sdk -or !$env:JAVA_HOME) { throw 'Set ANDROID_HOME and JAVA_HOME first.' }
$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
$signer = Join-Path $Sdk "build-tools/$BuildTools/lib/apksigner.jar"
$apk = Join-Path $PSScriptRoot 'app/build/outputs/apk/release/app-release-unsigned.apk'
$out = Join-Path $PSScriptRoot "build/releases/LDAC-Manager-$Version.apk"
if (!(Test-Path -LiteralPath $apk)) { throw 'Run :app:assembleRelease first.' }
if (Test-Path -LiteralPath $out) { throw 'Refusing to replace an existing release.' }
[void][IO.Directory]::CreateDirectory([IO.Path]::GetDirectoryName($out))
$temp = "$out.$([guid]::NewGuid()).tmp.apk"
# Public certificate fingerprint. Reject a substituted or debug signing identity.
$expected = 'ed5b4971e0aea8abda799ff088317ebf931e1b73b1e6fa7f5d9761d271f2e1bd'
$pass = Get-Content -LiteralPath $protected -Raw | ConvertTo-SecureString
try {
    $start = [Diagnostics.ProcessStartInfo]::new($java)
    $start.UseShellExecute = $false
    $start.CreateNoWindow = $true
    $start.RedirectStandardInput = $true
    $start.StandardInputEncoding = [Text.UTF8Encoding]::new($false)
    foreach ($item in @('-jar', $signer, 'sign', '--ks', $store, '--ks-type', 'PKCS12',
        '--ks-key-alias', 'ldac-manager', '--ks-pass', 'stdin', '--v4-signing-enabled', 'false',
        '--out', $temp, $apk)) {
        $start.ArgumentList.Add($item)
    }
    $proc = [Diagnostics.Process]::Start($start)
    try {
        $proc.StandardInput.WriteLine([Net.NetworkCredential]::new('', $pass).Password)
        $proc.StandardInput.Close()
        $proc.WaitForExit()
        if ($proc.ExitCode) { throw 'Production signing failed.' }
    } finally {
        $proc.Dispose()
    }
    $result = & $java -jar $signer verify --verbose --print-certs $temp
    if ($LASTEXITCODE -ne 0 -or $result -notcontains "Signer #1 certificate SHA-256 digest: $expected" -or
        $result -notcontains 'Number of signers: 1') {
        throw 'Invalid production APK signature or unexpected signer.'
    }
    [IO.File]::Move($temp, $out)
    $result
    Get-FileHash -LiteralPath $out -Algorithm SHA256
} finally {
    $pass.Dispose()
    if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp }
}
