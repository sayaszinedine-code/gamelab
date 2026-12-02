// Movido desde pago-qr.html para cumplir la Content-Security-Policy (sin scripts inline).
(() => {
    'use strict';
    const ref = new URLSearchParams(location.search).get('ref') || '';
    const $ = s => document.querySelector(s);
    const mensaje = t => { $('#qrMensaje').textContent = t; };
    fetch('/api/qr-local?ref=' + encodeURIComponent(ref)).then(r => r.json().then(d => ({ ok: r.ok, d }))).then(({ ok, d }) => {
      if (!ok) { $('#qrDescripcion').textContent = 'QR no disponible'; mensaje(d.error); return; }
      $('#qrDescripcion').textContent = d.descripcion;
      const soles = new Intl.NumberFormat('es-PE', { style: 'currency', currency: 'PEN' }).format(Number(d.monto));
      $('#qrMonto').textContent = soles;
      $('#qrAcciones').querySelector('[data-resultado="aprobar"]').textContent = 'Pagar ' + soles;
      if (d.estado === 'PENDIENTE') $('#qrAcciones').hidden = false; else mensaje('Este QR ya se usó.');
    }).catch(() => mensaje('No se pudo conectar con GameLab.'));
    $('#qrAcciones').addEventListener('click', async e => {
      const b = e.target.closest('button'); if (!b) return;
      $('#qrAcciones').querySelectorAll('button').forEach(x => { x.disabled = true; });
      try {
        const r = await fetch('/api/qr-local', { method: 'POST', body: new URLSearchParams({ ref, resultado: b.dataset.resultado }) });
        const d = await r.json(); if (!r.ok) throw Error(d.error);
        $('#qrAcciones').hidden = true;
        mensaje(b.dataset.resultado === 'aprobar' ? '✓ Pago aprobado. Ya puedes volver a GameLab.' : 'Pago rechazado. Vuelve a GameLab para reintentar.');
      } catch (err) { mensaje(err.message || 'No se pudo registrar el pago.'); }
    });
  })();
