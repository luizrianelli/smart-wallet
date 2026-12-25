const $ = id => document.getElementById(id);
const CURRENCY_SYMBOLS={BRL:'R$',EUR:'€',USD:'US$'};
let currency='BRL';
const money = value => new Intl.NumberFormat('pt-BR', { style: 'currency', currency }).format(Number(value) || 0);
const currencySymbol = () => CURRENCY_SYMBOLS[currency]||'R$';
function setAccountCurrency(code){
  if(!CURRENCY_SYMBOLS[code])code='BRL';currency=code;
  document.querySelectorAll('.currency-symbol').forEach(e=>e.textContent=currencySymbol());
  if(document.getElementById('currency-select'))document.getElementById('currency-select').value=code;
  try{localStorage.setItem('smart-wallet:moeda',code);}catch{}
}
try{const c=localStorage.getItem('smart-wallet:moeda');if(c&&CURRENCY_SYMBOLS[c])currency=c;}catch{}
const decimalDisplay = new Intl.NumberFormat('pt-BR',{minimumFractionDigits:2,maximumFractionDigits:2});
function currencyParts(value) {
  // Aceita "1000", "1.000", "1,000", "1.000,50", "1,000.50", "40000", "R$ 1.234,56", "€ 20", "US$ 9.99"...
  let raw=value.trim().replace(/^(R\$|US\$|\$|€|EUR|USD|BRL)\s*/i,'').replace(/\s/g,'');
  if(!raw)return null;
  let negative=false;if(raw.startsWith('-')){negative=true;raw=raw.slice(1);}else if(raw.startsWith('+'))raw=raw.slice(1);
  if(!/^[\d.,]+$/.test(raw))throw new Error('Use apenas números. Exemplo: 1.500,00');
  let integer=raw,fraction='',hasDecimal=false;
  const last=Math.max(raw.lastIndexOf(','),raw.lastIndexOf('.'));
  if(last>=0){
    const after=raw.slice(last+1),before=raw.slice(0,last);
    const grouped=/^\d{1,3}([.,]\d{3})+$/.test(raw)&&!/^0/.test(raw)&&new Set(raw.replace(/\d/g,'')).size===1;
    if(grouped){integer=raw.replace(/[.,]/g,'');}
    else if(after.length<=2){
      if(/[.,]/.test(before)&&!/^\d{1,3}([.,]\d{3})*$/.test(before))throw new Error('Confira os milhares. Exemplo: 1.000,00');
      integer=before.replace(/[.,]/g,'');fraction=after;hasDecimal=true;
    }else{
      if(/^0*$/.test(before.replace(/[.,]/g,'')))throw new Error('Use no máximo dois números depois da vírgula.');
      integer=raw.replace(/[.,]/g,'');
    }
  }
  integer=integer.replace(/^0+(?=\d)/,'')||'0';
  if(integer.length>13)throw new Error('O valor ultrapassa o limite permitido.');
  const cents=BigInt(integer+fraction.padEnd(2,'0'))*(negative?-1n:1n);
  return {integer,fraction,hasDecimal,negative,cents,decimal:(negative&&cents!==0n?'-':'')+integer+'.'+fraction.padEnd(2,'0')};
}
function setCurrency(id,value) { const input=$(id);input.value=value===undefined||value===null||value===''?'':decimalDisplay.format(Number(value));input.setCustomValidity(''); }
function formatCurrency(input,pad=false) {
  const raw=input.value,position=input.selectionStart,atEnd=position===raw.length;
  try {
    const parts=currencyParts(raw);input.setCustomValidity('');if(!parts)return;
    if(parts.negative&&input.dataset.allowNegative!=='true')throw new Error('Informe um valor maior ou igual a zero.');
    const number=parts.integer.replace(/\B(?=(\d{3})+(?!\d))/g,'.');
    input.value=(parts.negative?'-':'')+number+((pad||parts.hasDecimal)?','+(pad?parts.fraction.padEnd(2,'0'):parts.fraction):'');
    if(!pad&&document.activeElement===input){
      if(atEnd)input.setSelectionRange(input.value.length,input.value.length);
      else{let digits=(raw.slice(0,position).match(/\d/g)||[]).length,index=0;while(index<input.value.length&&digits>0){if(/\d/.test(input.value[index]))digits--;index++;}if(raw.slice(0,position).endsWith(',')&&input.value[index]===',')index++;input.setSelectionRange(index,index);}
    }
  } catch(error){input.setCustomValidity(error.message);}
}
function validateCurrencyForm(form) {
  for(const input of form.querySelectorAll('[data-money]')){
    if(input.disabled)continue;
    try {const parts=currencyParts(input.value);input.setCustomValidity('');if(!parts)continue;
      if(parts.negative&&input.dataset.allowNegative!=='true')throw new Error('Informe um valor maior ou igual a zero.');
      if(input.dataset.minCents&&parts.cents<BigInt(input.dataset.minCents))throw new Error(input.dataset.minCents==='1'?`Informe um valor de pelo menos ${currencySymbol()} 0,01.`:'O valor não pode ser negativo.');
    }catch(error){input.setCustomValidity(error.message);}
  }
  return form.reportValidity();
}
function readCurrency(id) { return currencyParts($(id).value).decimal; }
document.querySelectorAll('[data-money]').forEach(input=>{
  input.addEventListener('input',()=>formatCurrency(input));input.addEventListener('blur',()=>formatCurrency(input,true));
  input.addEventListener('focus',()=>{if(input.value==='0,00')input.select();});if(input.value)formatCurrency(input,true);
});
const dateLabel = value => new Intl.DateTimeFormat('pt-BR').format(new Date(`${value}T12:00:00`));
const today = () => { const d = new Date(); return `${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')}`; };
let session;
try { session = JSON.parse(sessionStorage.getItem('smart-wallet-session') || 'null'); } catch { session = null; }
let authMode = 'login', view = 'overview', expenses = [], goals = [], incomes = [], summary = null, pendingDelete = null, movementType='expense', contributionGoal=null;
let loadVersion = 0, analysisVersion = 0, loaded = false, toastTimer;
let chatHistory=[],chatBusy=false,chatSequence=0;
const pageInfo = {
  overview: ['SEU DINHEIRO EM PERSPECTIVA','Visão geral','Um passo de cada vez, na direção dos seus planos.'],
  calendar: ['SEUS COMPROMISSOS EM DIA','Calendário de contas','Parcelas e mensalidades, mês a mês. Você controla quando o dinheiro sai.'],
  expenses: ['UM REGISTRO DE CADA VEZ','Suas despesas','Anote, acompanhe e entenda seus hábitos.'],
  income: ['MAIS CLAREZA SOBRE SUAS ENTRADAS','Suas receitas','O dinheiro que entra também faz parte dos seus planos.'],
  goals: ['ESPAÇO PARA SEUS PLANOS','Metas financeiras','Transforme seus próximos sonhos em objetivos concretos.'],
  chat: ['UMA CONVERSA SOBRE SUA CARTEIRA','Conversar com IA','Pergunte sobre seus gastos, seu saldo e seus próximos passos.'],
  analysis: ['INTELIGÊNCIA PARA O PRÓXIMO PASSO','Análise inteligente','Um olhar para hoje. Um plano para o próximo mês.']
};

