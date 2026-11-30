[CmdletBinding()]
param(
    [string]$DiretorioProjeto,
    [switch]$SomenteTestar
)

$ErrorActionPreference = 'Stop'
if ([string]::IsNullOrWhiteSpace($DiretorioProjeto)) {
    $DiretorioProjeto = $PSScriptRoot
    if ([string]::IsNullOrWhiteSpace($DiretorioProjeto) -and $MyInvocation.MyCommand.Path) {
        $DiretorioProjeto = Split-Path -Parent $MyInvocation.MyCommand.Path
    }
    if ([string]::IsNullOrWhiteSpace($DiretorioProjeto)) {
        $DiretorioProjeto = (Get-Location).Path
    }
}
$DiretorioProjeto = (Resolve-Path -LiteralPath $DiretorioProjeto).ProviderPath
$envPath = Join-Path $DiretorioProjeto '.env'
if (-not (Test-Path -LiteralPath $envPath -PathType Leaf)) {
    throw "Arquivo .env nao encontrado no diretorio do projeto: $DiretorioProjeto"
}
$conteudo = [IO.File]::ReadAllText($envPath)
$matchesKey = [regex]::Matches($conteudo, '(?m)^\s*GEMINI_API_KEY\s*=([^\r\n]*)')
if ($matchesKey.Count -eq 0) { throw 'GEMINI_API_KEY ausente no .env.' }
$chave = $matchesKey[$matchesKey.Count - 1].Groups[1].Value.Trim().Trim('"').Trim("'")
if ([string]::IsNullOrWhiteSpace($chave)) { throw 'GEMINI_API_KEY vazia no .env.' }

# Mesmo contrato JSON do cliente Java. Apenas dados ficticios sao enviados.
$item = @{
    type = 'OBJECT'
    properties = @{
        categoria = @{ type = 'STRING' }
        diagnostico = @{ type = 'STRING' }
        acao = @{ type = 'STRING' }
    }
    required = @('categoria', 'diagnostico', 'acao')
}
$schema = @{
    type = 'OBJECT'
    properties = @{
        resumo = @{ type = 'STRING' }
        mudancas = @{ type = 'ARRAY'; minItems = 3; maxItems = 3; items = $item }
    }
    required = @('resumo', 'mudancas')
}
$body = @{
    systemInstruction = @{ parts = @(@{ text = 'Responda em JSON com resumo e exatamente 3 mudancas contendo categoria, diagnostico e acao. Use somente os dados ficticios fornecidos.' }) }
    contents = @(@{ role = 'user'; parts = @(@{ text = '{"moeda":"BRL","despesas":[{"valor":100,"categoria":"Mercado","descricao":"Exemplo ficticio"}]}' }) })
    generationConfig = @{ responseMimeType = 'application/json'; responseSchema = $schema; temperature = 0.2 }
} | ConvertTo-Json -Depth 20

$escolhido = $null
foreach ($modelo in @('gemini-flash-latest', 'gemini-flash-lite-latest')) {
    Write-Host "Testando $modelo com dados ficticios..."
    try {
        $resposta = Invoke-RestMethod -Uri "https://generativelanguage.googleapis.com/v1beta/models/${modelo}:generateContent" `
            -Method Post -Headers @{'x-goog-api-key' = $chave} -ContentType 'application/json' `
            -Body ([Text.Encoding]::UTF8.GetBytes($body)) -TimeoutSec 65 -ErrorAction Stop
        $candidate = @($resposta.candidates)[0]
        if ($candidate.finishReason -ne 'STOP') { throw 'Resposta ausente, bloqueada ou incompleta.' }
        $texto = ($candidate.content.parts | Where-Object { -not $_.thought } | ForEach-Object { $_.text }) -join ''
        $conselho = $texto | ConvertFrom-Json
        if ([string]::IsNullOrWhiteSpace($conselho.resumo) -or @($conselho.mudancas).Count -ne 3) {
            throw 'JSON nao corresponde ao contrato da API.'
        }
        foreach ($mudanca in $conselho.mudancas) {
            foreach ($campo in @('categoria', 'diagnostico', 'acao')) {
                if ([string]::IsNullOrWhiteSpace($mudanca.$campo)) { throw 'Mudanca com campo vazio.' }
            }
        }
        $escolhido = $modelo
        Write-Host "OK: $modelo gerou o JSON esperado."
        break
    } catch {
        $falha = $_
        $detalhe = $falha.ErrorDetails.Message
        if ([string]::IsNullOrWhiteSpace($detalhe) -and $falha.Exception.Response) {
            try {
                $reader = New-Object IO.StreamReader($falha.Exception.Response.GetResponseStream())
                try { $detalhe = $reader.ReadToEnd() } finally { $reader.Dispose() }
            } catch { $detalhe = $null }
        }
        if ([string]::IsNullOrWhiteSpace($detalhe)) { $detalhe = $falha.Exception.Message }
        Write-Host ("Falha em ${modelo}: " + $detalhe.Replace($chave, '[CHAVE OCULTA]'))
    }
}

if (-not $escolhido) {
    throw 'Nenhum alias passou no teste. O .env nao foi alterado. Envie os erros acima, sem a chave.'
}
if ($SomenteTestar) { Write-Host 'Somente teste: nenhuma configuracao alterada.'; return }

# Preserva todas as outras configuracoes, inclusive as senhas existentes.
$pattern = '(?m)^[ \t]*GEMINI_MODEL[ \t]*=[^\r\n]*'
if ([regex]::IsMatch($conteudo, $pattern)) {
    $novo = [regex]::Replace($conteudo, $pattern, "GEMINI_MODEL=$escolhido")
} else {
    $novo = $conteudo.TrimEnd("`r", "`n") + "`r`nGEMINI_MODEL=$escolhido`r`n"
}
[IO.File]::WriteAllText($envPath, $novo, (New-Object Text.UTF8Encoding($false)))
Write-Host "GEMINI_MODEL atualizado para $escolhido."

$modeloAnterior = $env:GEMINI_MODEL
Push-Location $DiretorioProjeto
try {
    # Variaveis do processo prevalecem sobre .env no Compose.
    $env:GEMINI_MODEL = $escolhido
    docker compose up -d --no-deps --force-recreate api
    if ($LASTEXITCODE -ne 0) { throw 'Modelo salvo, mas o Docker falhou ao recriar a API.' }
    Write-Host 'API recriada. Aguarde Started SmartWalletApplication nos logs e repita a analise.'
} finally {
    $env:GEMINI_MODEL = $modeloAnterior
    Pop-Location
    $chave = $null
}
