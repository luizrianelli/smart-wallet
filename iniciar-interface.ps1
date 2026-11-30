param([switch]$ManterJanela, [switch]$Atualizar)

$ErrorActionPreference = 'Stop'

# Docker escreve progresso em stderr mesmo quando funciona. Capturar os dois
# fluxos diretamente evita NativeCommandError no Windows PowerShell 5.1.
function Invoke-WalletProcess {
    param([string]$ExecutablePath, [string]$Arguments, [string]$LogPath, [int]$TimeoutSeconds=0)
    $start = New-Object System.Diagnostics.ProcessStartInfo
    $start.FileName = $ExecutablePath
    $start.Arguments = $Arguments
    $start.UseShellExecute = $false
    $start.CreateNoWindow = $true
    $start.RedirectStandardOutput = $true
    $start.RedirectStandardError = $true
    $start.WorkingDirectory = (Get-Location).Path
    $process = New-Object System.Diagnostics.Process
    $process.StartInfo = $start
    try {
        if (-not $process.Start()) { throw 'Nao foi possivel iniciar o Docker.' }
        $outputTask = $process.StandardOutput.ReadToEndAsync()
        $errorTask = $process.StandardError.ReadToEndAsync()
        if ($TimeoutSeconds -gt 0 -and -not $process.WaitForExit($TimeoutSeconds*1000)) {
            $process.Kill()
            $process.WaitForExit()
            [IO.File]::WriteAllText($LogPath, 'O Docker demorou para responder.', [Text.Encoding]::UTF8)
            return 124
        }
        if ($TimeoutSeconds -le 0) { $process.WaitForExit() }
        $output = $outputTask.GetAwaiter().GetResult()
        $errors = $errorTask.GetAwaiter().GetResult()
        [IO.File]::WriteAllText($LogPath, ($output + "`r`n" + $errors), [Text.Encoding]::UTF8)
        return $process.ExitCode
    } finally { $process.Dispose() }
}

function Test-WalletReady {
    try {
        $response=Invoke-WebRequest 'http://localhost:8080/' -UseBasicParsing -TimeoutSec 2 -ErrorAction Stop
        return ($response.StatusCode -eq 200 -and $response.Content -match 'Smart Wallet')
    } catch { return $false }
}

function Get-WalletSourceHash {
    param([string]$ProjectPath)
    $files=@(Get-Item -LiteralPath (Join-Path $ProjectPath 'pom.xml'),(Join-Path $ProjectPath 'Dockerfile'))
    $files+=@(Get-ChildItem -LiteralPath (Join-Path $ProjectPath 'src\main') -File -Recurse)
    $builder=New-Object Text.StringBuilder
    foreach($file in ($files | Sort-Object FullName)) {
        [void]$builder.AppendLine($file.FullName.Substring($ProjectPath.Length)+':'+(Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash)
    }
    $sha=[Security.Cryptography.SHA256]::Create()
    try { return ([BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($builder.ToString())))).Replace('-','') }
    finally { $sha.Dispose() }
}

function Get-WalletConfigHash {
    param([string]$ProjectPath)
    return (Get-FileHash -LiteralPath (Join-Path $ProjectPath '.env') -Algorithm SHA256).Hash+':'+(Get-FileHash -LiteralPath (Join-Path $ProjectPath 'compose.yml') -Algorithm SHA256).Hash
}

function Get-WalletDockerPath {
    $dockerCommand = Get-Command docker.exe -ErrorAction SilentlyContinue
    if (-not $dockerCommand) {
        $dockerPath = Join-Path $env:LOCALAPPDATA 'Programs\DockerDesktop\resources\bin\docker.exe'
        if (-not (Test-Path -LiteralPath $dockerPath)) {
            $dockerPath = Join-Path $env:ProgramFiles 'Docker\Docker\resources\bin\docker.exe'
        }
        if (-not (Test-Path -LiteralPath $dockerPath)) { throw 'Docker nao encontrado. Instale e abra o Docker Desktop antes de continuar.' }
    } else { $dockerPath = $dockerCommand.Source }
    return $dockerPath
}

