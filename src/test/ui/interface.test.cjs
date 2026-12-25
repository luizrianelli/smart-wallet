const {JSDOM}=require('jsdom');
const fs=require('node:fs');
const assert=require('node:assert/strict');
const path=require('node:path');
const root=path.resolve(__dirname,'../../main/resources/static');
const html=fs.readFileSync(path.join(root,'index.html'),'utf8');
const source=fs.readFileSync(path.join(root,'assets/app.js'),'utf8');
const flush=async()=>{for(let i=0;i<8;i++)await new Promise(r=>setImmediate(r));};
const reply=(status,data)=>({ok:status>=200&&status<300,status,json:async()=>data});
async function run(){
  const dom=new JSDOM(html,{url:'http://localhost:8081/',runScripts:'outside-only'});
  const w=dom.window,doc=w.document,$=id=>doc.getElementById(id);
  w.TextEncoder=TextEncoder;w.AbortController=AbortController;
  w.HTMLDialogElement.prototype.showModal=function(){this.open=true;};
  w.HTMLDialogElement.prototype.close=function(){this.open=false;};
  const device={matches:true,listeners:[],addEventListener(_,f){this.listeners.push(f);},set(dark){this.matches=dark;this.listeners.forEach(f=>f());}};
  w.matchMedia=q=>q.includes('color-scheme')?device:{matches:false,addEventListener(){}};
  let expenses=[],goals=[],incomes=[],agenda=[],opening=0,calls=[],expired=false,failAnalysis=false,failChat=false;
  const amount=value=>new Intl.NumberFormat('pt-BR',{style:'currency',currency:'BRL'}).format(value);
  const cash=(id,value)=>assert.equal($(id).textContent.replace(/\s/g,''),amount(value).replace(/\s/g,''));
  w.fetch=async(url,options)=>{
    calls.push({url,options});
    if(url.startsWith('/auth/'))return reply(200,{accessToken:'fake-test-token',tokenType:'Bearer',expiresIn:3600});
    assert.equal(options.headers.Authorization,'Bearer fake-test-token');
    if(expired)return reply(401,{});
    const body=options.body?JSON.parse(options.body):null;
    if(url.startsWith('/agenda')){
      if(options.method==='GET')return reply(200,agenda.filter(c=>c.vencimento.startsWith(new URL('http://localhost'+url).searchParams.get('mes'))));
      if(url==='/agenda/receitas'){
        agenda.push({agendaId:10,descricao:body.descricao,categoria:body.categoria,tipo:'MENSAL',natureza:'RECEITA',vencimento:body.primeiroVencimento,valor:Number(body.valor),parcela:1,parcelas:1,paga:false,encerrada:false});return reply(201,{id:10});
      }
      if(url==='/agenda'){
        const valor=(Number(body.valor)+Number(body.juros))/(body.tipo==='PARCELADA'?body.parcelas:1);
        agenda.push({agendaId:10,descricao:body.descricao,categoria:body.categoria,tipo:body.tipo,vencimento:body.primeiroVencimento,valor,parcela:1,parcelas:body.parcelas,paga:false,encerrada:false});return reply(201,{id:10});
      }
      const c=agenda[0];
      if(url.endsWith('/pagar')){c.paga=true;c.pagaEm=body.pagaEm;if(c.natureza==='RECEITA'){c.receitaId=11;incomes.push({id:11,descricao:c.descricao,categoria:c.categoria,valor:c.valor,data:body.pagaEm});}else{c.transacaoId=10;expenses.push({id:10,descricao:c.descricao,categoria:c.categoria,valor:c.valor,data:body.pagaEm});}}
      if(url.endsWith('/desfazer')){c.paga=false;c.pagaEm=null;c.transacaoId=null;c.receitaId=null;expenses=expenses.filter(e=>e.id!==10);incomes=incomes.filter(e=>e.id!==11);}
      if(url.endsWith('/encerrar'))agenda=[];
      return reply(204);
    }
    if(url==='/chat/consulta'){
      if(failChat)return reply(503,{detail:'Limite temporário da IA. Tente novamente.'});
      return reply(200,{resposta:'Posso explicar seus gastos usando o saldo atual. Texto literal: <b>exemplo</b>.',referencia:'2026-11',saldoConsultado:1220.1,respondidaEm:'2026-11-13T12:00:00Z'});
    }
    if(url.startsWith('/resumo-financeiro')){
      const incoming=incomes.reduce((sum,r)=>sum+Math.round(r.valor*100),0)/100;
      const outgoing=expenses.reduce((sum,r)=>sum+Math.round(r.valor*100),0)/100;
      return reply(200,{mes:'2026-11',saldoInicial:opening,saldoAbertura:opening,receitas:incoming,despesas:outgoing,saldoDisponivel:(Math.round(opening*100)+Math.round(incoming*100)-Math.round(outgoing*100))/100});
    }
    if(url==='/carteira/saldo-inicial'){opening=Number(body.valor);return reply(200,{valor:opening});}
    if(url.startsWith('/receitas')){
      if(options.method==='GET')return reply(200,incomes);
      if(options.method==='POST'){incomes.push({...body,valor:Number(body.valor),id:1});return reply(201,incomes[0]);}
      if(options.method==='PUT'){incomes[0]={...body,valor:Number(body.valor),id:1};return reply(200,incomes[0]);}
      if(options.method==='DELETE'){incomes=[];return reply(204);}
    }
    if(url.startsWith('/transacoes')){
      if(options.method==='GET')return reply(200,expenses);
      if(options.method==='POST'){expenses.push({...body,valor:Number(body.valor),id:1});return reply(201,expenses[0]);}
      if(options.method==='PUT'){expenses[0]={...body,valor:Number(body.valor),id:1};return reply(200,expenses[0]);}
      if(options.method==='DELETE'){expenses=[];return reply(204);}
    }
    if(url.startsWith('/metas')){
      if(url.endsWith('/aportes')){goals[0].valorAtual=Number(goals[0].valorAtual)+Number(body.valor);return reply(200,goals[0]);}
      if(options.method==='GET')return reply(200,goals);
      if(options.method==='POST'){goals.push({...body,valorAlvo:Number(body.valorAlvo),valorAtual:Number(body.valorAtual),id:1});return reply(201,goals[0]);}
      if(options.method==='PUT'){goals[0]={...body,valorAlvo:Number(body.valorAlvo),valorAtual:Number(body.valorAtual),id:1};return reply(200,goals[0]);}
      if(options.method==='DELETE'){goals=[];return reply(204);}
    }
    if(url.startsWith('/analise-financeira')){
      if(failAnalysis)return reply(503,{detail:'Limite temporário do Gemini.'});
      return reply(200,{mes:'2026-11',total:89.9,criadaEm:'2026-11-13T03:42:51Z',reutilizada:false,conselho:{resumo:'Análise de alimentação.',mudancas:[1,2,3].map(i=>({categoria:'Alimentação',diagnostico:'Gasto observado.',acao:'Planejar '+i}))}});
    }
    throw new Error('Unexpected endpoint '+url);
  };
  w.eval(source);
  const click=id=>$(id).click();
  const submit=async id=>{$(id).dispatchEvent(new w.Event('submit',{bubbles:true,cancelable:true}));await flush();};
  const fillMoney=(id,value)=>{$(id).value=value;$(id).dispatchEvent(new w.Event('input'));$(id).dispatchEvent(new w.Event('blur'));};
  click('register-tab');assert.equal($('auth-name').required,true);
  $('auth-name').value='Conta de teste';$('auth-email').value='ui@example.com';$('auth-password').value='SenhaFicticia123!';await submit('auth-form');
  assert.equal(calls[0].url,'/auth/cadastro');assert.equal($('wallet-screen').hidden,false);
  assert.equal($('stat-count').textContent,'0');assert.equal($('generate-analysis').disabled,true);
  console.log('PASS: cadastro, sessão, estado inicial vazio');
  cash('stat-balance',0);click('set-opening-balance');$('balance-value').value='1000';await submit('balance-form');cash('stat-balance',1000);cash('balance-opening',1000);
  console.log('PASS: saldo inicial salvo e refletido no painel');
  click('set-opening-balance');assert.equal($('balance-value').value,'1.000,00');
  fillMoney('balance-value','100');assert.equal($('balance-value').value,'100,00');
  fillMoney('balance-value','1000');assert.equal($('balance-value').value,'1.000,00');
  fillMoney('balance-value','R$ 1.234,56');assert.equal($('balance-value').value,'1.234,56');
  fillMoney('balance-value','1e3');assert.equal($('balance-value').validity.valid,false);
  fillMoney('balance-value','-1.000,50');assert.equal($('balance-value').value,'-1.000,50');
  $('balance-value').value='';$('balance-value').focus();
  for(const character of '1000,50'){const input=$('balance-value');input.value+=character;input.setSelectionRange(input.value.length,input.value.length);input.dispatchEvent(new w.Event('input'));}
  assert.equal($('balance-value').value,'1.000,50');$('balance-value').dispatchEvent(new w.Event('blur'));assert.equal($('balance-value').value,'1.000,50');
  fillMoney('balance-value','9.999.999.999.999,99');assert.equal($('balance-value').value,'9.999.999.999.999,99');assert.equal($('balance-value').validity.valid,true);
  fillMoney('balance-value','10.000.000.000.000,00');assert.equal($('balance-value').validity.valid,false);
  $('balance-dialog').querySelector('.close-dialog').click();
  console.log('PASS: centenas, milhares, centavos, colagem e saldo negativo em formato brasileiro');
  click('add-expense');assert.equal($('expense-dialog').open,true);
  $('expense-kind').value='PAGA';$('expense-kind').dispatchEvent(new w.Event('change'));
  assert.equal($('movement-description-label').hidden,false);assert.equal($('movement-description-text').textContent,'Nome (opcional)');assert.equal($('expense-description').required,false);assert.ok(doc.querySelector('.close-dialog svg use').getAttribute('href').endsWith('#close'));
  $('expense-value').value='89.90';$('expense-category').value='<img src=x onerror=alert(1)>';await submit('expense-form');
  assert.equal(expenses[0].valor,89.9);assert.equal($('stat-count').textContent,'1');assert.equal($('generate-analysis').disabled,false);
  cash('stat-balance',910.1);assert.ok($('stat-total').textContent.startsWith('− '));assert.equal($('category-chart').hidden,false);assert.equal($('chart-category-count').textContent,'1');
  assert.equal(doc.querySelector('.description-cell img'),null);assert.ok($('recent-expenses').textContent.includes('<img src=x onerror=alert(1)>'));
  doc.querySelector('[data-view="expenses"]').click();$('expense-search').value='inexistente';$('expense-search').dispatchEvent(new w.Event('input'));
  assert.ok($('all-expenses-list').textContent.includes('Nenhuma despesa encontrada'));
  $('expense-search').value='';$('expense-search').dispatchEvent(new w.Event('input'));
  assert.equal($('all-expenses-list').querySelector('.payment-check').disabled,true);$('all-expenses-list').querySelector('.row-actions button').click();$('expense-value').value='79.9';await submit('expense-form');assert.equal(expenses[0].valor,79.9);
  cash('stat-balance',920.1);
  console.log('PASS: despesa, acentos, edição, busca e proteção contra HTML de usuário');
  doc.querySelector('[data-view="income"]').click();click('add-income');assert.equal($('expense-dialog-title').textContent,'Nova receita');
  $('expense-description').value='Trabalho';$('expense-value').value='250';$('expense-category').value='Freelancer';await submit('expense-form');
  assert.equal(incomes.length,1);cash('stat-balance',1170.1);assert.ok($('income-list').textContent.includes('+ '));
  $('income-list').querySelector('button').click();$('expense-value').value='300';await submit('expense-form');cash('stat-balance',1220.1);
  console.log('PASS: receita aumenta saldo; edição recalcula o valor');
  doc.querySelector('[data-view="goals"]').click();click('add-goal');$('goal-title').value='Comprar um carro';fillMoney('goal-target','80.000,00');fillMoney('goal-current','3.000,00');await submit('goal-form');
  assert.equal(goals.length,1);assert.equal(goals[0].valorAlvo,80000);assert.equal(goals[0].valorAtual,3000);assert.equal(doc.querySelector('[role="progressbar"]').getAttribute('aria-valuenow'),'4');
  $('goal-list').querySelector('.goal-contribution').click();assert.equal($('contribution-dialog').open,true);assert.ok($('contribution-title').textContent.includes('carro'));
  const aporteCount=()=>calls.filter(c=>c.url.endsWith('/aportes')).length;
  fillMoney('contribution-value','0,00');await submit('contribution-form');assert.equal(aporteCount(),0);
  fillMoney('contribution-value','0,005');await submit('contribution-form');assert.equal(aporteCount(),0);
  fillMoney('contribution-value','50,00');assert.ok($('contribution-preview').textContent.replace(/\s/g,'').includes('3.050,00'));
  await submit('contribution-form');assert.equal(goals[0].valorAtual,3050);assert.equal(aporteCount(),1);assert.equal(JSON.parse(calls.find(c=>c.url.endsWith('/aportes')).options.body).valor,'50.00');cash('stat-balance',1220.1);
  $('goal-list').querySelector('.row-actions button').click();assert.equal($('goal-current').value,'3.050,00');assert.equal($('goal-target').value,'80.000,00');fillMoney('goal-current','3.500,25');await submit('goal-form');assert.equal(goals[0].valorAtual,3500.25);
  console.log('PASS: meta de 80 mil, aporte de 50 soma 3.050,00; valores inválidos rejeitados e edição formatada');
  click('open-analysis');click('generate-analysis');await flush();assert.equal($('analysis-result').hidden,false);assert.equal($('advice-list').children.length,3);assert.ok($('analysis-summary').textContent.includes('Análise'));
  failAnalysis=true;click('generate-analysis');await flush();assert.ok($('analysis-status').textContent.includes('Limite temporário'));assert.equal($('generate-analysis').disabled,false);
  console.log('PASS: análise no contrato HTTP simulado e recuperação após erro');
  doc.querySelector('[data-view="chat"]').click();assert.equal($('chat-view').hidden,false);assert.equal($('month').closest('label').hidden,true);
  doc.querySelector('[data-chat-prompt]').click();assert.ok($('chat-input').value.includes('economizar'));
  await submit('chat-form');assert.equal($('chat-messages').children.length,2);assert.equal($('chat-input').value,'');
  assert.ok($('chat-context').textContent.includes('1.220,10'));assert.equal($('chat-messages').querySelector('b'),null);
  const chatCalls=()=>calls.filter(c=>c.url==='/chat/consulta');assert.equal(JSON.parse(chatCalls()[0].options.body).historico.length,0);
  $('chat-input').value='<img src=x onerror=alert(1)> E minhas metas?';await submit('chat-form');
  assert.equal($('chat-messages').querySelector('img'),null);assert.equal(JSON.parse(chatCalls()[1].options.body).historico.length,2);
  failChat=true;$('chat-input').value='Mais detalhes';await submit('chat-form');assert.ok($('chat-error').textContent.includes('Limite temporário'));
  assert.equal($('chat-input').value,'Mais detalhes');assert.equal($('chat-submit').disabled,false);assert.equal($('chat-messages').children.length,4);
  failChat=false;await submit('chat-form');assert.equal($('chat-messages').children.length,6);
  click('chat-clear');assert.equal($('chat-messages').children.length,0);assert.equal($('chat-empty').hidden,false);
  console.log('PASS: chat integrado ao endpoint, histórico recente, texto seguro, nova conversa e recuperação após erro');
  doc.querySelector('[data-view="expenses"]').click();$('all-expenses-list').querySelector('.delete-button').click();assert.equal($('delete-dialog').open,true);
  $('delete-dialog').querySelector('.secondary').click();assert.equal(expenses.length,1);
  $('all-expenses-list').querySelector('.delete-button').click();await submit('delete-form');assert.equal(expenses.length,0);
  cash('stat-balance',1300);assert.equal($('category-chart').hidden,true);
  doc.querySelector('[data-view="income"]').click();$('income-list').querySelector('.delete-button').click();await submit('delete-form');assert.equal(incomes.length,0);cash('stat-balance',1000);
  doc.querySelector('[data-view="goals"]').click();$('goal-list').querySelector('.delete-button').click();await submit('delete-form');assert.equal(goals.length,0);
  console.log('PASS: confirmação, cancelamento e exclusão de registros fictícios');
  doc.querySelector('[data-view="calendar"]').click();assert.equal($('calendar-view').hidden,false);
  const initialMonth=$('month').value;click('calendar-next');await flush();assert.notEqual($('month').value,initialMonth);click('calendar-prev');await flush();assert.equal($('month').value,initialMonth);
  click('add-expense');assert.equal($('expense-kind').value,'UNICA');assert.equal($('expense-date').max,'9998-12-31');
  $('expense-kind').value='PARCELADA';$('expense-kind').dispatchEvent(new w.Event('change'));
  $('expense-description').value='<b>Compra parcelada</b>';fillMoney('expense-value','300,00');fillMoney('expense-interest','30,00');$('expense-count').value='3';$('expense-count').dispatchEvent(new w.Event('input'));$('expense-category').value='Lazer';
  assert.ok($('expense-plan-note').textContent.includes('330,00'));assert.ok($('expense-plan-note').textContent.includes('110,00'));await submit('expense-form');
  const created=JSON.parse(calls.find(c=>c.url==='/agenda'&&c.options.method==='POST').options.body);assert.equal(created.tipo,'PARCELADA');assert.equal(created.juros,'30.00');assert.equal(created.parcelas,3);
  cash('stat-balance',1000);cash('calendar-pending',110);assert.equal($('calendar-list').querySelector('b'),null);assert.ok($('calendar-list').textContent.includes('Parcela 1/3'));
  doc.querySelector('[data-view="expenses"]').click();assert.ok($('expenses-summary').textContent.includes('1 pendente'));$('all-expenses-list').querySelector('.payment-check:not(:disabled)').click();assert.equal($('calendar-payment-dialog').open,true);await submit('calendar-payment-form');cash('stat-balance',890);cash('calendar-pending',0);cash('calendar-paid',110);
  assert.equal($('calendar-list').querySelectorAll('.calendar-account').length,1);assert.ok($('calendar-list').textContent.includes('Desfazer pagamento'));
  $('calendar-list').querySelector('.secondary').click();await submit('calendar-payment-form');cash('stat-balance',1000);cash('calendar-pending',110);
  const day=doc.querySelector('.calendar-day.has-pending');day.click();assert.ok($('calendar-list-title').textContent.startsWith('Contas de'));click('calendar-all');assert.equal($('calendar-list-title').textContent,'Contas do mês');
  $('calendar-list').querySelector('.text-button').click();await submit('calendar-payment-form');assert.equal(agenda.length,0);cash('stat-balance',1000);
  click('add-expense');$('expense-kind').value='MENSAL';$('expense-kind').dispatchEvent(new w.Event('change'));assert.equal($('expense-interest').disabled,true);assert.ok($('expense-value-label').textContent.includes('mensalidade'));$('expense-dialog').querySelector('.close-dialog').click();
  console.log('PASS: calendário, navegação entre meses, parcelas com juros, prévia, pendência sem débito, pagamento, desfazer, cancelamento e mensalidade');
  assert.equal(doc.querySelectorAll('[data-summary-target]').length,4);
  doc.querySelector('[data-summary-target="goals"]').click();assert.equal($('goals-view').hidden,false);
  doc.querySelector('[data-summary-target="expenses"]').click();assert.equal($('expenses-view').hidden,false);
  doc.querySelector('[data-summary-target="income"]').click();assert.equal($('income-view').hidden,false);
  click('overview-open-chat');assert.equal($('chat-view').hidden,false);assert.equal(doc.activeElement,$('chat-input'));
  assert.equal($('mini-calendar-grid').querySelectorAll('button').length,new Date(Number($('month').value.slice(0,4)),Number($('month').value.slice(5)),0).getDate());
  $('mini-calendar-grid').querySelector('button').click();assert.equal($('calendar-view').hidden,false);assert.ok($('calendar-list-title').textContent.startsWith('Contas de'));
  const miniMonth=$('month').value;click('mini-calendar-next');await flush();assert.notEqual($('month').value,miniMonth);click('mini-calendar-prev');await flush();assert.equal($('month').value,miniMonth);
  click('add-income');assert.equal($('income-scheduling').hidden,false);assert.equal($('movement-description-label').hidden,false);$('income-kind').value='MENSAL';$('income-kind').dispatchEvent(new w.Event('change'));assert.equal($('expense-date').max,'9998-12-31');
  $('expense-description').value='Salário';fillMoney('expense-value','2.500,00');$('expense-category').value='Salário';await submit('expense-form');cash('stat-balance',1000);assert.equal(agenda[0].natureza,'RECEITA');
  assert.equal(JSON.parse(calls.find(c=>c.url==='/agenda/receitas').options.body).valor,'2500.00');assert.ok($('mini-calendar-grid').querySelector('.mini-dots .income'));
  doc.querySelector('[data-view="income"]').click();assert.ok($('income-summary').textContent.includes('1 a receber'));$('income-list').querySelector('button').click();assert.ok($('calendar-payment-title').textContent.includes('recebimento'));await submit('calendar-payment-form');cash('stat-balance',3500);assert.equal($('calendar-list').querySelectorAll('.calendar-account').length,1);
  console.log('PASS: atalhos dos cartões, acesso à IA, minicalendário com meses/dias, check na lista de despesas, receita mensal e confirmação de recebimento sem crédito antecipado');
  const theme=()=>doc.documentElement.getAttribute('data-theme'),themeSwitch=doc.querySelector('.theme-toggle');
  assert.equal(theme(),'dark');device.set(false);assert.equal(theme(),'light');device.set(true);assert.equal(theme(),'dark');
  themeSwitch.click();assert.equal(theme(),'light');device.set(false);device.set(true);assert.equal(theme(),'light');assert.equal(w.localStorage.getItem('smart-wallet:tema'),'light');
  themeSwitch.click();assert.equal(theme(),'dark');device.set(false);assert.equal(theme(),'dark');assert.equal(themeSwitch.getAttribute('aria-checked'),'true');
  console.log('PASS: tema segue o aparelho até a pessoa escolher; depois a escolha prevalece');
  expired=true;click('retry-data');await flush();assert.equal($('auth-screen').hidden,false);assert.equal($('wallet-screen').hidden,true);assert.equal(w.sessionStorage.getItem('smart-wallet-session'),null);
  assert.ok($('auth-error').textContent.includes('Sua sessão terminou'));
  assert.equal($('chat-messages').children.length,0);
  console.log('PASS: sessão expirada volta ao login sem erro silencioso');
  dom.window.close();
}
run().catch(e=>{console.error(e);process.exitCode=1;});
