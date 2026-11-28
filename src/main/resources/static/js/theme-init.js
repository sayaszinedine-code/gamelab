/* Aplicar el tema antes de pintar: evita destellos entre páginas. */
(() => {
  try {
    const theme = localStorage.getItem('gamelab.theme');
    if (theme === 'light' || theme === 'dark') document.documentElement.dataset.theme = theme;
  } catch { /* El tema predeterminado funciona sin almacenamiento. */ }
})();
