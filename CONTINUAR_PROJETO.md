# Continuar o Smart Wallet

Este repositório preserva o projeto completo para continuar o desenvolvimento em outro computador ou ferramenta. O código-fonte da aplicação está em `src/main`; os arquivos `paper/` são referências de design, não a interface executada.

## Executar

1. Clone o repositório e instale Docker Desktop.
2. Copie `.env.example` para `.env` e configure senhas, segredo JWT e chave/modelo Gemini. As credenciais reais não são versionadas.
3. No Windows, abra `Abrir Smart Wallet.cmd`. A primeira abertura constrói a imagem e inicia MySQL e API. Depois, use esse mesmo iniciador ou `Smart Wallet.url` quando os serviços já estiverem prontos.
4. Crie uma conta na interface. Contas e lançamentos existentes só estarão disponíveis se o banco original for restaurado.

O repositório não contém o volume MySQL nem um backup dos dados financeiros. Preserve o banco e o `.env` original em local seguro separadamente. Não publique esses arquivos no GitHub.

## Estrutura e comportamento

- Java 17, Spring Boot, JWT, MySQL e migrações Flyway V1 a V4. Interface em HTML/CSS/JavaScript local, sem compilação de frontend.
- Receitas e despesas pagas compõem o saldo, calculado no servidor com valores decimais. Metas acompanham progresso; aportes em metas não movimentam o saldo.
- A agenda separa despesas futuras dos pagamentos. Parcelas e mensalidades só descontam após confirmação com a data real da saída. Receitas mensais só creditam após confirmar o recebimento.
- O calendário e o calendário compacto na visão geral mostram as ocorrências. As listas têm ações de confirmação. Pagamentos repetidos não criam débitos duplicados.
- O chat usa Gemini real e contexto restrito à conta autenticada. É somente consulta: não altera metas, despesas ou receitas. O histórico fica na memória da página.
- Tema atual: azul/grafite com ícones SVG de vidro em tons neutros. Os arquivos de estilo são carregados em camadas; preserve a ordem dos links em `index.html`.
- Interface responsiva: `assets/responsive.css` é a última camada de estilo. No celular (até 680px) o menu vira barra fixa no rodapé com rótulos curtos (`data-short` em `index.html`), as tabelas viram cartões até 950px (`labelCells` em `app.js`) e os diálogos abrem como folha inferior. O `manifest.webmanifest` permite instalar o app na tela inicial do celular.
- O iniciador detecta alterações do código e reconstrói a imagem quando necessário. `.smart-wallet-launch.json` é estado local e não deve ser versionado.

## Verificação

- `mvn verify`: última validação completa com 36 testes aprovados. Os testes usam H2 em modo MySQL e simulam Gemini.
- `npm ci` e `npm run test:ui`: fluxos da interface em DOM com API simulada.
- `README.md` documenta uso e endpoints; `VALIDACAO.md` registra a cobertura e as limitações da validação.
- Antes de publicar novas versões, confira também MySQL/Docker reais e a aparência no navegador. Os testes automatizados não substituem essa revisão visual.
