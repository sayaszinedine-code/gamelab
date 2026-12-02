/*
 * Modo prueba o producción. Los avisos de la exposición («no se cobra dinero», «unidades de prueba»…)
 * llevan la clase .solo-prueba y solo se ven en modo prueba; .solo-real, solo en producción.
 * Mientras no se sabe el modo (o si falla la consulta) se muestra lo de producción: nunca se promete
 * «no se cobra» en una tienda real.
 */
(function () {
  const raiz = document.documentElement;
  const estilo = document.createElement("style");
  estilo.textContent = ".solo-prueba{display:none!important}html.modo-prueba .solo-prueba{display:revert!important}html.modo-prueba .solo-real{display:none!important}";
  document.head.appendChild(estilo);
  fetch("/api/modo", { credentials: "same-origin" })
    .then(r => (r.ok ? r.json() : null))
    .then(d => { if (d && d.prueba === true) raiz.classList.add("modo-prueba"); })
    .catch(() => {});
})();
