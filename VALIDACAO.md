# Validação realizada

- Compilação com `release 17`, usando o JDK 21 disponível no ambiente.
- Vinte e dois testes integrados de API (incluindo oito de agenda), doze cenários do cliente Gemini e dois testes de atualização do esquema preservando dados anteriores: 36 testes aprovados.
- Chat de consulta: testado envio ao provedor, interpretação da resposta, rejeição de resposta vazia, erro de cota, autenticação, limites de entrada, contexto de saldo/metas, ausência de dados de outro usuário/cadastro e preservação da meta ao perguntar como adicionar valores. As respostas externas foram simuladas nos testes; nenhuma nova chamada paga foi feita.
- Interface do chat validada em DOM simulado: envio de mensagem e histórico recente, texto seguro sem executar HTML, referência de saldo, falha da IA com preservação da pergunta, nova tentativa, limpeza da conversa e encerramento de sessão.
- Aportes testados com soma de R$ 50,00 a R$ 3.000,00, centavos, duas adições concorrentes, isolamento por usuário, autenticação, valores inválidos, limite máximo e preservação do saldo da carteira.
- Formatação monetária verificada na interface simulada: centenas, milhares, digitação incremental com vírgula, colagem com R$, centavos, valor negativo apenas no saldo inicial e rejeição de valores inválidos ou fora do limite.
- O iniciador foi testado em oito cenários com Docker e navegador simulados: primeira abertura, abertura direta sem Docker/build, reutilização da imagem parada, mudança de configuração, alteração do código, atualização manual, imagem ausente e falha sem marcar atualização como concluída. Não foi realizado teste de desempenho do Docker real neste ambiente.
- Saldo verificado com centavos, receitas/despesas anteriores ao mês, último dia de fevereiro em ano bissexto, exclusão do primeiro dia do mês seguinte, saldo negativo, edição/exclusão de receitas e isolamento entre usuários. Receitas futuras e valores inválidos são rejeitados.
- Interface atualizada com tema azul/grafite, acentos verde/ciano, ícones SVG locais, distribuição em gráfico circular e responsividade. CSS e SVG passaram por análise de sintaxe; inspeção visual no navegador não foi possível pela indisponibilidade da conexão de prévia local.
- Os cinco ícones de navegação receberam estilo de vidro translúcido no próprio código. SVG validado como XML, IDs de gradientes únicos e CSS analisado. Os fluxos de interface em DOM simulado continuam aprovados.
- A visão geral e a página de despesas foram efetivamente importadas no Scratchpad do Paper a partir dos arquivos originais, e verificadas por capturas. A revisão identificou e corrigiu problemas de contraste, cantos, SVGs e conteúdo recortado. A conexão caiu antes de importar as outras páginas; os respectivos HTMLs estão preparados localmente.
- Teste adicional garante que a tela/arquivos sejam públicos e que metas e análise continuem protegidas por autenticação.
- Interface validada em DOM simulado com API simulada: cadastro, sessão, estados vazios, criação/edição de despesas, busca, acentos, escape de conteúdo HTML, metas/progresso, análise, falha temporária, confirmação de exclusão, exclusão e sessão expirada.
- Cenários da interface incluem saldo inicial, desconto ao criar despesa, recálculo após edição, adição/edição/exclusão de receitas e restauração do saldo ao excluir lançamentos. O resumo exibido é obtido do servidor; o navegador não é a fonte do cálculo financeiro.
- JavaScript passou pela verificação de sintaxe do Node e o iniciador pela análise de sintaxe do PowerShell.
- Iniciador também testado com Docker, resposta HTTP e abertura do navegador simulados: verifica Docker, inicia Compose, aguarda a interface estar pronta e abre o endereço correto.
- Iniciador revisado para manter a janela aberta ao terminar e capturar stdout/stderr do Docker via ProcessStartInfo, evitando que mensagens de progresso sejam tratadas como falhas pelo Windows PowerShell 5.1. O capturador foi testado com subprocessos reais emitindo em ambos os fluxos e encerrando com códigos 0 e 7. Arquivo CMD em ASCII com finais CRLF.
- A instância com H2 iniciou, mas a conexão HTTP da prévia local expirou neste ambiente. Não foi possível concluir inspeção visual no navegador. O Docker também negou acesso ao agente; a imagem existente deve ser atualizada pelo iniciador entregue.
- Teste de codificação verifica Content-Type com UTF-8 e preservação de Alimentação/Almoço na criação e consulta.
- Spring Boot e Spring Security reais, com emissão e validação de JWT.
- Flyway executou o SQL em H2 no modo MySQL, seguido de validação do esquema pelo Hibernate.
- Cobertura: cadastro/login, token inválido, valor negativo, mês inválido, e-mail duplicado, CRUD de despesas e metas, isolamento entre dois usuários, persistência e reutilização da análise, invalidação após edição e falha da IA sem salvar conselho.
- Gemini substituído por mock nos testes; nenhuma chamada paga foi feita.
- Diagnósticos HTTP 400/401/403/404/429/500, timeout, JSON inválido, resposta incompleta e resposta válida verificados com cliente HTTP simulado. Respostas de erro não expõem corpo bruto ou chave.
- MySQL real, imagens Docker e chamada real ao Gemini não foram executados neste ambiente. Dependem dos serviços e credenciais indicados no README.

