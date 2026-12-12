# Smart Wallet

API de gestão de despesas em BRL, com Java 17, Spring Boot, Spring Security/JWT, MySQL, Flyway e integração REST com o Gemini. Inclui cadastro/login, despesas, metas e recomendações mensais persistidas.

## Usar pela interface, sem comandos

Com o Docker Desktop aberto, dê dois cliques em **Abrir Smart Wallet.cmd**, nesta pasta. Ele prepara a aplicação e abre **http://localhost:8080/** no navegador. Na primeira abertura após uma atualização, aguarde alguns minutos. A janela mostrará mensagens de progresso; pode fechá-la depois que o navegador abrir.

Se os contêineres já estiverem iniciados com a versão atual, basta abrir **Smart Wallet.url** ou acessar o endereço acima.

O iniciador agora distingue abertura e atualização. Se a carteira já estiver pronta e os arquivos não tiverem mudado, abre o navegador diretamente. Se estiver parada, reutiliza a imagem existente, sem reconstruir. Só aplica um novo build quando o código mudou, na primeira abertura ou quando uma atualização é solicitada. Alterações no `.env` são aplicadas sem recompilar o código. O estado local fica em `.smart-wallet-launch.json`, ignorado pelo Git e pelo Docker; não contém senhas em texto. Se o Docker Desktop estiver fechado, o iniciador tenta abri-lo e aguarda a inicialização. A primeira abertura após uma atualização ainda pode demorar.

Para forçar uma reconstrução, use **Atualizar Smart Wallet.cmd**. No uso diário, use **Iniciar Smart Wallet**, que fecha a janela auxiliar depois de abrir o navegador e mantém mensagens de falha visíveis.

Na tela, escolha **Entrar** ou **Criar conta**. O e-mail é um identificador do Smart Wallet: não há conexão com sua conta Google e a senha é própria deste sistema. Quem executou os exemplos do manual pode abrir **Já usou os exemplos no terminal?** e preencher os dados de teste para acessar os registros anteriores. Uma conta nova começa vazia; os registros de outra conta não são transferidos.

A interface oferece visão geral por mês, distribuição por categoria, criação/edição/exclusão de despesas, busca, metas com progresso e análise com três recomendações. A geração só acontece ao clicar no botão e usa a configuração Gemini já existente. Confirme o registro antes de excluí-lo. Se a sessão expirar, a tela pede login novamente, sem perder os dados salvos. A sessão é mantida apenas na aba do navegador; fechar a aba encerra o armazenamento do acesso.

### Uso no celular

A mesma interface funciona no computador e no celular. Em telas pequenas, o menu fica numa barra fixa no rodapé, as listas de despesas e receitas aparecem como cartões com valor e ações sempre visíveis, e os formulários abrem de baixo para cima. Para acessar pelo celular na mesma rede Wi-Fi, abra `http://IP-DO-COMPUTADOR:8080/` no navegador do celular. Pelo menu do navegador, **Adicionar à tela inicial** instala o Smart Wallet como um app.

### Calendário, parcelas e mensalidades

Na visão geral, os cartões de saldo/receitas abrem **Receitas**, o de despesas abre **Despesas** e o de metas abre **Metas financeiras**. O calendário compacto permite trocar o mês ou abrir as contas de um dia; as cores distinguem contas pendentes, pagas e receitas. O cartão **Conversar com IA** abre o chat diretamente. Os botões de fechar usam um X vetorial centralizado.

Os ícones do menu, cartões, metas, chat e marca usam SVGs locais com traços arredondados e um tratamento de vidro translúcido em tons neutros. Bordas iluminadas, reflexos e desfoque substituem as cores diferentes por função. A análise usa uma bússola, evitando a estrela decorativa. O efeito tem alternativa sem desfoque e respeita a preferência de movimento reduzido. As cores de valores financeiros continuam indicando entrada, saída e pendência.

