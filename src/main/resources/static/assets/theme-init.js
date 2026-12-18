// Aplica o tema antes de desenhar a página (evita piscar claro→escuro). Escolha: light | dark | system.
(function(){var e=document.documentElement,t='light';try{t=localStorage.getItem('smart-wallet:tema')||'light'}catch(x){}
var dark=t==='dark'||(t==='system'&&window.matchMedia&&matchMedia('(prefers-color-scheme: dark)').matches);
e.setAttribute('data-theme',dark?'dark':'light');e.setAttribute('data-theme-choice',t);})();
