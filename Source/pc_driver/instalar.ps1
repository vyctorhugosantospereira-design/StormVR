# instalar.ps1 - INSTALADOR DE UM CLIQUE do driver StormVR (Windows). Rode pelo INSTALAR.bat (duplo clique).
# Faz sozinho o que antes era manual:
#   1) acha o SteamVR (registro da Steam + todas as bibliotecas do libraryfolders.vdf, em qualquer disco);
#   2) fecha o SteamVR se estiver aberto (pergunta antes);
#   3) copia o driver, o painel WEB e o painel Python para SteamVR\drivers\stormvr (e apaga o driver antigo "keyboardtouch");
#   4) libera o firewall do Windows para o SteamVR receber o celular (precisa de administrador; se recusar, so avisa);
#   5) confere o VB-CABLE (microfone do celular no PC) e o Python (painel WEB) e diz onde baixar se faltar.
param([string]$SteamVR = "")
$ErrorActionPreference = "Stop"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
function Say($t, $c = "White") { Write-Host $t -ForegroundColor $c }

Say "=== StormVR - instalador ===" Cyan

# ---------------------------------------------------------------- 1) achar o SteamVR
function Find-SteamVR {
    $roots = @()
    foreach ($k in @("HKCU:\Software\Valve\Steam", "HKLM:\SOFTWARE\WOW6432Node\Valve\Steam", "HKLM:\SOFTWARE\Valve\Steam")) {
        try {
            $p = Get-ItemProperty -Path $k -ErrorAction Stop
            foreach ($n in @("SteamPath", "InstallPath")) { if ($p.$n) { $roots += ($p.$n -replace "/", "\") } }
        } catch {}
    }
    $roots += "C:\Program Files (x86)\Steam"
    $libs = @()
    foreach ($r in ($roots | Select-Object -Unique)) {
        $libs += $r
        $vdf = Join-Path $r "steamapps\libraryfolders.vdf"
        if (Test-Path $vdf) {
            foreach ($m in [regex]::Matches((Get-Content $vdf -Raw), '"path"\s+"([^"]+)"')) { $libs += ($m.Groups[1].Value -replace "\\\\", "\") }
        }
    }
    foreach ($l in ($libs | Select-Object -Unique)) {
        $cand = Join-Path $l "steamapps\common\SteamVR"
        if (Test-Path (Join-Path $cand "drivers")) { return $cand }
    }
    return $null
}
if (-not $SteamVR) { $SteamVR = Find-SteamVR }
if (-not $SteamVR -or -not (Test-Path (Join-Path $SteamVR "drivers"))) {
    Say "Nao achei o SteamVR. Instale o SteamVR pela Steam e rode de novo," Red
    Say "ou arraste a pasta do SteamVR para cima do INSTALAR.bat." Red
    exit 1
}
Say "SteamVR: $SteamVR" Green

# ---------------------------------------------------------------- 2) o pacote do driver existe?
$pkg = Join-Path $here "package\stormvr"
$dll = Join-Path $pkg "bin\win64\driver_stormvr.dll"
if (-not (Test-Path $dll)) {
    Say "Nao achei $dll" Red
    Say "Baixe o StormVR-Windows.zip pronto (Releases do GitHub) ou compile com o build.bat." Red
    exit 1
}

# ---------------------------------------------------------------- 3) fechar o SteamVR
$vr = Get-Process -Name "vrserver", "vrmonitor", "vrcompositor" -ErrorAction SilentlyContinue
if ($vr) {
    $ans = Read-Host "O SteamVR esta aberto. Fechar agora para instalar? (S/n)"
    if ($ans -match "^[nN]") { Say "Feche o SteamVR e rode de novo." Yellow; exit 1 }
    $vr | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep -Seconds 2
}

# ---------------------------------------------------------------- 4) copiar
$dest = Join-Path $SteamVR "drivers\stormvr"
$old = Join-Path $SteamVR "drivers\keyboardtouch"
if (Test-Path $old) { Remove-Item $old -Recurse -Force; Say "Driver antigo keyboardtouch removido (evita controles duplicados)." Yellow }
New-Item -ItemType Directory -Force -Path $dest | Out-Null
Copy-Item -Path (Join-Path $pkg "*") -Destination $dest -Recurse -Force
foreach ($sub in @("web", "painel_python")) {
    $src = Join-Path $here $sub
    if (Test-Path $src) { Copy-Item -Path $src -Destination $dest -Recurse -Force }
}
Say "Driver instalado em $dest" Green

# ---------------------------------------------------------------- 5) firewall (o celular manda UDP para o PC)
$vrserver = Join-Path $SteamVR "bin\win64\vrserver.exe"
$isAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (Test-Path $vrserver) {
    if ($isAdmin) {
        try {
            Get-NetFirewallRule -DisplayName "StormVR (SteamVR)" -ErrorAction SilentlyContinue | Remove-NetFirewallRule
            New-NetFirewallRule -DisplayName "StormVR (SteamVR)" -Direction Inbound -Program $vrserver -Protocol UDP -Action Allow -Profile Private, Domain | Out-Null
            $mic = Join-Path $dest "bin\win64\stormvr_mic.exe"
            if (Test-Path $mic) {
                Get-NetFirewallRule -DisplayName "StormVR (microfone)" -ErrorAction SilentlyContinue | Remove-NetFirewallRule
                New-NetFirewallRule -DisplayName "StormVR (microfone)" -Direction Inbound -Program $mic -Protocol UDP -Action Allow -Profile Private, Domain | Out-Null
            }
            Say "Firewall: SteamVR e microfone liberados na rede privada." Green
        } catch { Say "Nao consegui mexer no firewall: $($_.Exception.Message)" Yellow }
    } else {
        Say "Firewall: rode o INSTALAR.bat como administrador para liberar sozinho," Yellow
        Say "ou aceite o aviso do Windows na primeira vez que o SteamVR abrir (marque 'Redes privadas')." Yellow
    }
}

# ---------------------------------------------------------------- 6) extras opcionais
$cable = Get-CimInstance Win32_SoundDevice -ErrorAction SilentlyContinue | Where-Object { $_.Name -match "CABLE|VB-Audio" }
if ($cable) { Say "VB-CABLE encontrado: microfone do celular pronto (use 'CABLE Output' nos jogos/Discord)." Green }
else { Say "Microfone do celular no PC: instale o VB-CABLE (gratis) -> https://vb-audio.com/Cable/" Yellow }
$py = Get-Command py, python -ErrorAction SilentlyContinue | Select-Object -First 1
if ($py) { Say "Python encontrado: o painel WEB abre junto com o SteamVR (http://IP-DO-PC:8787)." Green }
else { Say "Painel WEB (opcional): instale o Python 3 -> https://www.python.org/downloads/ (marque 'Add to PATH')." Yellow }

Say ""
Say "Pronto! Abra o SteamVR. No celular: StormVR > 'Procurar o PC na rede'." Cyan
