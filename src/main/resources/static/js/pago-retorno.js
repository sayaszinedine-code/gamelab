// Movido desde pago-retorno.html para cumplir la Content-Security-Policy (sin scripts inline).
(() => {
      const id = new URLSearchParams(location.search).get("pedido") || "";
      location.replace(/^[0-9a-f-]{36}$/.test(id) ? "/#/pedido/" + id : "/#/pedidos");
    })();
