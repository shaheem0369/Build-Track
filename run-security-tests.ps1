# Run from the BuildTrack project root after copying the reviewed files into place.
# Native CLI tools write legitimate diagnostics to stderr; inspect exit codes explicitly.
$ErrorActionPreference = "Continue"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$security = Join-Path $root 'security-tests'
Push-Location $security
try {
  if (!(Test-Path '.\node_modules\.bin\firebase.cmd')) { npm install; if ($LASTEXITCODE -ne 0) { throw 'npm install failed' } }
  $log = Join-Path $security 'security-verification.log'
  & '.\node_modules\.bin\firebase.cmd' emulators:exec --project demo-buildtrack --only firestore,storage 'node --test rules.test.mjs' *>&1 | Tee-Object -FilePath $log
  $exitCode = $LASTEXITCODE
  if ($exitCode -ne 0) { throw "Emulator tests exited $exitCode. Read $log" }
  $text = Get-Content $log -Raw
  if ($text -match 'maximum of 1000 expressions') { throw "Firestore expression limit reached; see $log" }
  if ($text -notmatch 'fail 0') { throw "Check the test summary in $log" }
  Write-Host 'Tests exit successfully with no expression-limit warning in captured output.' -ForegroundColor Green
} finally { Pop-Location }
