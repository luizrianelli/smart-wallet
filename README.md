<div align="center">

# Smart Wallet

**Controle financeiro pessoal com inteligência artificial, no computador e no celular.**

[**Abrir o Smart Wallet**](https://smart-wallet-coj6.onrender.com) · crie uma conta grátis e teste na hora

![Visão geral](docs/screenshots/desktop-overview.png)

</div>

## O que é

O Smart Wallet é um app web para organizar o dinheiro do dia a dia: você registra despesas, receitas e contas a pagar, acompanha o saldo do mês e define metas. Uma IA (Google Gemini) conversa sobre os seus números e sugere três mudanças práticas para o mês seguinte.

Funciona no navegador do computador e do celular e pode ser instalado na tela inicial como um app.

## Funcionalidades

- **Visão geral do mês**: saldo disponível, receitas, despesas, gráfico por categoria e metas em andamento.
- **Despesas e receitas**: cadastro rápido com categorias sugeridas (as mais usadas aparecem primeiro), busca e confirmação de pagamento.
- **Contas a pagar**: conta única, mensalidade recorrente ou compra parcelada com juros, todas no calendário.
- **Várias moedas**: a conta pode ser em real, euro ou dólar, e cada lançamento pode ser feito em outra moeda, com conversão automática pela cotação do dia.
- **Metas financeiras**: objetivo, prazo, aportes e barra de progresso.
- **Conversar com IA**: perguntas como "quanto gastei com Uber este mês?" ou "cabe um celular de R$ 2.000 no meu saldo?".
- **Análise inteligente**: a IA lê as despesas do mês e devolve três ações, seguindo a regra dos 3 Cs (Caixa, Custo, Crescimento).
- **Bot do Telegram**: mande "gastei 30 no cinema" e o lançamento entra na carteira.
- **Modo escuro**: segue o padrão do aparelho e pode ser trocado por um interruptor.

## No celular

![Celular](docs/screenshots/mobile.png)

## Mais telas

| Modo escuro | Despesas |
|---|---|
| ![Modo escuro](docs/screenshots/desktop-dark-overview.png) | ![Despesas](docs/screenshots/desktop-expenses.png) |
| **Calendário de contas** | **Metas financeiras** |
| ![Calendário](docs/screenshots/desktop-calendar.png) | ![Metas](docs/screenshots/desktop-goals.png) |
| **Análise inteligente** | **Entrada** |
| ![Análise](docs/screenshots/desktop-analysis.png) | ![Login](docs/screenshots/login.png) |

## Segurança e privacidade

- Senhas guardadas apenas como hash BCrypt e exigência de senha forte.
- Sessão com token JWT de curta duração; trocar a senha ou usar "sair de todos os aparelhos" derruba as sessões antigas.
- Cada pessoa só enxerga e altera os próprios dados.
- Limite de tentativas de login e bloqueio temporário da conta após erros seguidos.
- Cabeçalhos de proteção (CSP, HSTS e outros) e conexão sempre por HTTPS.
- A pessoa pode excluir a conta e todos os dados a qualquer momento.
- Para a IA vão apenas valores, datas, categorias e descrições; nome e e-mail não são enviados.

## Tecnologias

| Camada | Tecnologias |
|---|---|
| Backend | Java 17, Spring Boot 3, Spring Security (JWT), Spring Data JPA, Bean Validation |
| Banco de dados | PostgreSQL em produção, MySQL no Docker local, Flyway (migrações) |
| Frontend | HTML, CSS e JavaScript puros, responsivo, PWA |
| IA | Google Gemini (chat, análise e leitura de mensagens do Telegram) |
| Integrações | Telegram Bot API (webhook), cotações do Banco Central Europeu |
| Infraestrutura | Docker, Render, Aiven, GitHub Actions (testes automáticos a cada envio) |

## Arquitetura

Backend em camadas (controllers REST, serviços e repositórios Spring Data) com o domínio orientado a objetos:

- `Lancamento` é a superclasse abstrata de `Transacao` (despesa) e `Receita`; a conversão de moeda e a limpeza dos dados ficam num só lugar.
- As entidades têm campos privados e só mudam por métodos com intenção clara, como `Usuario.trocarSenha()`, `Usuario.encerrarSessoes()` e `DespesaAgendada.encerrar()`.
- As regras do calendário (em que mês cai cada parcela, vencimento e valor, com os centavos da divisão na última parcela) ficam em `DespesaAgendada`, e o pagamento de uma ocorrência gera o `Lancamento` certo por polimorfismo.
- O cliente do Gemini tem prazo por modelo e troca automática quando um modelo está lento ou sobrecarregado.

## Rodar localmente

Requisitos: Docker com Docker Compose.

```bash
cp .env.example .env   # defina senhas, um JWT_SECRET aleatório e, se quiser a IA, a GEMINI_API_KEY
docker compose up --build -d
```

Abra http://localhost:8080. Sem chave do Gemini, tudo funciona menos o chat e a análise.

## Testes

```bash
mvn verify                 # testes de integração da API (H2 + Flyway, Gemini simulado)
npm ci && npm run test:ui  # fluxos da interface em DOM simulado
```

Os testes rodam no GitHub Actions a cada envio.

## Autor

**Luiz Fernando Rianelli**, desenvolvedor Java backend · [GitHub](https://github.com/luizrianelli)
