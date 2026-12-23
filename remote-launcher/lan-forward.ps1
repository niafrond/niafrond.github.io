# Tâche planifiée Windows (ouverture de session, droits admin) : rend le service du launcher
# joignable depuis le réseau local. WSL2 est en NAT : on redirige le port Windows vers l'IP WSL
# (qui change à chaque redémarrage de WSL) et on ouvre le pare-feu pour le sous-réseau local.
$port   = 8765
$distro = 'Ubuntu-22.04'
$regle  = 'Claude launcher (TCP 8765)'
$script = '/mnt/c/Users/Niafrond/dev/niafrond.github.io/remote-launcher/session.sh'

if (-not (Get-NetFirewallRule -DisplayName $regle -ErrorAction SilentlyContinue)) {
  New-NetFirewallRule -DisplayName $regle -Direction Inbound -Protocol TCP -LocalPort $port `
    -Action Allow -RemoteAddress LocalSubnet -Profile Any | Out-Null
}

# Garde la distribution WSL allumée.
Start-Process wsl.exe -WindowStyle Hidden -ArgumentList '-d', $distro, '--', 'sleep', 'infinity'

$dernier = ''
while ($true) {
  $ip = ((& wsl.exe -d $distro -- bash -lc "hostname -I" 2>$null) -join ' ').Trim().Split(' ')[0]
  if ($ip -match '^\d+\.\d+\.\d+\.\d+$') {
    if ($ip -ne $dernier) {
      netsh interface portproxy delete v4tov4 listenport=$port listenaddress=0.0.0.0 2>$null | Out-Null
      netsh interface portproxy add v4tov4 listenport=$port listenaddress=0.0.0.0 connectport=$port connectaddress=$ip | Out-Null
      $dernier = $ip
    }
    # Relance le service web s'il est tombé (sans effet s'il tourne déjà).
    & wsl.exe -d $distro -- bash -lc "bash $script service" 2>$null | Out-Null
  }
  Start-Sleep -Seconds 30
}
