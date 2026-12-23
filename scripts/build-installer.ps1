#requires -Version 7.0
# Package the exact, verified portable ZIP rather than the user's running app.
param([string]$MakeNSIS = 'makensis.exe')
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$version = (Get-Content -LiteralPath "$root\package.json" -Raw | ConvertFrom-Json).version
$base = "OpenTV-v$version-Windows-x64"
$archive = Join-Path $root "dist\$base.zip"
$installer = Join-Path $root "dist\$base-Setup.exe"
$expected = '2dd57498c89ce20f3fce38d12caf3ebcc21eb89cd65e1c3229ea473d8aae945d'
if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $expected) {
    throw "Unexpected $base.zip. Use the verified portable ZIP for v$version."
}
$compiler = (Get-Command $MakeNSIS -CommandType Application -ErrorAction Stop).Source
$stage = Join-Path "$root\dist" ('installer-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $stage | Out-Null
[IO.Compression.ZipFile]::ExtractToDirectory($archive, $stage)

# Emit both operations from the same list. Never recursively delete an install folder.
$source = Join-Path $stage $base
$files = Get-ChildItem -LiteralPath $source -File -Recurse | Sort-Object FullName
$bytes = ($files | Measure-Object -Property Length -Sum).Sum
$lines = @('!define SIZE_KIB ' + [math]::Ceiling($bytes / 1024)) + @('!macro CopyApp')
$remove = @('!macro RemoveApp')
$previous = $null
foreach ($f in $files) {
    $relative = [IO.Path]::GetRelativePath($source, $f.FullName)
    $folder = [IO.Path]::GetDirectoryName($relative)
    if ($folder -notin @('', 'locales', 'resources') -or $f.Name -notmatch '^[a-zA-Z0-9_.-]+$') {
        throw "Unexpected entry: $relative"
    }
    if ($previous -ne $folder) {
        $lines += 'SetOutPath "$INSTDIR' + $(if ($folder) { '\' + $folder }) + '"'
        $previous = $folder
    }
    $lines += 'File "${STAGE}\' + $base + '\' + $relative + '"'
    $remove += 'Delete "$INSTDIR\' + $relative + '"'
}
$lines += '!macroend'
$remove += @('RMDir "$INSTDIR\locales"', 'RMDir "$INSTDIR\resources"', '!macroend')
($lines + $remove) | Set-Content -LiteralPath "$stage\files.nsh" -Encoding utf8BOM

& $compiler /V2 /INPUTCHARSET UTF8 "/DVERSION=$version" "/DSTAGE=$stage" "/DOUTPUT=$stage\$base-Setup.exe" "$PSScriptRoot\installer.nsi"
if ($LASTEXITCODE -ne 0) { throw "NSIS failed with exit code $LASTEXITCODE" }
Copy-Item -LiteralPath "$stage\$base-Setup.exe" -Destination $installer
$hash = (Get-FileHash -LiteralPath $installer -Algorithm SHA256).Hash.ToLowerInvariant()
"$hash  $base-Setup.exe" | Set-Content -LiteralPath "$installer.sha256" -Encoding ascii
Get-Item -LiteralPath $installer | Select-Object FullName,Length
Write-Output "SHA-256 $hash"