function Wait-WalletDocker {
    param([string]$DockerPath,[string]$LogPath)
    if((Invoke-WalletProcess $DockerPath 'info' $LogPath 8) -eq 0){return}
    $desktopPath=Join-Path $env:LOCALAPPDATA 'Programs\DockerDesktop\Docker Desktop.exe'
    if(-not(Test-Path -LiteralPath $desktopPath)){$desktopPath=Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'}
    if(-not(Test-Path -LiteralPath $desktopPath)){throw 'Abra o Docker Desktop, aguarde Engine running e tente novamente.'}
    Write-Host 'Abrindo o Docker Desktop. Aguarde a inicializacao...'
    Start-Process -FilePath $desktopPath -WindowStyle Hidden
    for($attempt=0;$attempt -lt 20;$attempt++){
        Start-Sleep -Seconds 2
        if((Invoke-WalletProcess $DockerPath 'info' $LogPath 5) -eq 0){return}
    }
    throw 'O Docker ainda nao ficou pronto. Confira o Docker Desktop e tente abrir a carteira novamente.'
}

function Start-Wallet {
    param([string]$ProjectPath,[switch]$ForceUpdate)
    Push-Location $ProjectPath
    try {
        if(-not(Test-Path -LiteralPath '.env')){throw 'Configuracao .env ausente. Use o arquivo de configuracao do seu Smart Wallet.'}
        $statePath=Join-Path $ProjectPath '.smart-wallet-launch.json'
        $sourceHash=Get-WalletSourceHash $ProjectPath
        $configHash=Get-WalletConfigHash $ProjectPath
        $state=$null
        if(Test-Path -LiteralPath $statePath){try{$state=Get-Content -LiteralPath $statePath -Raw|ConvertFrom-Json}catch{$state=$null}}
        $needsBuild=$ForceUpdate -or -not $state -or $state.SourceHash -ne $sourceHash
        $needsConfig=-not $state -or $state.ConfigHash -ne $configHash
        if(-not $needsBuild -and -not $needsConfig -and (Test-WalletReady)){
            Start-Process 'http://localhost:8080/'
            Write-Host 'Sua carteira ja esta pronta. Abrindo o navegador.' -ForegroundColor Green
            return
        }
        Write-Host 'Smart Wallet - preparando sua carteira...' -ForegroundColor Green
        $dockerPath=Get-WalletDockerPath
        $logPath=Join-Path $env:TEMP 'smart-wallet-inicializacao.log'
        Wait-WalletDocker $dockerPath $logPath
        if(-not $needsBuild){
            $imageCode=Invoke-WalletProcess $dockerPath 'compose images -q api' $logPath 10
            if($imageCode -ne 0 -or [string]::IsNullOrWhiteSpace([IO.File]::ReadAllText($logPath))){$needsBuild=$true}
        }
        if($needsBuild){
            Write-Host 'Ha uma atualizacao para aplicar. Esta etapa pode levar alguns minutos...'
            $arguments='compose up -d --build'
        }else{
            Write-Host 'Iniciando sua carteira, sem reconstruir o sistema...'
            $arguments='compose up -d --no-build'
        }
        if((Invoke-WalletProcess $dockerPath $arguments $logPath) -ne 0){
            Get-Content -LiteralPath $logPath -Tail 15 | ForEach-Object {Write-Host $_}
            throw "Nao foi possivel iniciar a carteira. Detalhes em: $logPath"
        }
        Write-Host 'Aguardando a carteira ficar pronta...'
        $ready=$false
        for($attempt=0;$attempt -lt 45;$attempt++){
            if(Test-WalletReady){$ready=$true;break}
            Start-Sleep -Seconds 2
        }
        if(-not $ready){throw 'A carteira ainda nao ficou pronta. Confira os logs do conteiner api no Docker Desktop.'}
        $newState=@{SourceHash=$sourceHash;ConfigHash=$configHash}|ConvertTo-Json
        [IO.File]::WriteAllText($statePath,$newState,(New-Object Text.UTF8Encoding($false)))
        Start-Process 'http://localhost:8080/'
        Write-Host 'Sua carteira foi aberta no navegador.' -ForegroundColor Green
    }finally{Pop-Location}
}

$projectPath=$PSScriptRoot
if([string]::IsNullOrWhiteSpace($projectPath)){$projectPath=Split-Path -Parent $MyInvocation.MyCommand.Path}
try {
    Start-Wallet -ProjectPath $projectPath -ForceUpdate:$Atualizar
} catch {
    Write-Host ''
    Write-Host $_.Exception.Message -ForegroundColor Yellow
    if ($ManterJanela) {
        [void](Read-Host 'A janela ficara aberta. Envie uma foto da mensagem acima; pressione Enter apenas para fechar')
    }
    exit 1
}