## Calendário de contas

- `mvn verify`: 36 testes aprovados, incluindo oito testes de integração da agenda e dois de migração; zero falhas e zero erros.
- Parcelamento com juros totais, conservação exata dos centavos, limite de parcelas, primeiro vencimento, fim da série e dia 31 em fevereiro bissexto/meses seguintes.
- Mensalidade projetada para meses futuros sem gravações durante a consulta, encerramento e preservação de pagamentos anteriores.
- Conta pendente não altera saldo; pagamento tardio afeta a data real de saída; repetir pagamento não duplica; desfazer restitui; quatro pagamentos concorrentes geram um único lançamento.
- JWT obrigatório e isolamento de consulta, pagamento, cancelamento e reversão entre usuários. Datas futuras de pagamento, ocorrências inexistentes, valores e juros inválidos são rejeitados.
- Exclusão de lançamento pago remove o vínculo por integridade referencial e permite registrar o pagamento novamente sem referência órfã.
- Testes DOM com API simulada: navegação mensal, parcelas com juros e prévia, dados de entrada, calendário sem duplicar lançamentos pagos, confirmação/data real, desfazer, cancelamento, campos de mensalidade, conteúdo HTML seguro e sessão expirada.
- Banco H2 em modo MySQL com Flyway/Hibernate; teste de migração de banco antigo preservou os dados. Docker Desktop estava fechado: a atualização do MySQL real ocorrerá ao abrir pelo iniciador. Não houve chamada ao Gemini nesta validação.

## Ajustes da visão geral e recebimentos mensais

- Testes de interface com DOM e API simulados: quatro cartões acionáveis, foco no chat pelo atalho da visão geral, dias e troca de mês do calendário compacto, check de pagamento diretamente na lista, descrição dispensada no cadastro de despesas e X vetorial nos diálogos.
- Receita mensal agendada sem crédito antecipado, confirmação que cria receita no mês efetivo, repetição sem crédito duplicado, reversão, encerramento, isolamento entre usuários e exclusão do recebimento sem deixar referência órfã.
- Migração V3 → V4 testada com agenda/pagamento já existentes, preservando o vínculo com a despesa e definindo a natureza anterior como DESPESA. MySQL real não foi iniciado nesta validação.
- CSS dos novos componentes analisado e JavaScript validado com Node. A centralização e o layout foram verificados no código/DOM; não houve inspeção visual em navegador nesta rodada.
- Ícones revisados para vidro neutro: símbolos SVG e favicon analisados como XML, referências sem IDs duplicados, CSS com alternativa sem desfoque e movimento reduzido. Fluxos de interface existentes reexecutados com os novos símbolos.

Comandos de reprodução: `mvn verify` e `npm run test:ui` (após `npm ci`).
