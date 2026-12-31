# From a private runtime directory containing run.cjs, check.cjs, queue.cjs, worker.js and config.json.
$ErrorActionPreference = 'Stop'
$name = 'Shiju - Approved replies'
foreach ($file in 'run.cjs','check.cjs','queue.cjs','worker.js','config.json') {
    if (!(Test-Path -LiteralPath (Join-Path $PSScriptRoot $file) -PathType Leaf)) { throw "Missing $file" }
}
if (Get-ScheduledTask -TaskName $name -ErrorAction SilentlyContinue) { throw 'Task already installed' }
$node = (Get-Command node.exe).Source
$user = [Security.Principal.WindowsIdentity]::GetCurrent().Name
$launch = 'Start-Process -FilePath ''' + $node.Replace("'","''") + ''' -ArgumentList ''run.cjs run'' -NoNewWindow -Wait -PassThru'
$action = New-ScheduledTaskAction -Execute 'powershell.exe' -WorkingDirectory $PSScriptRoot -Argument ('-NoProfile -NonInteractive -WindowStyle Hidden -Command "$p = ' + $launch + '; exit $p.ExitCode"')
$repeat = New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) -RepetitionInterval (New-TimeSpan -Minutes 1)
$login = New-ScheduledTaskTrigger -AtLogOn -User $user
$principal = New-ScheduledTaskPrincipal -UserId $user -LogonType Interactive -RunLevel Limited
$settings = New-ScheduledTaskSettingsSet -MultipleInstances IgnoreNew -StartWhenAvailable -ExecutionTimeLimit (New-TimeSpan -Minutes 40)
Register-ScheduledTask -TaskName $name -Action $action -Trigger @($login,$repeat) -Settings $settings -Principal $principal | Select-Object TaskName,State