function text(tag, value, className) { const el = document.createElement(tag); el.textContent = value; if(className) el.className = className; return el; }
function icon(name) { const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');svg.setAttribute('class','icon');svg.setAttribute('aria-hidden','true');const use=document.createElementNS('http://www.w3.org/2000/svg','use');use.setAttribute('href',`/assets/icons.svg?v=4#${name}`);svg.append(use);return svg; }
document.querySelectorAll('[data-icon]').forEach(el=>el.replaceChildren(icon(el.dataset.icon)));
document.querySelectorAll('[data-view]').forEach(el=>el.querySelector('span').replaceChildren(icon(({overview:'nav-overview',calendar:'nav-calendar',expenses:'nav-expense',income:'nav-income',goals:'nav-route',analysis:'nav-brain',chat:'nav-chat'})[el.dataset.view])));
$('logout').replaceChildren(icon('logout'));
document.querySelectorAll('.close-dialog:not(.secondary)').forEach(b=>b.replaceChildren(icon('close')));
document.querySelectorAll('[data-summary-target]').forEach(b=>b.addEventListener('click',()=>setView(b.dataset.summaryTarget)));
$('overview-open-chat').addEventListener('click',()=>{setView('chat');$('chat-input').focus();});
$('mini-calendar-open').addEventListener('click',()=>setView('calendar'));
document.querySelector('.insight-icon').replaceChildren(icon('sparkles'));
document.querySelector('.chat-emblem').replaceChildren(icon('chat'));
function showMessage(id, message) { const el=$(id); el.textContent=message; el.hidden=!message; }
function toast(message) { clearTimeout(toastTimer); showMessage('toast',message); toastTimer=setTimeout(()=>$('toast').hidden=true,6500); }
function busy(form, active, label) { const button=form.querySelector('[type="submit"]'); if(active) button.dataset.label=button.textContent; button.disabled=active; button.textContent=active?label:(button.dataset.label || button.textContent); }
function sessionSave(value) { session=value; try { if(value) sessionStorage.setItem('smart-wallet-session',JSON.stringify(value)); else sessionStorage.removeItem('smart-wallet-session'); } catch { /* Sessão em memória se armazenamento indisponível. */ } }
function signOut(message) {
  document.body.classList.remove('menu-open');$('menu-backdrop').hidden=true;
  sessionSave(null); ++loadVersion; ++analysisVersion; expenses=[]; goals=[]; incomes=[]; summary=null; calendarRows=[];calendarDay=null;paymentSelection=null;renderCalendar(); contributionGoal=null; loaded=false;
  document.querySelectorAll('dialog[open]').forEach(dialog=>dialog.close());
  $('wallet-screen').hidden=true; $('auth-screen').hidden=false; $('auth-password').value='';
  $('analysis-result').hidden=true; $('loading').hidden=true;
  resetChat();
  if(message) showMessage('auth-error',message);
}
class StaleRequest extends Error {}
async function api(path, {method='GET',body,publicRequest=false}={}) {
  const token=session?.accessToken;
  const controller=new AbortController(); const timer=setTimeout(()=>controller.abort(),90000);
  let response;
  try {
    response=await fetch(path,{method,headers:{'Accept':'application/json',...(body?{'Content-Type':'application/json; charset=UTF-8'}:{}),...(!publicRequest&&token?{'Authorization':`Bearer ${token}`}:{})},body:body?JSON.stringify(body):undefined,signal:controller.signal,cache:'no-store'});
  } catch(e) {
    if(!publicRequest&&token!==session?.accessToken) throw new StaleRequest();
    throw new Error(e.name==='AbortError'?'A resposta demorou mais que o esperado. Tente novamente em instantes.':'Não foi possível conectar à sua carteira. Confira sua internet e tente novamente em instantes.');
  } finally { clearTimeout(timer); }
  if(!publicRequest&&token!==session?.accessToken) throw new StaleRequest();
  let data=null; if(response.status!==204) { try { data=await response.json(); } catch { /* Erros sem JSON também recebem mensagem legível. */ } }
  if(!response.ok) {
    if(response.status===401&&!publicRequest) { signOut('Sua sessão terminou. Entre novamente para continuar; seus registros estão salvos.'); throw new StaleRequest(); }
    if(response.status===401) throw new Error('E-mail ou senha não conferem. Use os dados cadastrados no Smart Wallet.');
    const details=Array.isArray(data?.erros)?` ${data.erros.join(' · ')}`:'';
    throw new Error((data?.detail || `Não foi possível concluir esta ação (HTTP ${response.status}).`)+details);
  }
  return data;
}

function setAuthMode(mode) {
  authMode=mode; const register=mode==='register';
  $('login-tab').setAttribute('aria-selected',String(!register)); $('register-tab').setAttribute('aria-selected',String(register));
  $('name-field').hidden=!register; $('auth-name').required=register; $('auth-password').minLength=1;
  $('auth-password').autocomplete=register?'new-password':'current-password'; $('password-hint').hidden=!register;
  $('auth-title').textContent=register?'Seu próximo passo começa aqui.':'Bom ter você por aqui.';
  $('auth-description').textContent=register?'Crie sua carteira e organize tudo em um só lugar.':'Entre para acompanhar seus próximos passos.';
  $('auth-submit').textContent=register?'Criar minha carteira':'Entrar na minha carteira';
  showMessage('auth-error','');
}
const PASSWORD_RULE='A senha precisa ter pelo menos 8 caracteres, com letra maiúscula, letra minúscula, número e símbolo (ex.: ! @ # $ %).';
function passwordChecks(v){return {len:[...v].length>=8,upper:/\p{Lu}/u.test(v),lower:/\p{Ll}/u.test(v),digit:/\d/.test(v),symbol:/[^\p{L}\p{N}\s]/u.test(v)};}
function strongPassword(v){return Object.values(passwordChecks(v)).every(Boolean)&&new TextEncoder().encode(v).length<=72;}
function renderRules(list,v){const c=passwordChecks(v);list.querySelectorAll('li').forEach(li=>li.classList.toggle('ok',c[li.dataset.rule]));}
$('auth-password').addEventListener('input',()=>renderRules($('register-rules'),$('auth-password').value));
$('password-new').addEventListener('input',()=>renderRules($('change-rules'),$('password-new').value));
$('login-tab').addEventListener('click',()=>setAuthMode('login'));
$('register-tab').addEventListener('click',()=>setAuthMode('register'));
document.querySelector('.auth-tabs').addEventListener('keydown',e=>{ if(['ArrowLeft','ArrowRight'].includes(e.key)){e.preventDefault();setAuthMode(authMode==='login'?'register':'login');$(authMode==='login'?'login-tab':'register-tab').focus();} });
$('toggle-password').addEventListener('click',()=>{const show=$('auth-password').type==='password';$('auth-password').type=show?'text':'password';$('toggle-password').textContent=show?'Ocultar':'Mostrar';$('toggle-password').setAttribute('aria-label',show?'Ocultar senha':'Mostrar senha');});
$('auth-form').addEventListener('submit',async e=>{
  e.preventDefault(); showMessage('auth-error',''); const register=authMode==='register';
  if(register&&!strongPassword($('auth-password').value)){showMessage('auth-error',PASSWORD_RULE);$('auth-password').focus();return;}
  const email=$('auth-email').value.trim(); const body={email,senha:$('auth-password').value}; if(register) body.nome=$('auth-name').value.trim();
  busy(e.target,true,register?'Criando sua carteira…':'Entrando…');
  try { const result=await api(register?'/auth/cadastro':'/auth/login',{method:'POST',body,publicRequest:true}); sessionSave({...result,email,nome:register?body.nome:email.split('@')[0],expiresAt:Date.now()+result.expiresIn*1000}); $('auth-password').value=''; enterWallet(); }
  catch(err){showMessage('auth-error',err.message);} finally{busy(e.target,false);}
});

function enterWallet() {
  $('auth-screen').hidden=true; $('wallet-screen').hidden=false;
  $('account-name').textContent=session.nome||'Minha conta'; $('account-email').textContent=session.email||'';
  $('account-avatar').textContent=(session.nome||session.email||'V').charAt(0).toUpperCase();
  $('month').value=today().slice(0,7); $('expense-search').value=''; $('data-error').hidden=true;
  resetAnalysis(); resetChat(); setView('overview'); loadData();
}
$('logout').addEventListener('click',()=>signOut());
const menuToggle=$('menu-toggle');
function setMenu(open){
  document.body.classList.toggle('menu-open',open);menuToggle.setAttribute('aria-expanded',String(open));
  menuToggle.setAttribute('aria-label',open?'Fechar menu':'Abrir menu');$('menu-backdrop').hidden=!open;
  if(open)setTimeout(()=>(document.querySelector('.sidebar .nav-item.active')||document.querySelector('.sidebar .nav-item'))?.focus(),50);
}
const menuOpen=()=>document.body.classList.contains('menu-open');
menuToggle.addEventListener('click',()=>setMenu(!menuOpen()));
$('menu-close').addEventListener('click',()=>{setMenu(false);menuToggle.focus();});
$('menu-backdrop').addEventListener('click',()=>setMenu(false));
document.addEventListener('keydown',e=>{if(e.key==='Escape'&&menuOpen()){setMenu(false);menuToggle.focus();}});
document.querySelectorAll('.sidebar [data-view]').forEach(b=>b.addEventListener('click',()=>{if(menuOpen())setMenu(false);}));
window.matchMedia?.('(min-width: 681px)').addEventListener?.('change',e=>{if(e.matches)setMenu(false);});
$('menu-logout').addEventListener('click',()=>{setMenu(false);signOut();});
function openSecurity(){
  ['password-current','password-new','password-repeat','delete-account-password','delete-account-confirm'].forEach(id=>$(id).value='');
  ['password-error','signout-all-error','delete-account-error'].forEach(id=>showMessage(id,''));renderRules($('change-rules'),'');
  $('security-email').textContent=session?.email||'';$('security-dialog').showModal();loadTelegram();
}
$('account-security').addEventListener('click',openSecurity);
async function loadTelegram(){
  showMessage('telegram-error','');$('telegram-code').hidden=true;$('telegram-code').replaceChildren();
  try{const t=await api('/conta/telegram');
    $('telegram-connect').hidden=!t.disponivel||t.conectado;$('telegram-disconnect').hidden=!t.conectado;
    $('telegram-status').textContent=!t.disponivel?'O bot do Telegram ainda não foi ativado no servidor.'
      :t.conectado?`Conectado${t.bot?' ao @'+t.bot:''}. Mande mensagens como “gastei 30 com cinema” ou “uber 18,50” e elas entram aqui.`
      :`Registre despesas mandando mensagem para o bot${t.bot?' @'+t.bot:''}, por exemplo: gastei 30 com cinema.`;
  }catch(err){if(!(err instanceof StaleRequest))showMessage('telegram-error',err.message);}
}
$('telegram-connect').addEventListener('click',async()=>{
  showMessage('telegram-error','');$('telegram-connect').disabled=true;
  try{const c=await api('/conta/telegram/codigo',{method:'POST'});const box=$('telegram-code');
    const parts=[];
    if(c.link){const a=document.createElement('a');a.href=c.link;a.target='_blank';a.rel='noopener';a.className='primary telegram-link';a.textContent='Abrir o bot no Telegram';parts.push(a);}
    parts.push(text('p',`Toque no botão e depois em Iniciar. Se preferir, envie ao bot: /start ${c.codigo}`,'field-hint'));
    parts.push(text('p','O código vale por 15 minutos. Depois de conectar, feche e abra esta tela para ver o status.','field-hint'));
    box.replaceChildren(...parts);box.hidden=false;
  }catch(err){if(!(err instanceof StaleRequest))showMessage('telegram-error',err.message);}finally{$('telegram-connect').disabled=false;}
});
$('telegram-disconnect').addEventListener('click',async()=>{
  $('telegram-disconnect').disabled=true;
  try{await api('/conta/telegram',{method:'DELETE'});toast('Telegram desconectado.');await loadTelegram();}
  catch(err){if(!(err instanceof StaleRequest))showMessage('telegram-error',err.message);}finally{$('telegram-disconnect').disabled=false;}
});
$('menu-security').addEventListener('click',()=>{setMenu(false);openSecurity();});
$('password-form').addEventListener('submit',async e=>{
  e.preventDefault();showMessage('password-error','');
  const atual=$('password-current').value,nova=$('password-new').value;
  if(nova!==$('password-repeat').value){showMessage('password-error','As duas novas senhas não são iguais.');return;}
  if(!strongPassword(nova)){showMessage('password-error',PASSWORD_RULE);return;}
  busy(e.target,true,'Trocando…');
  try{const result=await api('/conta/senha',{method:'PUT',body:{senhaAtual:atual,novaSenha:nova}});sessionSave({...session,...result,expiresAt:Date.now()+result.expiresIn*1000});$('security-dialog').close();toast('Senha trocada. Os outros aparelhos saíram da conta.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('password-error',err.message);}finally{busy(e.target,false);}
});
$('signout-all').addEventListener('click',async()=>{
  showMessage('signout-all-error','');$('signout-all').disabled=true;
  try{await api('/conta/sair-de-todos',{method:'POST'});signOut('Você saiu de todos os aparelhos. Entre novamente para continuar.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('signout-all-error',err.message);}finally{$('signout-all').disabled=false;}
});
$('delete-account-form').addEventListener('submit',async e=>{
  e.preventDefault();showMessage('delete-account-error','');
  if($('delete-account-confirm').value.trim().toUpperCase()!=='EXCLUIR'){showMessage('delete-account-error','Digite EXCLUIR para confirmar.');return;}
  busy(e.target,true,'Excluindo…');
  try{await api('/conta/excluir',{method:'POST',body:{senha:$('delete-account-password').value}});setAuthMode('login');$('auth-email').value='';signOut('Sua conta e todos os seus dados foram excluídos.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('delete-account-error',err.message);}finally{busy(e.target,false);}
});
function setView(next) {
  view=next; Object.keys(pageInfo).forEach(key=>$(key+'-view').hidden=key!==next);
  document.querySelectorAll('[data-view]').forEach(button=>{button.classList.toggle('active',button.dataset.view===next);if(button.dataset.view===next)button.setAttribute('aria-current','page');else button.removeAttribute('aria-current');});
  const [eyebrow,title,description]=pageInfo[next]; $('page-eyebrow').textContent=eyebrow; $('page-title').replaceChildren(document.createTextNode(title),text('span','.'));$('page-description').textContent=description;
  $('month').closest('label').hidden=['goals','chat'].includes(next); $('add-expense').hidden=['goals','income','chat'].includes(next);
  if(next==='analysis'&&loaded&&!expenses.length)showMessage('analysis-status','Ainda não há despesas neste mês. Clique em Nova despesa para começar.');
}
document.querySelectorAll('[data-view]').forEach(button=>button.addEventListener('click',()=>setView(button.dataset.view)));
$('open-analysis').addEventListener('click',()=>setView('analysis'));
$('all-expenses').addEventListener('click',()=>setView('expenses'));
$('expense-search').addEventListener('input',renderExpenseList);
$('month').addEventListener('change',()=>{if(!$('month').validity.valid)return;resetAnalysis();loadData();});
$('retry-data').addEventListener('click',loadData);
async function loadData() {
  const version=++loadVersion; const month=$('month').value;
  loaded=false; expenses=[]; goals=[]; incomes=[]; summary=null;calendarRows=[];calendarDay=null; render(); $('loading').hidden=false; $('data-error').hidden=true;
  try {
    api('/conta').then(c=>{if(c?.moeda&&c.moeda!==currency){setAccountCurrency(c.moeda);render();}}).catch(()=>{});
    const results=await Promise.allSettled([api(`/transacoes?mes=${encodeURIComponent(month)}`),api('/metas'),api(`/receitas?mes=${encodeURIComponent(month)}`),api(`/resumo-financeiro?mes=${encodeURIComponent(month)}`),api(`/agenda?mes=${encodeURIComponent(month)}`)]);
    if(version!==loadVersion||!session)return;
    const errors=[];
    if(results[0].status==='fulfilled')expenses=results[0].value;else if(!(results[0].reason instanceof StaleRequest))errors.push(results[0].reason.message);
    if(results[1].status==='fulfilled')goals=results[1].value;else if(!(results[1].reason instanceof StaleRequest))errors.push(results[1].reason.message);
    if(results[2].status==='fulfilled')incomes=results[2].value;else if(!(results[2].reason instanceof StaleRequest))errors.push(results[2].reason.message);
    if(results[3].status==='fulfilled')summary=results[3].value;else if(!(results[3].reason instanceof StaleRequest))errors.push(results[3].reason.message);
    if(results[4].status==='fulfilled')calendarRows=results[4].value;else if(!(results[4].reason instanceof StaleRequest))errors.push(results[4].reason.message);
    loaded=true;render();
    if(errors.length){$('data-error-text').textContent=[...new Set(errors)].join(' ');$('data-error').hidden=false;}
  } finally {if(version===loadVersion)$('loading').hidden=true;}
}
function render() {
  const cents=expenses.reduce((sum,e)=>sum+Math.round(Number(e.valor)*100),0);
  $('stat-total').textContent=summary?(Number(summary.despesas)>0?'− ':'')+money(summary.despesas):'—'; $('stat-count').textContent=loaded?String(expenses.length):'—';
  $('stat-balance').textContent=summary?money(summary.saldoDisponivel):'—';
  document.querySelector('.stats-grid')?.classList.toggle('is-loading',!summary);
  $('stat-balance').classList.toggle('negative-balance',!!summary&&Number(summary.saldoDisponivel)<0);
  $('stat-income').textContent=summary?(Number(summary.receitas)>0?'+ ':'')+money(summary.receitas):'—';
  $('balance-opening').textContent=summary?money(summary.saldoAbertura):'—';
  $('set-opening-balance').disabled=!summary;$('income-opening-balance').disabled=!summary;
  const active=goals.filter(g=>Number(g.valorAtual)<Number(g.valorAlvo)).length;
  $('stat-goals').textContent=loaded?String(active):'—';
  const month=$('month').value;
  $('stat-month').textContent=month?new Intl.DateTimeFormat('pt-BR',{month:'long',year:'numeric'}).format(new Date(month+'-15T12:00:00')):'Seus gastos registrados';
  $('balance-label').textContent=month<today().slice(0,7)?'Saldo ao fim do mês':'Saldo disponível';
  const completed=goals.length-active;$('stat-goals-note').textContent=completed?`${completed} meta(s) já alcançada(s)`:'Seu próximo objetivo começa aqui';
  renderCategories(cents); $('recent-expenses').replaceChildren(expenseTable([...expenses].sort((a,b)=>b.data.localeCompare(a.data)||b.id-a.id).slice(0,4),false));
  fitStats();renderCalendar();renderExpenseList(); renderIncomeList(); renderGoals(); $('generate-analysis').disabled=!loaded||expenses.length===0;
  if(view==='analysis'&&loaded&&!expenses.length)showMessage('analysis-status','Ainda não há despesas neste mês. Clique em Nova despesa para começar.');
}
// Valores grandes diminuem a fonte para caber numa linha, em vez de quebrar (ex.: R$ 11.110,65 no celular).
function fitStats(){document.querySelectorAll('.stat-card strong').forEach(el=>{el.style.fontSize='';if(!el.clientWidth)return;let size=parseFloat(getComputedStyle(el).fontSize);while(el.scrollWidth>el.clientWidth&&size>12)el.style.fontSize=(size-=1)+'px';});}
if(window.ResizeObserver)new ResizeObserver(()=>fitStats()).observe(document.querySelector('.stats-grid'));document.fonts?.ready.then(fitStats);
function empty(title,description,buttonLabel,onClick) {
  const el=text('div','', 'empty-state');el.append(text('span','◎','empty-symbol'),text('h3',loaded?title:'Sua carteira está a caminho…'),text('p',loaded?description:'Estamos buscando seus registros.'));
  if(buttonLabel&&loaded){const button=text('button',buttonLabel,'text-button');button.type='button';button.addEventListener('click',onClick);el.append(button);}return el;
}
function renderCategories(total) {
  const target=$('category-list');target.className='category-list';target.replaceChildren();
  $('category-chart').hidden=!expenses.length;
  if(!expenses.length){target.append(empty('Seu mês começa com um registro.','Adicione uma despesa para descobrir como seus gastos se distribuem.','＋ Registrar despesa',()=>openExpense()));return;}
  const sums=new Map();expenses.forEach(e=>sums.set(e.categoria,(sums.get(e.categoria)||0)+Math.round(Number(e.valor)*100)));
  const colors=['#19b99a','#47b6e6','#7076d8','#f1b858','#a6bac9'];let cursor=0;const stops=[];
  [...sums].sort((a,b)=>b[1]-a[1]).forEach(([category,value],i)=>{
    const row=text('div','','category-row'),info=text('div','','category-info'),label=text('span','');label.append(text('i','','category-dot'),document.createTextNode(category));
    const amount=text('strong',money(value/100));amount.append(text('small',`${Math.round(value/total*100)}%`));info.append(label,amount);
    const color=colors[i%colors.length],next=cursor+value/total*100;stops.push(`${color} ${cursor}% ${next}%`);cursor=next;label.querySelector('i').style.background=color;
    const track=text('div','','bar-track'),fill=text('span','','bar-fill');fill.style.width=`${value/total*100}%`;fill.style.background=color;track.append(fill);row.append(info,track);target.append(row);
  });
  $('category-chart').style.background=`conic-gradient(${stops.join(',')})`;$('chart-category-count').textContent=String(sums.size);
}
function describe(item,showCategory=true){const box=text('span','','description-text');box.append(text('span',item.descricao,'description-name'));const extra=[];if(showCategory&&item.categoria&&item.categoria.trim().toLowerCase()!==item.descricao.trim().toLowerCase())extra.push(item.categoria);if(item.moedaOriginal&&item.valorOriginal!=null)extra.push(moneyIn(item.valorOriginal,item.moedaOriginal)+' convertido');if(extra.length)box.append(text('small',extra.join(' · '),'description-category'));return box;}
function labelCells(table){table.classList.add('responsive-table');const labels=[...table.querySelectorAll('thead th')].map(th=>th.textContent);table.querySelectorAll('tbody tr').forEach(row=>[...row.children].forEach((td,i)=>{if(labels[i])td.dataset.label=labels[i];}));return table;}
function expenseTable(rows,actions=true) {
  if(!rows.length) return empty(expenses.length?'Nenhuma despesa encontrada.':'Seu primeiro registro faz a diferença.',expenses.length?'Tente outra descrição ou categoria.':'Adicione suas despesas para começar a entender o seu mês.',expenses.length?null:'＋ Registrar despesa',()=>openExpense());
  const wrap=text('div','','table-scroll'),table=document.createElement('table'),head=document.createElement('thead'),tr=document.createElement('tr');
  ['DESPESA','DATA','VALOR',...(actions?['PAGO','AÇÕES']:[])].forEach(label=>{const th=text('th',label);th.scope='col';tr.append(th);});head.append(tr);table.append(head);const tbody=document.createElement('tbody');
  rows.forEach(expense=>{
    const row=document.createElement('tr'),description=document.createElement('td'),cell=text('div','','description-cell');const badge=text('span','','expense-icon');badge.append(icon('expense'));cell.append(badge,describe(expense));description.append(cell);
    const category=document.createElement('td');category.className='category-cell';category.append(text('span',expense.categoria,'category-chip'));
    row.append(description,text('td',dateLabel(expense.data),'date-cell'),text('td','− '+money(expense.valor),'amount-cell expense-amount'));
    if(actions){const checkCell=text('td','','check-cell'),check=text('button','','payment-check');check.type='button';check.append(icon('check'));check.setAttribute('aria-label',expense.pendente?'Confirmar pagamento':'Despesa já paga');check.title=expense.pendente?'Confirmar pagamento':'Despesa já paga';check.disabled=!expense.pendente;check.classList.toggle('checked',!expense.pendente);if(expense.pendente)check.addEventListener('click',()=>openCalendarAction(expense,'pagar'));checkCell.append(check);row.append(checkCell);const td=text('td','','actions-cell');if(expense.pendente){td.append(text('span','A pagar','calendar-status pending'));}else td.append(actionButtons(()=>openExpense(expense),()=>confirmDelete('despesa',expense)));row.append(td);}tbody.append(row);
  });table.append(tbody);wrap.append(labelCells(table));return wrap;
}
function actionButtons(edit,remove) {const wrap=text('div','','row-actions');const editButton=text('button','Editar'),deleteButton=text('button','Excluir','delete-button');editButton.type=deleteButton.type='button';editButton.addEventListener('click',edit);deleteButton.addEventListener('click',remove);wrap.append(editButton,deleteButton);return wrap;}
function renderExpenseList() {
  const query=$('expense-search').value.trim().toLocaleLowerCase('pt-BR');
  const pending=calendarRows.filter(c=>!c.paga&&c.natureza!=='RECEITA').map(c=>({...c,data:c.vencimento,pendente:true,id:c.agendaId}));
  const rows=[...expenses,...pending].sort((a,b)=>b.data.localeCompare(a.data)||b.id-a.id).filter(e=>`${e.descricao} ${e.categoria}`.toLocaleLowerCase('pt-BR').includes(query));
  $('expenses-summary').textContent=`${expenses.length} paga(s) · ${pending.length} pendente(s) · ${money(expenses.reduce((sum,e)=>sum+Math.round(Number(e.valor)*100),0)/100)} pago no mês`;
  $('all-expenses-list').replaceChildren(expenseTable(rows));
}
function renderIncomeList() {
  const pending=calendarRows.filter(c=>c.natureza==='RECEITA'&&!c.paga).map(c=>({...c,data:c.vencimento,pendente:true,id:c.agendaId}));
  $('income-summary').textContent=`${incomes.length} recebida(s) · ${pending.length} a receber · ${summary?money(summary.receitas):'—'} em entradas no mês`;
  const target=$('income-list');target.replaceChildren();
  if(!incomes.length&&!pending.length){target.append(empty('Seu dinheiro também tem um começo.','Registre salário, trabalhos ou outras entradas para acompanhar o saldo.','＋ Registrar receita',()=>openIncome()));return;}
  const wrap=text('div','','table-scroll'),table=document.createElement('table'),head=document.createElement('thead'),tr=document.createElement('tr');
  ['DESCRIÇÃO','CATEGORIA','DATA','VALOR','AÇÕES'].forEach(label=>{const th=text('th',label);th.scope='col';tr.append(th);});head.append(tr);table.append(head);const tbody=document.createElement('tbody');
  [...incomes,...pending].sort((a,b)=>b.data.localeCompare(a.data)||b.id-a.id).forEach(income=>{
    const row=document.createElement('tr'),description=document.createElement('td'),cell=text('div','','description-cell'),badge=text('span','','expense-icon income-icon');badge.append(icon('income'));cell.append(badge,describe(income,false));description.append(cell);
    const category=text('td','','category-cell');category.append(text('span',income.categoria,'category-chip'));
    const actions=text('td','','actions-cell');if(income.pendente){const receive=text('button','✓ Confirmar recebimento','secondary');receive.type='button';receive.addEventListener('click',()=>openCalendarAction(income,'pagar'));actions.append(receive);}else actions.append(actionButtons(()=>openIncome(income),()=>confirmDelete('receita',income)));
    row.append(description,category,text('td',dateLabel(income.data),'date-cell'),text('td','+ '+money(income.valor),'amount-cell income-amount'),actions);tbody.append(row);
  });table.append(tbody);wrap.append(labelCells(table));target.append(wrap);
}
function renderGoals() {
  const target=$('goal-list');target.replaceChildren();if(!goals.length){target.append(empty('O que você quer conquistar?','Uma reserva, uma viagem ou um novo começo. Dê o primeiro passo criando sua meta.','＋ Criar minha primeira meta',()=>openGoal()));return;}
  goals.forEach(goal=>{
    const card=text('article','','goal-card');const ratio=Number(goal.valorAtual)/Number(goal.valorAlvo),percentage=Math.round(ratio*100),complete=ratio>=1;
    const top=text('div','','goal-top');top.append(text('span','◎','goal-icon'),text('span',complete?'Conquistada':goal.prazo<today()?'Prazo encerrado':'Em andamento','goal-badge'));
    top.querySelector('.goal-icon').replaceChildren(icon('target'));
    const values=text('p','','goal-values');values.append(text('strong',money(goal.valorAtual)),document.createTextNode(`de ${money(goal.valorAlvo)}`));
    const track=text('div','','bar-track');track.setAttribute('role','progressbar');track.setAttribute('aria-label',goal.titulo);track.setAttribute('aria-valuenow',String(Math.min(100,percentage)));track.setAttribute('aria-valuemin','0');track.setAttribute('aria-valuemax','100');
    const fill=text('span','','bar-fill');fill.style.width=`${Math.min(100,percentage)}%`;track.append(fill);const progress=text('div','','goal-progress-label');progress.append(text('span',`${percentage}% do caminho`),text('span',dateLabel(goal.prazo)));
    const add=text('button','＋ Adicionar valor','goal-contribution');add.type='button';add.addEventListener('click',()=>openContribution(goal));
    card.append(top,text('h3',goal.titulo),values,track,progress,add,actionButtons(()=>openGoal(goal),()=>confirmDelete('meta',goal)));target.append(card);
  });
}

function resetAnalysis() {++analysisVersion;$('analysis-result').hidden=true;showMessage('analysis-status','');$('generate-analysis').textContent='Gerar minha análise';$('generate-analysis').disabled=!loaded||!expenses.length;}
$('generate-analysis').addEventListener('click',async()=>{
  const version=++analysisVersion,month=$('month').value,button=$('generate-analysis');button.disabled=true;button.textContent='Preparando sua análise…';
  showMessage('analysis-status','Estamos olhando para suas despesas. Isso pode levar cerca de um minuto.');$('analysis-result').hidden=true;
  try {
    const result=await api(`/analise-financeira/${encodeURIComponent(month)}`);if(version!==analysisVersion)return;
    $('analysis-summary').textContent=result.conselho.resumo;
    $('analysis-meta').textContent=`Referência: ${month.slice(5)}/${month.slice(0,4)} · ${money(result.total)} em despesas · ${result.reutilizada?'Análise salva recuperada':'Nova análise salva'} · ${new Date(result.criadaEm).toLocaleString('pt-BR')}`;
    const target=$('advice-list');target.replaceChildren();result.conselho.mudancas.forEach((advice,i)=>{const card=text('article','','advice-card'),top=text('div','','advice-top');top.append(text('span',String(i+1).padStart(2,'0'),'advice-number'),text('span',advice.categoria,'category-chip'));card.append(top,text('h3','O que observamos'),text('p',advice.diagnostico),text('h3','Seu próximo passo'),text('p',advice.acao,'action-copy'));target.append(card);});
    $('analysis-result').hidden=false;showMessage('analysis-status','');
  } catch(err){if(!(err instanceof StaleRequest)&&version===analysisVersion)showMessage('analysis-status',err.message);}
  finally {if(version===analysisVersion){button.disabled=!expenses.length;button.textContent='Consultar minha análise';}}
});

function openExpense(expense) {
  movementType='expense';
  $('income-scheduling').hidden=true;$('movement-description-label').hidden=false;$('expense-description').required=false;$('movement-description-text').textContent='Nome (opcional)';
  $('expense-scheduling').hidden=false;$('expense-kind').disabled=!!expense;
  $('expense-form').reset();$('expense-id').value=expense?.id||'';$('expense-dialog-title').textContent=expense?'Editar despesa':'Nova despesa';
  $('expense-description').value=expense&&expense.descricao!==expense.categoria?expense.descricao:'';setCurrency('expense-value',expense?.moedaOriginal?expense.valorOriginal:expense?.valor);setEntryCurrency(expense?.moedaOriginal||currency);
  const selectedMonth=$('month').value;
  $('expense-date').max=today();$('expense-date').value=expense?.data||(selectedMonth<today().slice(0,7)?selectedMonth+'-01':today());$('expense-category').value=expense?.categoria||'';showMessage('expense-error','');$('expense-dialog').showModal();
  $('expense-kind').value=expense?'PAGA':'UNICA';updateExpenseKind();
  renderCategoryChips('expense');$('expense-description').placeholder='Ex.: conta de luz, aluguel, plano de internet';$('expense-form').querySelector('[type="submit"]').textContent='Salvar despesa';
}
const CATEGORY_OPTIONS={expense:['Academia','Assinatura','Lazer','Mercado','Comida','Uber','Dívida'],income:['Salário','Bônus']};
function syncCategoryChips(){const v=$('expense-category').value.trim().toLowerCase();$('category-chips').querySelectorAll('button').forEach(b=>b.setAttribute('aria-pressed',String(b.textContent.toLowerCase()===v)));}
function monthName(ym){const [y,m]=ym.split('-').map(Number);return new Date(y,m-1,1).toLocaleDateString('pt-BR',{month:'long',year:'numeric'});}
const RECENT_KEY=type=>'smart-wallet:categorias-recentes:'+type;
function storedRecent(type){try{const v=JSON.parse(localStorage.getItem(RECENT_KEY(type))||'[]');return Array.isArray(v)?v.filter(x=>typeof x==='string'):[];}catch{return [];}}
function rememberCategory(type,name){const clean=name.trim();if(!clean)return;const list=[clean,...storedRecent(type).filter(x=>x.toLowerCase()!==clean.toLowerCase())].slice(0,8);try{localStorage.setItem(RECENT_KEY(type),JSON.stringify(list));}catch{}}
function recentCategories(type){
  const rows=type==='income'?[...incomes.map(r=>[r.data,r.categoria]),...calendarRows.filter(c=>c.natureza==='RECEITA').map(c=>[c.vencimento,c.categoria])]
    :[...expenses.map(r=>[r.data,r.categoria]),...calendarRows.filter(c=>c.natureza!=='RECEITA').map(c=>[c.vencimento,c.categoria])];
  const fromData=rows.filter(r=>r[1]).sort((a,b)=>String(b[0]).localeCompare(String(a[0]))).map(r=>r[1]);
  const seen=new Set(),out=[];
  for(const name of [...storedRecent(type),...fromData]){const k=name.trim().toLowerCase();if(k&&!seen.has(k)){seen.add(k);out.push(name.trim());}if(out.length>=5)break;}
  return out;
}
function categoryButton(name){const b=document.createElement('button');b.type='button';b.className='category-option';b.textContent=name;
  b.addEventListener('click',()=>{$('expense-category').value=name;$('expense-category').setCustomValidity('');syncCategoryChips();});return b;}
function renderCategoryChips(type){
  const recent=recentCategories(type);
  const presets=CATEGORY_OPTIONS[type];
  const parts=[];
  if(recent.length){parts.push(text('span','Usadas recentemente','chips-caption'),...recent.map(categoryButton));if(presets.length)parts.push(text('span','Sugestões','chips-caption'));}
  parts.push(...presets.map(categoryButton));
  $('category-chips').replaceChildren(...parts);
  syncCategoryChips();
}
$('expense-category').addEventListener('input',syncCategoryChips);
function openIncome(income) {
  openExpense(income);movementType='income';$('expense-scheduling').hidden=true;$('income-scheduling').hidden=!!income;$('income-kind').value='RECEBIDA';$('movement-description-label').hidden=false;$('expense-description').required=true;$('movement-description-text').textContent='Descrição';updateExpenseKind();$('expense-dialog-title').textContent=income?'Editar receita':'Nova receita';
  renderCategoryChips('income');$('expense-description').placeholder='Ex.: salário de novembro';$('expense-form').querySelector('[type="submit"]').textContent='Salvar receita';
}
function openBalance() {
  if(!summary)return;setCurrency('balance-value',summary.saldoInicial);showMessage('balance-error','');$('balance-dialog').showModal();
}
$('set-opening-balance').addEventListener('click',openBalance);$('income-opening-balance').addEventListener('click',openBalance);
$('add-income').addEventListener('click',()=>openIncome());
$('balance-form').addEventListener('submit',async e=>{
  e.preventDefault();if(!validateCurrencyForm(e.target))return;showMessage('balance-error','');busy(e.target,true,'Salvando…');
  try {await api('/carteira/saldo-inicial',{method:'PUT',body:{valor:readCurrency('balance-value')}});$('balance-dialog').close();await loadData();toast('Saldo inicial atualizado. Seu saldo foi recalculado.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('balance-error',err.message);}finally{busy(e.target,false);}
});
function openGoal(goal) {
  $('goal-form').reset();$('goal-id').value=goal?.id||'';$('goal-dialog-title').textContent=goal?'Editar meta':'Nova meta';
  $('goal-title').value=goal?.titulo||'';setCurrency('goal-target',goal?.valorAlvo);setCurrency('goal-current',goal?.valorAtual??0);
  const nextYear=new Date();nextYear.setFullYear(nextYear.getFullYear()+1);$('goal-date').value=goal?.prazo||`${nextYear.getFullYear()}-12-31`;showMessage('goal-error','');$('goal-dialog').showModal();
}
$('add-expense').addEventListener('click',()=>openExpense());$('add-goal').addEventListener('click',()=>openGoal());
function openContribution(goal) {
  contributionGoal=goal;$('contribution-form').reset();setCurrency('contribution-value','');
  $('contribution-title').textContent=goal.titulo;$('contribution-current').textContent=money(goal.valorAtual);
  $('contribution-preview').textContent=money(goal.valorAtual);showMessage('contribution-error','');$('contribution-dialog').showModal();
}
$('contribution-value').addEventListener('input',()=>{
  if(!contributionGoal)return;try{const parts=currencyParts($('contribution-value').value);$('contribution-preview').textContent=money(Number(contributionGoal.valorAtual)+(parts?Number(parts.decimal):0));}catch{$('contribution-preview').textContent='—';}
});
$('contribution-form').addEventListener('submit',async e=>{
  e.preventDefault();if(!contributionGoal||e.target.querySelector('[type="submit"]').disabled||!validateCurrencyForm(e.target))return;
  showMessage('contribution-error','');const id=contributionGoal.id;busy(e.target,true,'Adicionando…');
  try {await api(`/metas/${id}/aportes`,{method:'POST',body:{valor:readCurrency('contribution-value')}});$('contribution-dialog').close();contributionGoal=null;await loadData();toast('Valor adicionado à sua meta.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('contribution-error',err.message);}finally{busy(e.target,false);}
});
document.querySelectorAll('.close-dialog').forEach(button=>button.addEventListener('click',()=>button.closest('dialog').close()));
$('expense-form').addEventListener('submit',async e=>{
  e.preventDefault();if(e.target.querySelector('[type="submit"]').disabled||!validateCurrencyForm(e.target))return;showMessage('expense-error','');const id=$('expense-id').value, income=movementType==='income';
  const body={valor:readCurrency('expense-value'),data:$('expense-date').value,descricao:movementType==='income'?$('expense-description').value.trim():($('expense-description').value.trim()||$('expense-category').value.trim()),categoria:$('expense-category').value.trim(),moeda:entryCurrency()};
  if(!body.descricao||!body.categoria){showMessage('expense-error','Preencha a descrição e a categoria.');return;}
  rememberCategory(income?'income':'expense',body.categoria);
  if(income&&!id&&$('income-kind').value==='MENSAL'){await saveMonthlyIncome(e.target,body);return;}
  if(!income&&!id&&$('expense-kind').value!=='PAGA'){await saveScheduled(e.target,body);return;}
  busy(e.target,true,'Salvando…');
  try {await api((income?'/receitas':'/transacoes')+(id?'/'+id:''),{method:id?'PUT':'POST',body});$('expense-dialog').close();$('month').value=body.data.slice(0,7);if(!income)resetAnalysis();await loadData();toast(income?(id?'Receita atualizada.':'Receita registrada. Seu saldo aumentou.'):(id?'Despesa atualizada.':'Despesa registrada. Valor descontado do saldo.'));}
  catch(err){if(!(err instanceof StaleRequest))showMessage('expense-error',err.message);}finally{busy(e.target,false);}
});
$('goal-form').addEventListener('submit',async e=>{
  e.preventDefault();if(!validateCurrencyForm(e.target))return;showMessage('goal-error','');const id=$('goal-id').value;
  const body={titulo:$('goal-title').value.trim(),valorAlvo:readCurrency('goal-target'),valorAtual:readCurrency('goal-current'),prazo:$('goal-date').value};
  if(!body.titulo){showMessage('goal-error','Dê um nome à sua meta.');return;}
  busy(e.target,true,'Salvando…');
  try {await api('/metas'+(id?'/'+id:''),{method:id?'PUT':'POST',body});$('goal-dialog').close();await loadData();toast(id?'Meta atualizada.':'Sua nova meta está pronta.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('goal-error',err.message);}finally{busy(e.target,false);}
});
function confirmDelete(type,item) {pendingDelete={type,item};$('delete-description').textContent=type==='meta'?item.titulo:`${item.descricao} · ${money(item.valor)}`;showMessage('delete-error','');$('delete-dialog').showModal();}
$('delete-form').addEventListener('submit',async e=>{
  e.preventDefault();if(!pendingDelete)return;const {type,item}=pendingDelete;busy(e.target,true,'Excluindo…');showMessage('delete-error','');
  try {await api(`/${({despesa:'transacoes',receita:'receitas',meta:'metas'})[type]}/${item.id}`,{method:'DELETE'});$('delete-dialog').close();pendingDelete=null;if(type==='despesa')resetAnalysis();await loadData();toast('Registro excluído.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('delete-error',err.message);}finally{busy(e.target,false);}
});
function renderChat() {
  const target=$('chat-messages');target.replaceChildren();$('chat-empty').hidden=chatHistory.length>0;
  chatHistory.forEach(message=>{const bubble=text('article','','chat-bubble'+(message.papel==='USUARIO'?' user':''));bubble.append(text('span',message.papel==='USUARIO'?'Você':'Smart Wallet IA'),text('p',message.texto));target.append(bubble);});
  target.scrollTop=target.scrollHeight;
}
function resetChat() {
  ++chatSequence;chatHistory=[];chatBusy=false;renderChat();$('chat-input').value='';$('chat-input').disabled=false;
  $('chat-submit').disabled=false;$('chat-clear').disabled=false;$('chat-thinking').hidden=true;$('chat-context').hidden=true;
  $('chat-submit').textContent='Enviar mensagem';showMessage('chat-error','');
}
$('chat-clear').addEventListener('click',()=>{if(!chatBusy){resetChat();$('chat-input').focus();}});
document.querySelectorAll('[data-chat-prompt]').forEach(button=>button.addEventListener('click',()=>{if(chatBusy)return;$('chat-input').value=button.dataset.chatPrompt;$('chat-input').focus();}));
$('chat-input').addEventListener('keydown',event=>{if(event.key==='Enter'&&!event.shiftKey&&!event.isComposing){event.preventDefault();$('chat-form').requestSubmit();}});
$('chat-form').addEventListener('submit',async event=>{
  event.preventDefault();if(chatBusy||!session)return;
  const message=$('chat-input').value.trim();if(!message)return;
  const sequence=++chatSequence;const history=chatHistory.slice(-12).map(m=>({papel:m.papel,texto:m.texto.slice(0,3000)}));
  chatBusy=true;chatHistory.push({papel:'USUARIO',texto:message});renderChat();showMessage('chat-error','');
  $('chat-input').disabled=true;$('chat-submit').disabled=true;$('chat-clear').disabled=true;
  $('chat-submit').textContent='Aguardando a IA…';$('chat-thinking').hidden=false;
  try {
    const result=await api('/chat/consulta',{method:'POST',body:{mensagem:message,historico:history}});
    if(sequence!==chatSequence)return;
    chatHistory.push({papel:'ASSISTENTE',texto:result.resposta});chatHistory=chatHistory.slice(-40);$('chat-input').value='';renderChat();
    const reference=new Intl.DateTimeFormat('pt-BR',{month:'long',year:'numeric'}).format(new Date(result.referencia+'-15T12:00:00'));
    showMessage('chat-context',`Saldo consultado: ${money(result.saldoConsultado)} · Referência: ${reference}`);
  }catch(error){if(sequence===chatSequence&&!(error instanceof StaleRequest)){chatHistory.pop();renderChat();showMessage('chat-error',error.message);}}
  finally {if(sequence===chatSequence){chatBusy=false;$('chat-input').disabled=false;$('chat-submit').disabled=false;$('chat-clear').disabled=false;$('chat-submit').textContent='Enviar mensagem';$('chat-thinking').hidden=true;if(view==='chat')$('chat-input').focus();}}
});
let calendarRows=[],calendarDay=null,paymentSelection=null;
function updateExpenseKind(){
  const kind=$('expense-kind').value,income=movementType==='income',planned=income?$('income-kind').value==='MENSAL':kind!=='PAGA';
  $('expense-installments').hidden=kind!=='PARCELADA'||income;
  $('expense-count').disabled=kind!=='PARCELADA'||income;$('expense-interest').disabled=kind!=='PARCELADA'||income;
  $('expense-count').required=kind==='PARCELADA'&&!income;$('expense-interest').required=kind==='PARCELADA'&&!income;
  $('expense-date').max=planned?'9998-12-31':today();$('expense-date').min='1900-01-01';
  $('expense-value-label').textContent=kind==='PARCELADA'&&!income?'Valor total sem juros':kind==='MENSAL'&&!income?'Valor de cada mensalidade':'Valor';
  $('expense-date-label').textContent=planned?(income?'Primeiro recebimento previsto':'Primeiro vencimento'):(income?'Data do recebimento':'Data do pagamento');
  $('expense-plan-note').textContent=kind==='MENSAL'?'Repete a cada mês até você encerrar. Não desconta automaticamente.':kind==='PARCELADA'?'O total com juros será dividido; centavos restantes ficam na última parcela. Nada é debitado antes do pagamento.':planned?'Fica pendente até você marcar como paga no calendário.':'Já foi paga: será descontada do saldo ao salvar.';
  if(planned&&!$('expense-id').value&&$('month').value>today().slice(0,7))$('expense-date').value=$('month').value+'-01';
  previewInstallments();
}
$('expense-kind').addEventListener('change',updateExpenseKind);
function previewInstallments(){
  if($('expense-kind').value!=='PARCELADA')return;
  try{
    const value=currencyParts($('expense-value').value),interest=currencyParts($('expense-interest').value),n=BigInt($('expense-count').value||0);
    if(!value||!interest||n<1n||n>600n||value.cents<1n||interest.cents<0n)return;
    const total=value.cents+interest.cents,base=total/n,last=total-base*(n-1n);
    $('expense-plan-note').textContent=`Total com juros: ${money(Number(total)/100)}. ${n} parcela(s) de ${money(Number(base)/100)}${last!==base?', com a última de '+money(Number(last)/100):''}. O saldo só muda ao marcar como paga.`;
  }catch{/* Validation gives the field-specific message on submit. */}
}
['expense-value','expense-interest','expense-count'].forEach(id=>$(id).addEventListener('input',previewInstallments));
async function saveScheduled(form,body){
  busy(form,true,'Agendando…');
  try{
    await api('/agenda',{method:'POST',body:{moeda:body.moeda,descricao:body.descricao,categoria:body.categoria,tipo:$('expense-kind').value,valor:body.valor,juros:$('expense-kind').value==='PARCELADA'?readCurrency('expense-interest'):'0.00',primeiroVencimento:body.data,parcelas:$('expense-kind').value==='PARCELADA'?Number($('expense-count').value):1}});
    $('expense-dialog').close();await loadData();toast(body.data.slice(0,7)===$('month').value?'Despesa registrada. Marque como paga quando pagar; o saldo só muda nessa hora.':`Despesa registrada para ${monthName(body.data.slice(0,7))}. Ela aparece nesse mês e no Calendário.`);
  }catch(err){if(!(err instanceof StaleRequest))showMessage('expense-error',err.message);}finally{busy(form,false);}
}
function shiftCalendar(delta){
  const [y,m]=$('month').value.split('-').map(Number),d=new Date(y,m-1+delta,1,12);
  if(d.getFullYear()<1900||d.getFullYear()>9998)return;
  $('month').value=`${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}`;resetAnalysis();loadData();
}
$('calendar-prev').addEventListener('click',()=>shiftCalendar(-1));$('calendar-next').addEventListener('click',()=>shiftCalendar(1));
$('calendar-today').addEventListener('click',()=>{$('month').value=today().slice(0,7);resetAnalysis();loadData();});
$('mini-calendar-prev').addEventListener('click',()=>shiftCalendar(-1));$('mini-calendar-next').addEventListener('click',()=>shiftCalendar(1));
$('calendar-all').addEventListener('click',()=>{calendarDay=null;renderCalendar();});
function renderCalendar(){
  const month=$('month').value;if(!month)return;
  const [year,m]=month.split('-').map(Number),grid=$('calendar-grid');grid.replaceChildren();
  $('calendar-title').textContent=new Intl.DateTimeFormat('pt-BR',{month:'long',year:'numeric'}).format(new Date(year,m-1,1,12));
  $('calendar-prev').disabled=month==='1900-01';$('calendar-next').disabled=month==='9998-12';
  const all=calendarEntries();renderMiniCalendar(all);
  const total=paid=>all.filter(c=>c.natureza!=='RECEITA'&&c.paga===paid).reduce((n,c)=>n+Math.round(Number(c.valor)*100),0)/100;
  $('calendar-pending').textContent=loaded?money(total(false)):'—';$('calendar-paid').textContent=loaded?money(total(true)):'—';
  const incoming=paid=>all.filter(c=>c.natureza==='RECEITA'&&c.paga===paid).reduce((n,c)=>n+Math.round(Number(c.valor)*100),0)/100;
  $('calendar-income-pending').textContent=loaded?money(incoming(false)):'—';$('calendar-income-paid').textContent=loaded?money(incoming(true)):'—';
  ['Dom','Seg','Ter','Qua','Qui','Sex','Sáb'].forEach(d=>grid.append(text('span',d,'calendar-weekday')));
  for(let i=0;i<new Date(year,m-1,1,12).getDay();i++)grid.append(text('span','','calendar-spacer'));
  for(let day=1;day<=new Date(year,m,0).getDate();day++){
    const date=month+'-'+String(day).padStart(2,'0'),rows=all.filter(c=>c.vencimento===date),b=text('button','','calendar-day');b.type='button';
    b.classList.toggle('selected',calendarDay===date);b.classList.toggle('is-today',date===today());b.setAttribute('aria-pressed',String(calendarDay===date));b.setAttribute('aria-label',`${dateLabel(date)}, ${rows.length} conta(s)`);b.append(text('strong',String(day)));
    if(rows.length){const sum=income=>rows.filter(c=>(c.natureza==='RECEITA')===income).reduce((n,c)=>n+Math.round(Number(c.valor)*100),0)/100;
      if(rows.some(c=>c.natureza!=='RECEITA'))b.append(text('small','− '+money(sum(false))));if(rows.some(c=>c.natureza==='RECEITA'))b.append(text('small','+ '+money(sum(true)),'income-day-amount'));
      b.append(text('span',`${rows.filter(c=>!c.paga).length} pendente(s)`));b.classList.add(rows.some(c=>!c.paga)?'has-pending':'all-paid');}
    b.addEventListener('click',()=>{calendarDay=date;renderCalendar();});grid.append(b);
  }
  $('calendar-list-title').textContent=calendarDay?'Contas de '+dateLabel(calendarDay):'Contas do mês';
  const target=$('calendar-list');target.replaceChildren();
  const rows=all.filter(c=>!calendarDay||c.vencimento===calendarDay).sort((a,b)=>a.vencimento.localeCompare(b.vencimento));
  if(!rows.length){target.append(text('p',loaded?'Nenhuma conta neste período. Use Nova despesa para agendar.':'Carregando suas contas…','calendar-note'));return;}
  for(const c of rows){
    const row=text('article','','calendar-account'),info=text('div','','calendar-account-info');info.append(text('strong',c.descricao));
    const kind=c.natureza==='RECEITA'?(c.tipo==='MENSAL'?'Receita mensal':'Receita recebida'):c.tipo==='PARCELADA'?`Parcela ${c.parcela}/${c.parcelas}`:c.tipo==='MENSAL'?'Mensalidade':c.tipo==='AVULSA'?'Despesa registrada':'Conta única';
    info.append(text('small',`${dateLabel(c.vencimento)} · ${kind} · ${c.categoria}`),text('span',c.paga?'Paga em '+dateLabel(c.pagaEm):c.vencimento<today()?'Em atraso · não debitada':'Pendente · não debitada',c.paga?'calendar-status paid':'calendar-status pending'));
    row.append(info,text('strong',(c.natureza==='RECEITA'?'+ ':'')+money(c.valor),'calendar-amount'));
    if(c.natureza==='RECEITA'){row.classList.add('income-account');info.lastChild.textContent=c.paga?'Recebida em '+dateLabel(c.pagaEm):'A receber · não creditada';}
    if(c.agendaId){const actions=text('div','','calendar-actions');
      const button=text('button',c.paga?(c.natureza==='RECEITA'?'Desfazer recebimento':'Desfazer pagamento'):(c.natureza==='RECEITA'?'Confirmar recebimento':'Marcar como paga'),c.paga?'secondary':'primary');button.type='button';button.addEventListener('click',()=>openCalendarAction(c,c.paga?'desfazer':'pagar'));actions.append(button);
      if(!c.encerrada&&!c.paga){const end=text('button',c.natureza==='RECEITA'?'Encerrar receita mensal':c.tipo==='MENSAL'?'Encerrar mensalidade':c.tipo==='PARCELADA'?'Cancelar desta parcela em diante':'Cancelar conta','text-button');end.type='button';end.addEventListener('click',()=>openCalendarAction(c,'encerrar'));actions.append(end);}
      row.append(actions);
    }target.append(row);
  }
}
function openCalendarAction(conta,action){
  paymentSelection={conta,action};$('calendar-payment-title').textContent=action==='pagar'?'Registrar pagamento':action==='desfazer'?'Desfazer pagamento':'Cancelar próximos vencimentos';
  $('calendar-payment-description').textContent=`${conta.descricao} · ${money(conta.valor)} · Vencimento ${dateLabel(conta.vencimento)}. `+(action==='pagar'?'O saldo será descontado na data em que o dinheiro saiu.':action==='desfazer'?'O lançamento será removido e o saldo será restituído.':'Remove este vencimento e os seguintes ainda não pagos. Pagamentos anteriores serão mantidos.');
  if(conta.natureza==='RECEITA'){$('calendar-payment-title').textContent=action==='pagar'?'Confirmar recebimento':action==='desfazer'?'Desfazer recebimento':'Encerrar receita mensal';$('calendar-payment-description').textContent=`${conta.descricao} · ${money(conta.valor)}. `+(action==='pagar'?'O saldo só aumenta na data em que o dinheiro entrou.':action==='desfazer'?'O lançamento será removido e o saldo recalculado.':'Os próximos recebimentos pendentes serão cancelados.');}
  $('calendar-payment-date-label').firstChild.textContent=conta.natureza==='RECEITA'?'Quando o dinheiro entrou?':'Quando o dinheiro saiu?';
  $('calendar-payment-date-label').hidden=action!=='pagar';$('calendar-payment-date').disabled=action!=='pagar';$('calendar-payment-date').max=today();$('calendar-payment-date').min='1900-01-01';$('calendar-payment-date').value=today();showMessage('calendar-payment-error','');$('calendar-payment-dialog').showModal();
}
$('calendar-payment-form').addEventListener('submit',async e=>{
  e.preventDefault();if(!paymentSelection||e.target.querySelector('[type="submit"]').disabled||!e.target.reportValidity())return;
  const {conta,action}=paymentSelection;busy(e.target,true,'Salvando…');showMessage('calendar-payment-error','');
  try{await api(`/agenda/${conta.agendaId}/${action}`,{method:'POST',body:{vencimento:conta.vencimento,...(action==='pagar'?{pagaEm:$('calendar-payment-date').value}:{})}});$('calendar-payment-dialog').close();paymentSelection=null;resetAnalysis();await loadData();toast(action==='pagar'?(conta.natureza==='RECEITA'?'Recebimento confirmado e saldo atualizado.':'Pagamento registrado e saldo atualizado.'):action==='desfazer'?(conta.natureza==='RECEITA'?'Recebimento desfeito e saldo recalculado.':'Pagamento desfeito e saldo restituído.'):'Vencimentos futuros cancelados.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('calendar-payment-error',err.message);}finally{busy(e.target,false);}
});

function calendarEntries(){
  const expenseIds=new Set(calendarRows.filter(c=>c.transacaoId).map(c=>c.transacaoId)),incomeIds=new Set(calendarRows.filter(c=>c.receitaId).map(c=>c.receitaId));
  return [...calendarRows,...expenses.filter(e=>!expenseIds.has(e.id)).map(e=>({...e,natureza:'DESPESA',vencimento:e.data,paga:true,pagaEm:e.data,tipo:'AVULSA'})),...incomes.filter(e=>!incomeIds.has(e.id)).map(e=>({...e,natureza:'RECEITA',vencimento:e.data,paga:true,pagaEm:e.data,tipo:'AVULSA'}))];
}
function renderMiniCalendar(all){
  const month=$('month').value,[y,m]=month.split('-').map(Number),grid=$('mini-calendar-grid');grid.replaceChildren();
  $('mini-calendar-title').textContent=new Intl.DateTimeFormat('pt-BR',{month:'long',year:'numeric'}).format(new Date(y,m-1,1,12));
  $('mini-calendar-prev').disabled=month==='1900-01';$('mini-calendar-next').disabled=month==='9998-12';
  ['D','S','T','Q','Q','S','S'].forEach(d=>grid.append(text('span',d,'mini-weekday')));
  for(let i=0;i<new Date(y,m-1,1,12).getDay();i++)grid.append(text('span','','mini-blank'));
  for(let day=1;day<=new Date(y,m,0).getDate();day++){
    const date=month+'-'+String(day).padStart(2,'0'),rows=all.filter(c=>c.vencimento===date),b=text('button',String(day),'mini-day');b.type='button';b.classList.toggle('today',date===today());b.setAttribute('aria-label',`${dateLabel(date)}, ${rows.length} conta(s)`);
    const dots=text('span','','mini-dots');if(rows.some(c=>c.natureza!=='RECEITA'&&!c.paga))dots.append(text('i','','pending'));if(rows.some(c=>c.natureza!=='RECEITA'&&c.paga))dots.append(text('i','','paid'));if(rows.some(c=>c.natureza==='RECEITA'))dots.append(text('i','','income'));b.append(dots);
    b.addEventListener('click',()=>{calendarDay=date;setView('calendar');renderCalendar();});grid.append(b);
  }
}
$('income-kind').addEventListener('change',updateExpenseKind);
async function saveMonthlyIncome(form,body){
  busy(form,true,'Agendando…');
  try{await api('/agenda/receitas',{method:'POST',body:{moeda:body.moeda,descricao:body.descricao,categoria:body.categoria,valor:body.valor,primeiroVencimento:body.data}});$('expense-dialog').close();await loadData();toast('Receita mensal agendada. Confirme o recebimento no Calendário quando o dinheiro entrar.');}
  catch(err){if(!(err instanceof StaleRequest))showMessage('expense-error',err.message);}finally{busy(form,false);}
}

setAuthMode('login');
if(session?.accessToken&&session.expiresAt>Date.now())enterWallet();else if(session)signOut('Entre novamente para continuar na sua carteira.');

// ---------- Tema: interruptor claro/escuro; sem escolha salva, segue o aparelho ----------
const THEME_KEY='smart-wallet:tema';
const systemDark=()=>!!window.matchMedia?.('(prefers-color-scheme: dark)').matches;
let chosenTheme=null; // vale mesmo se o navegador bloquear o localStorage
function savedTheme(){if(chosenTheme)return chosenTheme;try{const t=localStorage.getItem(THEME_KEY);return t==='dark'||t==='light'?t:null;}catch{return null;}}
function applyTheme(){
  const dark=(savedTheme()||(systemDark()?'dark':'light'))==='dark';
  document.documentElement.setAttribute('data-theme',dark?'dark':'light');
  document.querySelectorAll('.theme-toggle').forEach(b=>b.setAttribute('aria-checked',String(dark)));
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content',dark?'#0b1320':'#f3f6fa');
}
document.querySelectorAll('.theme-toggle').forEach(b=>b.addEventListener('click',()=>{
  chosenTheme=document.documentElement.getAttribute('data-theme')==='dark'?'light':'dark';
  try{localStorage.setItem(THEME_KEY,chosenTheme);}catch{}
  applyTheme();
}));
// O aparelho só manda enquanto a pessoa não escolheu. (O iOS dispara este evento até ao minimizar o app.)
window.matchMedia?.('(prefers-color-scheme: dark)').addEventListener?.('change',applyTheme);
applyTheme();

// ---------- Moeda da conta ----------
setAccountCurrency(currency);
$('currency-select').addEventListener('change',async e=>{
  const previous=currency;showMessage('currency-error','');
  try{const c=await api('/conta/moeda',{method:'PUT',body:{moeda:e.target.value}});setAccountCurrency(c.moeda);render();toast('Moeda atualizada.');}
  catch(err){setAccountCurrency(previous);if(!(err instanceof StaleRequest))showMessage('currency-error',err.message);}
});

// ---------- Moeda de cada lançamento (padrão: moeda da conta) ----------
const ENTRY_CURRENCIES=['BRL','USD','EUR','GBP','ARS_NO','JPY','CAD','AUD','CHF','CNY','MXN','INR','KRW','ZAR','TRY','SEK','NOK','DKK','PLN','CZK','HUF','RON','ISK','ILS','NZD','SGD','HKD','IDR','MYR','PHP','THB'].filter(c=>!c.endsWith('_NO'));
const currencyNames=(()=>{try{return new Intl.DisplayNames(['pt-BR'],{type:'currency'});}catch{return null;}})();
function currencySymbolOf(code){try{return new Intl.NumberFormat('pt-BR',{style:'currency',currency:code,currencyDisplay:'symbol'}).formatToParts(0).find(p=>p.type==='currency').value;}catch{return code;}}
function moneyIn(value,code){try{return new Intl.NumberFormat('pt-BR',{style:'currency',currency:code}).format(Number(value)||0);}catch{return code+' '+value;}}
function fillEntryCurrencies(){
  const sel=$('entry-currency');const main=currency;
  const order=[main,...ENTRY_CURRENCIES.filter(c=>c!==main)];
  sel.replaceChildren(...order.map(c=>{const o=document.createElement('option');o.value=c;o.textContent=`${currencySymbolOf(c)} · ${currencyNames?.of(c)||c}${c===main?' (padrão)':''}`;return o;}));
}
function setEntryCurrency(code){
  fillEntryCurrencies();const sel=$('entry-currency');sel.value=ENTRY_CURRENCIES.includes(code)?code:currency;
  $('entry-currency-symbol').textContent=currencySymbolOf(sel.value);
  const foreign=sel.value!==currency;$('entry-currency-hint').hidden=!foreign;
  $('entry-currency-hint').textContent=foreign?`Será convertido para ${currencySymbol()} pela cotação do dia.`:'';
}
$('entry-currency').addEventListener('change',e=>setEntryCurrency(e.target.value));
const entryCurrency=()=>{const v=$('entry-currency').value;return v&&v!==currency?v:undefined;};