O cadastro de despesa não exige mais digitar uma descrição: a categoria identifica o gasto. Descrições de registros antigos continuam aparecendo no histórico. Na lista **Despesas**, o check vazio abre a confirmação do pagamento de uma conta pendente e pede a data da saída. O check verde indica um lançamento já pago; não provoca um novo desconto. A edição dos dados da despesa mantém o lançamento como pago. Para desfazer um pagamento agendado, use o calendário.

Em **Nova receita**, escolha **Receita única já recebida** ou **Receita mensal a receber**. A mensal usa o primeiro recebimento previsto e repete o valor nos meses seguintes. Aparece na lista de receitas e no calendário; **Confirmar recebimento** credita somente na data em que o dinheiro entrou. É possível encerrar a série e desfazer recebimentos pelo calendário. Não há crédito automático de salário. A migração V4 mantém despesas e pagamentos da agenda anterior, acrescentando a natureza de receita/despesa e o vínculo do recebimento.

Em **Nova despesa**, escolha **Conta única a pagar**, **Mensalidade recorrente**, **Compra parcelada** ou **Despesa já paga**. O padrão é uma conta pendente, que não altera o saldo. Despesas anteriores à atualização continuam sendo despesas pagas; a migração V3 não modifica seus valores nem datas.

Na compra parcelada, informe o **valor total sem juros**, a quantidade de parcelas (até 600), os **juros totais em reais** e o primeiro vencimento. Não é uma taxa mensal: informe a soma dos juros da compra inteira. Exemplo: R$ 300,00 mais R$ 30,00 de juros, em três parcelas, resulta em três contas de R$ 110,00. A prévia mostra o total e os valores antes de salvar. A divisão usa centavos exatos, com eventual diferença na última parcela. O vencimento de cada mês usa o dia original ou o último dia do mês quando esse dia não existir: 31 de janeiro, 28/29 de fevereiro, 31 de março.

Na mensalidade, informe o valor de cada mês. As ocorrências continuam nos meses seguintes sem precisar cadastrar uma por uma. A renovação no calendário não representa débito automático nem integração com a cobrança da academia ou assinatura.

A aba **Calendário** tem setas de mês, seleção de mês e filtro por dia, valores pendentes/pagos e a lista dos vencimentos. **Marcar como paga** pede a data em que o dinheiro efetivamente saiu. Somente a confirmação cria uma despesa e reduz o saldo nessa data. Uma conta vencida continua pendente até você confirmar, e uma parcela pode ser paga antecipada ou atrasada. Pagamentos repetidos ou simultâneos da mesma ocorrência não geram dois débitos. **Desfazer pagamento** remove o lançamento e restaura o saldo. Despesas já pagas também aparecem no calendário, sem duplicar as parcelas.

**Encerrar mensalidade** ou **Cancelar desta parcela em diante** cancela os vencimentos ainda não pagos a partir da ocorrência escolhida. Pagamentos já feitos e vencimentos anteriores são mantidos. Para corrigir um pagamento, desfaça-o e registre novamente. A lista de despesas, o resumo e a IA continuam recebendo os gastos efetivamente pagos; contas pendentes ficam no calendário.

Endpoints autenticados: `GET /agenda?mes=AAAA-MM`, `POST /agenda`, `POST /agenda/{id}/pagar`, `POST /agenda/{id}/desfazer` e `POST /agenda/{id}/encerrar`. No cadastro: `descricao`, `categoria`, `tipo` (`UNICA`, `MENSAL`, `PARCELADA`), `valor`, `juros`, `primeiroVencimento`, `parcelas`. Use `parcelas: 1` e `juros: 0` para conta única/mensalidade. No pagamento: `vencimento` e `pagaEm`; nas outras ações: `vencimento`. A consulta de meses não grava despesas nem pagamentos.

Para receita mensal: `POST /agenda/receitas` com `descricao`, `categoria`, `valor` e `primeiroVencimento`. As ocorrências retornam `natureza: RECEITA`; usam as mesmas ações de confirmar, desfazer e encerrar, sempre protegidas pelo usuário autenticado. `pagaEm` representa a data do recebimento nesse caso. `receitaId` identifica o lançamento recebido; `transacaoId` é reservado às despesas.

