# Smart Wallet no Paper

Os arquivos HTML desta pasta foram extraídos do HTML, CSS e JavaScript originais da interface do aplicativo. Os estilos foram convertidos para inline e os SVGs incorporados para permitir a importação como camadas editáveis no Paper. Não contêm senhas, tokens válidos nem dados da conta: os valores e textos financeiros são fictícios.

Há adaptações de compatibilidade do editor para fontes, grids, tabelas, alinhamento, cores de fundo e SVGs. Os arquivos originais de execução continuam em `src/main/resources/static`.

No Scratchpad, a visão geral e a página de despesas já foram importadas e verificadas por captura de tela. A conexão foi encerrada antes da importação das demais páginas. Os demais HTMLs estão preparados localmente, mas não devem ser descritos como já presentes no Paper.

Alterações no Paper não são sincronizadas automaticamente com o aplicativo. Elas precisam ser exportadas e aplicadas aos arquivos do projeto. O aplicativo continua usando os endpoints originais, com receitas somando e despesas descontando do saldo.
