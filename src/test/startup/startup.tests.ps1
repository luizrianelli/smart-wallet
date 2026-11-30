$ErrorActionPreference='Stop'
$projectRoot=(Resolve-Path (Join-Path $PSScriptRoot '../../..')).Path
$launcher=Join-Path $projectRoot 'iniciar-interface.ps1'
$parseErrors=$null;$tokens=$null
$ast=[System.Management.Automation.Language.Parser]::ParseFile($launcher,[ref]$tokens,[ref]$parseErrors)
if($parseErrors.Count){throw 'Erro de sintaxe no iniciador'}
$functions=$ast.FindAll({param($n) $n -is [System.Management.Automation.Language.FunctionDefinitionAst]},$true)
foreach($definition in $functions){. ([scriptblock]::Create($definition.Extent.Text))}
$fixture=Join-Path $projectRoot ('target/startup-test-'+[Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path (Join-Path $fixture 'src/main/resources') -Force|Out-Null
[IO.File]::WriteAllText((Join-Path $fixture 'pom.xml'),'<project/>')
[IO.File]::WriteAllText((Join-Path $fixture 'Dockerfile'),'FROM teste')
[IO.File]::WriteAllText((Join-Path $fixture 'compose.yml'),'services: {}')
[IO.File]::WriteAllText((Join-Path $fixture '.env'),'VALOR=teste')
$sourcePath=Join-Path $fixture 'src/main/resources/app.js'
[IO.File]::WriteAllText($sourcePath,'// teste')
$global:startupCommands=New-Object 'System.Collections.Generic.List[string]'
$global:startupBrowsers=0;$global:startupReady=$true;$global:startupImage=$true;$global:startupFail=$false
function Get-WalletDockerPath {return 'docker-ficticio'}
function Test-WalletReady {return $global:startupReady}
function Invoke-WalletProcess {
    param($ExecutablePath,$Arguments,$LogPath,$TimeoutSeconds=0)
    $global:startupCommands.Add($Arguments)
    if($Arguments -eq 'compose images -q api'){
        [IO.File]::WriteAllText($LogPath,$(if($global:startupImage){'imagem-de-teste'}else{''}));return 0
    }
    [IO.File]::WriteAllText($LogPath,'resultado ficticio')
    if($Arguments.StartsWith('compose up')){
        if($global:startupFail){return 1}
        $global:startupReady=$true
    }
    return 0
}
function Start-Process {
    param([Parameter(Position=0)]$FilePath,$WindowStyle)
    if($FilePath -ne 'http://localhost:8080/'){throw 'Destino inesperado'}
    $global:startupBrowsers++
}
function Assert-Startup($Condition,$Message){if(-not $Condition){throw $Message}}
Start-Wallet -ProjectPath $fixture
Assert-Startup ($global:startupCommands -contains 'compose up -d --build') 'Primeira abertura nao construiu'
Assert-Startup (Test-Path (Join-Path $fixture '.smart-wallet-launch.json')) 'Estado nao foi salvo'
'PASS: primeira abertura prepara a imagem e salva o estado'
$global:startupCommands.Clear();Start-Wallet -ProjectPath $fixture
Assert-Startup ($global:startupCommands.Count -eq 0) 'Abertura pronta acionou Docker desnecessariamente'
'PASS: carteira pronta abre direto, sem Docker ou build'
$global:startupCommands.Clear();$global:startupReady=$false;Start-Wallet -ProjectPath $fixture
Assert-Startup ($global:startupCommands -contains 'compose up -d --no-build') 'Abertura parada nao reutilizou imagem'
Assert-Startup (-not ($global:startupCommands -contains 'compose up -d --build')) 'Reconstrucao desnecessaria'
'PASS: conteiner parado reutiliza a imagem existente'
$global:startupCommands.Clear();[IO.File]::WriteAllText((Join-Path $fixture '.env'),'VALOR=novo');Start-Wallet -ProjectPath $fixture
Assert-Startup ($global:startupCommands -contains 'compose up -d --no-build') 'Configuracao alterada nao foi aplicada sem build'
'PASS: configuracao alterada e aplicada sem reconstruir codigo'
$global:startupCommands.Clear();[IO.File]::WriteAllText($sourcePath,'// atualizacao');Start-Wallet -ProjectPath $fixture
Assert-Startup ($global:startupCommands -contains 'compose up -d --build') 'Codigo novo nao provocou atualizacao'
'PASS: codigo alterado provoca uma atualizacao'
$global:startupCommands.Clear();Start-Wallet -ProjectPath $fixture -ForceUpdate
Assert-Startup ($global:startupCommands -contains 'compose up -d --build') 'Atualizacao manual nao funcionou'
'PASS: atualizacao manual preservada'
$global:startupCommands.Clear();$global:startupReady=$false;$global:startupImage=$false;Start-Wallet -ProjectPath $fixture
Assert-Startup ($global:startupCommands -contains 'compose up -d --build') 'Imagem ausente nao foi recriada'
'PASS: imagem removida e detectada e reconstruida'
$oldState=[IO.File]::ReadAllText((Join-Path $fixture '.smart-wallet-launch.json'))
[IO.File]::WriteAllText($sourcePath,'// tentativa de atualizacao');$global:startupFail=$true;$caught=$false
try{Start-Wallet -ProjectPath $fixture}catch{$caught=$true}
Assert-Startup $caught 'Falha do Docker nao foi reportada'
Assert-Startup ([IO.File]::ReadAllText((Join-Path $fixture '.smart-wallet-launch.json')) -ceq $oldState) 'Build malsucedido foi marcado como valido'
'PASS: falha nao marca atualizacao como concluida'
Assert-Startup ($global:startupBrowsers -eq 7) 'Navegador aberto em quantidade incorreta'
'Todos os cenarios do iniciador passaram; Docker e navegador foram simulados.'