### Conversar com IA

A aba **Conversar com IA** faz uma chamada real ao Gemini para cada mensagem usando a chave e o modelo já configurados no `.env`. Não usa respostas locais prontas como substituto da IA. Se o provedor falhar, a interface mostra o erro e preserva a pergunta para uma nova tentativa.

O contexto é obtido pelo servidor, sempre para o usuário autenticado: saldo atual, resumo do mês corrente e dos cinco anteriores, até vinte categorias de maior gasto no mês e até cem metas. O histórico recente da conversa também é enviado, limitado a doze mensagens. Os dados de cadastro, identificadores dos registros, senhas e chaves não são incluídos nesse contexto. As respostas são exibidas como texto simples. A conversa é mantida apenas em memória na página e é limpa ao atualizar, iniciar uma nova conversa ou sair da conta.

Esta versão é exclusivamente de consulta. A IA responde livremente sobre os dados disponíveis, pode ajudar a comparar uma compra com o saldo e orientar sobre gastos. Ela não executa alterações em metas, receitas, despesas ou saldo. Para adicionar valores às metas, use o botão existente. Esse limite aparece na interface e no contexto do modelo. Respostas da IA podem conter erros: esta consulta não é um bloqueio de compra nem substitui o cálculo exibido no painel.

Endpoint: `POST /chat/consulta`, com JWT. Corpo: `{"mensagem":"Como posso economizar?","historico":[]}`. Cada item opcional do histórico tem `papel` (`USUARIO` ou `ASSISTENTE`) e `texto`. A mensagem atual aceita até 2.000 caracteres; cada item do histórico, até 3.000. O endpoint retorna resposta, mês de referência, saldo consultado e instante da resposta. Não faz gravações financeiras. A chamada ao Gemini ocorre depois que a leitura transacional do contexto terminou.

