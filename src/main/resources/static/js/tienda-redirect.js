// La tienda vive ahora dentro de index.html; los enlaces antiguos siguen funcionando.
(() => {
  const ruta = location.hash.replace(/^#\/?/, '');
  const producto = new URLSearchParams(location.search).get('producto');
  if (producto) location.replace('/#/laptop/' + encodeURIComponent(producto));
  else if (!ruta || ruta === 'catalogo') location.replace('/#/inventario');
  else location.replace('/#/' + ruta);
})();
