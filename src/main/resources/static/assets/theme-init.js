// Aplica o tema antes de desenhar a página (evita piscar). Sem escolha salva, segue o tema do aparelho.
(function(){var e=document.documentElement,t=null;try{t=localStorage.getItem('smart-wallet:tema')}catch(x){}
if(t!=='dark'&&t!=='light')t=null;
var dark=t?t==='dark':!!(window.matchMedia&&matchMedia('(prefers-color-scheme: dark)').matches);
e.setAttribute('data-theme',dark?'dark':'light');})();