[Referência do Gemini generateContent](https://ai.google.dev/api/generate-content).

### Adicionar valores às metas e preencher dinheiro

Cada meta tem o botão **Adicionar valor**. Ele abre um formulário com o total já guardado e a prévia do novo total. Informe apenas a quantia adicional e confirme: uma meta com R$ 3.000,00 recebe mais R$ 50,00 e passa a R$ 3.050,00, sem precisar editar o valor acumulado. A soma é feita no servidor, de maneira atômica, inclusive quando duas adições chegam juntas. Valores zero, negativos, com mais de dois centavos decimais ou acima do limite são rejeitados. Aportes apenas atualizam o progresso da meta; não são transferências bancárias nem despesas da carteira.

Todos os campos de dinheiro usam o formato brasileiro: `100,00`, `1.000,00` e `80.000,00`. Durante a digitação os milhares são agrupados, e ao sair do campo são completadas duas casas decimais. É possível colar valores como `R$ 1.234,56`. Um único ponto com uma ou duas casas, como `50.25`, também é aceito e convertido. A API recebe a representação decimal exata, sem os separadores de milhar.

### Receitas, saldo inicial e saldo disponível

O painel agora separa saldo, receitas, despesas e metas. As despesas aparecem com sinal negativo; receitas, com positivo. Em **Definir saldo inicial**, informe o dinheiro que já tinha antes do primeiro registro da carteira. Em **Receitas**, registre salário, trabalhos ou outras entradas. Não registre esse mesmo dinheiro nos dois lugares.

O saldo é calculado com precisão decimal no servidor: **saldo inicial + receitas acumuladas − despesas acumuladas**. Para o mês escolhido, o saldo de abertura já inclui os registros anteriores ao mês. O saldo disponível corresponde à abertura mais as receitas do mês, menos as despesas do mês, incluindo o último dia e excluindo o próximo mês. Para meses anteriores, o cartão mostra **Saldo ao fim do mês**. Alterar ou excluir um registro recalcula os meses afetados automaticamente. Exemplo: R$ 1.000 de saldo inicial + R$ 300 de receita − R$ 89,90 de despesa = R$ 1.210,10 disponíveis.

Se ainda não definiu saldo inicial nem registrou receitas, as despesas existentes podem resultar em saldo negativo. O sistema não inventa renda para cobri-las. Editar o saldo inicial muda a base de todo o histórico, e não somente o mês selecionado. Metas apenas acompanham o progresso e não criam débitos ou créditos; a análise Gemini continua recebendo apenas despesas.

A migração V2 adiciona receitas e saldo inicial sem apagar registros existentes; o saldo inicial de contas anteriores começa em zero. Para atualizar a versão visual e o banco, use o mesmo iniciador **Iniciar Smart Wallet** ou **Abrir Smart Wallet.cmd**. Não é necessário baixar o ZIP nem extrair outra cópia. A interface usa arquivos locais, sem fontes ou scripts de terceiros.

Não é necessário recriar nem apagar o banco para usar a interface. O iniciador preserva o `.env` e o volume do MySQL.

### Ícones de vidro

As cinco seções usam ícones SVG com preenchimento translúcido, reflexos suaves e bases com desfoque: visão geral, despesas, receitas, metas e análise. A geometria é vetorial e editável. Os arquivos são `assets/icons.svg` e `assets/glass.css`, em `src/main/resources/static`. Não há serviço externo de imagens nem dependência de uma biblioteca de ícones. Para aplicar a atualização à instância Docker, use o mesmo iniciador de sempre.

As telas preparadas para edição no Paper estão na pasta `paper`, com informações sobre o estado da importação em seu arquivo LEIA-ME. São cópias de design com dados fictícios, sem conexão com o banco.

## Publicar na nuvem (link para o celular)

O repositório traz um `render.yaml` para publicar no [Render](https://render.com) no plano gratuito, usando o `Dockerfile` (que também roda os testes no build).

1. Crie um PostgreSQL gratuito (por exemplo, Aiven for PostgreSQL, plano Free) e anote host, porta, usuário e senha. Localmente o projeto continua usando MySQL; o perfil `postgres` (`application-postgres.yml` + `db/migration-postgres`) é usado só na nuvem.
2. No Render, crie um **Blueprint** apontando para este repositório.
3. Preencha as variáveis: `SPRING_PROFILES_ACTIVE` = `postgres` (já vem no blueprint), `DB_URL` = `jdbc:postgresql://HOST:PORTA/defaultdb?sslmode=require`, `DB_USER`, `DB_PASSWORD`. `JWT_SECRET` é gerado sozinho; `GEMINI_API_KEY` é opcional (sem ela, o chat e a análise ficam indisponíveis).
4. Ao terminar o deploy, abra `https://smart-wallet-XXXX.onrender.com` no celular e use **Adicionar à tela inicial**.

No plano gratuito o serviço dorme após 15 minutos sem uso; o primeiro acesso depois disso leva cerca de 1 minuto.

## Executar com Docker

Requisitos: Docker Engine com Docker Compose.

```powershell
Copy-Item .env.example .env
# Edite .env: defina as senhas, um JWT_SECRET aleatório e sua GEMINI_API_KEY.
docker compose up --build -d
docker compose logs -f api
```

A API atende em http://localhost:8080. A inicialização executa a migração SQL automaticamente. O banco usa volume persistente e não publica porta no host. O build executa os testes antes de gerar a imagem.

Para gerar um segredo no PowerShell:

```powershell
$bytes = New-Object byte[] 48
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
[Convert]::ToBase64String($bytes)
$rng.Dispose()
```

Não versionar `.env`. Sem chave Gemini, cadastro e CRUD funcionam; a geração de análise retorna 503. `GEMINI_MODEL` é configurável: escolha um modelo disponível na sua conta com suporte a saída JSON estruturada.

## Executar sem Docker

Requisitos: JDK 17 ou superior, Maven 3.6.3+ e MySQL 8.4. Crie o banco `smart_wallet` e um usuário com permissão para criar/alterar suas tabelas. Configure as variáveis no processo; Spring Boot não carrega `.env` automaticamente fora do Compose.

```powershell
$env:DB_URL='jdbc:mysql://localhost:3306/smart_wallet'
$env:DB_USER='smartwallet'
$env:DB_PASSWORD='sua-senha'
$env:JWT_SECRET='seu-segredo-aleatorio-de-pelo-menos-32-bytes'
$env:GEMINI_API_KEY='sua-chave'
mvn verify
mvn spring-boot:run
```

## Uso completo em PowerShell

```powershell
$base = 'http://localhost:8080'
$cadastro = @{nome='Luiz'; email='luiz@example.com'; senha='UmaSenhaForte123!'} | ConvertTo-Json
$auth = Invoke-RestMethod "$base/auth/cadastro" -Method Post -ContentType 'application/json' -Body $cadastro
$headers = @{Authorization="Bearer $($auth.accessToken)"}

# Para sessões posteriores:
# $login = @{email='luiz@example.com'; senha='UmaSenhaForte123!'} | ConvertTo-Json
# $auth = Invoke-RestMethod "$base/auth/login" -Method Post -ContentType 'application/json' -Body $login
# $headers = @{Authorization="Bearer $($auth.accessToken)"}

$despesa = @{valor=89.90; data=(Get-Date -Format 'yyyy-MM-dd'); descricao='Compras no mercado'; categoria='Alimentação'} | ConvertTo-Json
$transacao = Invoke-RestMethod "$base/transacoes" -Method Post -Headers $headers -ContentType 'application/json' -Body ([Text.Encoding]::UTF8.GetBytes($despesa))
$mes = Get-Date -Format 'yyyy-MM'
Invoke-RestMethod "$base/transacoes?mes=$mes" -Headers $headers
Invoke-RestMethod "$base/analise-financeira/$mes" -Headers $headers

$meta = @{titulo='Reserva de emergência'; valorAlvo=10000; valorAtual=500; prazo='2027-12-31'} | ConvertTo-Json
Invoke-RestMethod "$base/metas" -Method Post -Headers $headers -ContentType 'application/json' -Body ([Text.Encoding]::UTF8.GetBytes($meta))
```

## Endpoints

| Método | Rota | Comportamento |
|---|---|---|
| POST | `/auth/cadastro` | Cria usuário e devolve JWT; 201 |
| POST | `/auth/login` | Autentica e devolve JWT; 200 |
| POST | `/transacoes` | Cria despesa; 201 e Location |
| GET | `/transacoes?mes=2026-11` | Lista despesas do mês |
| GET | `/transacoes/{id}` | Consulta despesa |
| PUT | `/transacoes/{id}` | Substitui despesa com todos os campos |
| DELETE | `/transacoes/{id}` | Exclui despesa; 204 |
| GET | `/resumo-financeiro?mes=2026-11` | Saldo inicial, abertura, receitas, despesas e saldo disponível |
| PUT | `/carteira/saldo-inicial` | Define a base da carteira; corpo `{"valor":1000.00}` |
| POST | `/receitas` | Cria receita com os mesmos campos de uma despesa; 201 |
| GET | `/receitas?mes=2026-11` | Lista receitas do mês |
| GET | `/receitas/{id}` | Consulta receita |
| PUT | `/receitas/{id}` | Substitui receita com todos os campos |
| DELETE | `/receitas/{id}` | Exclui receita; 204 |
| POST | `/metas` | Cria meta; 201 e Location |
| GET | `/metas` | Lista metas |
| GET | `/metas/{id}` | Consulta meta |
| PUT | `/metas/{id}` | Substitui meta com todos os campos |
| POST | `/metas/{id}/aportes` | Soma um valor positivo ao acumulado; corpo `{"valor":"50.00"}` |
| DELETE | `/metas/{id}` | Exclui meta; 204 |
| GET | `/analise-financeira/{mes}` | Analisa despesas e persiste conselho |

Exceto cadastro/login, todas as rotas exigem `Authorization: Bearer <token>`. Token HS256 com emissor validado e validade de uma hora. Senhas são armazenadas somente como hash BCrypt. Cadastro aceita senha de 12 a 72 caracteres, respeitando o limite BCrypt de 72 bytes UTF-8. E-mails são normalizados para minúsculas.

IDs de registros pertencentes a outros usuários retornam 404. As requisições nunca recebem `usuarioId`; o proprietário é obtido do JWT validado. Despesas exigem valor positivo com até duas casas decimais e data não futura. Metas aceitam valor atual zero ou superior, inclusive acima do alvo; prazos vencidos podem ser mantidos para acompanhamento.

Exemplo de resposta da análise (valores ilustrativos):

```json
{
  "id": 1,
  "mes": "2026-11",
  "total": 89.90,
  "totaisPorCategoria": {"Alimentação": 89.90},
  "conselho": {
    "resumo": "Há uma despesa registrada; ainda não é possível concluir que ela seja excessiva.",
    "mudancas": [
      {"categoria":"Alimentação","diagnostico":"Compra registrada de R$ 89,90.","acao":"Planeje as refeições antes da próxima compra."},
      {"categoria":"Alimentação","diagnostico":"Sem histórico de comparação de preços.","acao":"Compare o preço por unidade dos itens mais comprados."},
      {"categoria":"Alimentação","diagnostico":"Não há dados sobre desperdício.","acao":"Confira o estoque antes de ir ao mercado."}
    ]
  },
  "criadaEm": "2026-11-11T12:00:00Z",
  "reutilizada": false
}
```

## Como a análise funciona

O serviço busca somente as despesas do usuário no intervalo fechado no início do mês e aberto no início do próximo mês. Usa `BigDecimal` para os totais. Serializa valor, data, descrição e categoria em JSON e acrescenta totais por categoria. Nome, e-mail, senha e IDs não são enviados ao Google. Descrições podem conter informações pessoais: os dados dessas despesas são enviados a um serviço externo quando a análise é solicitada.

O prompt pede três mudanças práticas para o próximo mês, sem inventar renda ou afirmar que um gasto é excessivo sem evidências. A saída estruturada é validada antes de salvar. Textos das despesas são tratados como dados não confiáveis no prompt. O resultado é informação de planejamento, sem execução de operações bancárias.

O hash SHA-256 dos dados identifica um relatório já salvo para aquele usuário/mês. Ao alterar, criar ou excluir despesas, o próximo GET gera uma nova análise se os dados forem diferentes. Não há transação de banco aberta durante a chamada HTTP. A rota GET gera uma gravação no primeiro acesso, conforme o requisito, e responde com `Cache-Control: no-store`. Chamadas simultâneas podem gerar mais de um conselho para a mesma fotografia; não há coordenação distribuída ou cota por usuário nesta versão.

Limite de 2.000 despesas por análise. Timeout de conexão de 10s e de requisição de 60s. Sem novas tentativas automáticas, evitando cobranças repetidas inadvertidas. Respostas inválidas ou falhas externas não são salvas como conselhos válidos.

Erros: 400 para validação ou mês inválido; 401 para ausência de token/credenciais inválidas; 404 para registro inexistente ou de outro usuário; 409 para e-mail duplicado; 413 para limite da análise; 422 para mês sem despesas; 502 para falha/resposta inválida do Gemini; 503 para chave ausente ou limite temporário do provedor. Erros de negócio usam `ProblemDetail`, sem expor resposta bruta do Gemini ou segredos.

## Diagnosticar erro 502 na análise

Se `gemini-2.5-flash` retornar 404 mesmo listado na conta, execute `powershell -NoProfile -ExecutionPolicy Bypass -File .\corrigir-gemini.ps1`. O script testa `gemini-flash-latest` e, se necessário, `gemini-flash-lite-latest` com dados fictícios e o contrato JSON da API. Apenas após uma resposta válida atualiza `GEMINI_MODEL` no `.env` e recria o contêiner da API. Se ambos falharem, preserva a configuração e exibe os erros com a chave ocultada. Use `-SomenteTestar` para testar sem modificar a configuração. Os aliases devem estar presentes na listagem da sua conta. Os testes de geração usam a cota do provedor.

O 502 é uma resposta da API local ao falhar a chamada ou validação do Gemini. Não prova, sozinho, que a chave esteja errada. A API agora informa o HTTP do provedor ou diferencia conexão, JSON inválido, resposta incompleta e timeout (504). Os logs registram apenas status, modelo e tipo de falha, sem chave, despesas ou corpo bruto do Google.

Após atualizar o código, reconstrua a imagem. `docker compose up -d` sozinho pode reutilizar uma imagem antiga:

```powershell
docker compose up -d --build api
docker compose logs --tail 50 api
```

Aguarde o log `Started SmartWalletApplication`. Repita o pedido exibindo o corpo do erro no Windows PowerShell:

```powershell
try {
    $resultado = Invoke-RestMethod "$base/analise-financeira/$mes" -Headers $headers -ErrorAction Stop
    $resultado | ConvertTo-Json -Depth 8
} catch {
    if ($_.ErrorDetails.Message) {
        $_.ErrorDetails.Message
    } elseif ($_.Exception.Response) {
        $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
        try { $reader.ReadToEnd() } finally { $reader.Dispose() }
    } else {
        $_.Exception.Message
    }
}
```

O campo `detail` orientará a próxima ação. HTTP 400 do Gemini pode indicar chave ou parâmetros inválidos; 401/403 indica autenticação ou permissão; 404 aponta modelo indisponível; 429 indica cota/limites. Confira o modelo disponível no seu projeto antes de mudar `GEMINI_MODEL`. Não compartilhe `.env`, chave ou cabeçalho Authorization. [Referência de erros do Gemini](https://ai.google.dev/gemini-api/docs/generate-content/api-errors).

## Acentos no Windows PowerShell

A API declara UTF-8 explicitamente nas respostas para evitar leituras incorretas no Windows PowerShell 5.1. Após atualizar o projeto, execute `docker compose up -d --build api`, aguarde a inicialização e busque a resposta novamente. O objeto já recebido no PowerShell mantém a decodificação antiga. Para cadastrar ou editar, use `-ContentType 'application/json; charset=utf-8'` e envie o JSON como `[Text.Encoding]::UTF8.GetBytes($json)`.

Se os acentos continuarem incorretos após uma nova consulta, investigue os valores armazenados: a configuração UTF-8 não repara textos já gravados incorretamente. Não se deve converter ou substituir todas as strings automaticamente, pois isso pode danificar textos corretos.

## Executar testes

`mvn verify` executa testes integrados com H2 em modo MySQL, Flyway real e Gemini substituído por mock. Verificam autenticação, validação, CRUD, isolamento de dados, persistência, reutilização e invalidação do relatório. Não validam a disponibilidade da conta Gemini nem substituem testes de compatibilidade no MySQL real.

Testes adicionais do cliente HTTP simulam status do provedor, timeout, JSON inválido, resposta incompleta e resposta válida.

Opcionalmente, com Node.js/npm instalados, execute `npm ci` e `npm run test:ui` para verificar os fluxos da interface em DOM simulado, sem navegador nem chamadas reais ao Gemini. O Node não é necessário para usar a interface ou executar a API.

## Referências

- [Requisitos do Spring Boot 3.5](https://docs.spring.io/spring-boot/3.5/system-requirements.html)
- [Gemini generateContent](https://ai.google.dev/api/generate-content)
- [Saída estruturada do Gemini](https://ai.google.dev/gemini-api/docs/structured-output)
