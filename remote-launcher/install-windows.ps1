# À lancer UNE fois (clic droit > Exécuter avec PowerShell) : s'auto-élève en administrateur
# puis enregistre la tâche planifiée « ClaudeLauncherLan » (démarrage à l'ouverture de session).
if (-not ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole('Administrator')) {
  Start-Process powershell.exe -Verb RunAs -ArgumentList '-NoProfile','-ExecutionPolicy','Bypass','-File',"`"$PSCommandPath`""
  exit
}
$ps1 = Join-Path $PSScriptRoot 'lan-forward.ps1'
$action = New-ScheduledTaskAction -Execute 'powershell.exe' -Argument "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$ps1`""
$decl   = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
$droits = New-ScheduledTaskPrincipal -UserId $env:USERNAME -RunLevel Highest -LogonType Interactive
$regl   = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
  -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 99 -RestartInterval (New-TimeSpan -Minutes 1) -StartWhenAvailable
Register-ScheduledTask -TaskName 'ClaudeLauncherLan' -Action $action -Trigger $decl -Principal $droits -Settings $regl -Force | Out-Null
Start-ScheduledTask -TaskName 'ClaudeLauncherLan'
Write-Host 'Tâche ClaudeLauncherLan installée et démarrée.'
Start-Sleep 3
