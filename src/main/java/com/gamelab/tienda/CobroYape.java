package com.gamelab.tienda;

import com.gamelab.model.Json;
import com.gamelab.notificaciones.AvisosDePago;
import com.gamelab.patrones.comportamiento.state.PedidoTienda;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Cobro real con Yape o Plin, verificado a mano (Yape no tiene API para cuentas personales).
 *
 * 1. El administrador sube su QR de Yape, su nombre y su número (tabla tienda_ajustes).
 * 2. El cliente paga desde su app y manda el número de operación (y, si quiere, la captura).
 *    El pedido pasa a POR_VERIFICAR y las unidades siguen reservadas.
 * 3. El administrador o el vendedor lo revisa en su app y pulsa Aprobar o Rechazar.
 * El STATE del pedido decide cada paso; aquí solo se guarda y se consulta.
 */
public final class CobroYape {

    private static final CobroYape INSTANCE = new CobroYape();
    public static CobroYape getInstance() { return INSTANCE; }
    private CobroYape() {}

    /** Imagen guardada: tipo MIME + bytes. */
    public record Imagen(String tipo, byte[] datos) {}

    private static final int MAX_IMAGEN = 1_500_000;
    private final TiendaRepository repo = TiendaRepository.getInstance();

    // =========================================================
    //  Ajustes del administrador
    // =========================================================
    private String ajuste(Connection c, String clave) throws SQLException {
        var r = TiendaRepository.filas(c, "SELECT valor FROM tienda_ajustes WHERE clave=?", clave);
        return r.isEmpty() ? "" : r.get(0).get("valor");
    }
    private void fijar(Connection c, String clave, String valor) throws SQLException {
        TiendaRepository.ejecutar(c, "INSERT INTO tienda_ajustes(clave,valor) VALUES(?,?) ON DUPLICATE KEY UPDATE valor=VALUES(valor)", clave, valor);
    }

    /** ¿Está listo el cobro real? Hace falta el QR y el nombre del titular; el número es opcional. */
    public boolean activo() throws SQLException {
        return repo.transaccion(c -> activo(c));
    }
    static boolean activo(Connection c) throws SQLException {
        return !INSTANCE.ajuste(c, "yape.qr").isEmpty() && !INSTANCE.ajuste(c, "yape.titular").isEmpty();
    }

    /** Lo que ve el cliente en el checkout (sin la imagen: esa sale por /api/yape/qr). */
    public String publico() throws SQLException {
        return repo.transaccion(c -> {
            String numero = ajuste(c, "yape.numero");
            boolean listo = !ajuste(c, "yape.qr").isEmpty() && !ajuste(c, "yape.titular").isEmpty();
            return "{\"activo\":" + listo + ",\"titular\":\"" + Json.esc(ajuste(c, "yape.titular")) + "\",\"numero\":\"" + Json.esc(numero)
                + "\",\"version\":\"" + Json.esc(ajuste(c, "yape.version")) + "\",\"tipoCambio\":\"" + Json.esc(tipoCambio(c)) + "\"}";
        });
    }

    /** Soles por dólar: los precios están en USD y Yape cobra en soles. Lo fija el administrador. */
    private String tipoCambio(Connection c) throws SQLException {
        String v = ajuste(c, "yape.tipoCambio");
        return v.isEmpty() ? "3.75" : v;
    }

    /** Tipo de cambio que guardó el administrador, o null si nunca lo cambió. */
    public String tipoCambio() throws SQLException {
        String v = repo.transaccion(c -> ajuste(c, "yape.tipoCambio"));
        return v.isEmpty() ? null : v;
    }

    public Imagen qr() throws SQLException {
        String v = repo.transaccion(c -> ajuste(c, "yape.qr"));
        if (v.isEmpty()) throw new IllegalArgumentException("Todavía no hay un QR de Yape");
        int i = v.indexOf(';');
        return new Imagen(v.substring(0, i), Base64.getDecoder().decode(v.substring(i + 1)));
    }

    /** Solo administración. qr llega como data URL; vacío = se conserva el anterior. desactivar=1 lo apaga. */
    public void guardarAjustes(Map<String, String> f) throws SQLException {
        if ("1".equals(f.get("desactivar"))) { repo.transaccion(c -> { fijar(c, "yape.qr", ""); return null; }); return; }
        String titular = f.getOrDefault("titular", "").strip();
        String numero = f.getOrDefault("numero", "").replaceAll("[ -]", "");
        if (!titular.matches("[\\p{L} .'-]{3,60}")) throw new IllegalArgumentException("Escribe el nombre que aparece en tu Yape (3 a 60 letras)");
        if (!numero.isEmpty() && !numero.matches("9[0-9]{8}")) throw new IllegalArgumentException("El número de Yape tiene 9 dígitos y empieza con 9 (o déjalo vacío)");
        String tc = f.getOrDefault("tipoCambio", "3.75").strip().replace(',', '.');
        if (!tc.matches("[0-9]\\.[0-9]{1,3}") || Double.parseDouble(tc) < 2.5 || Double.parseDouble(tc) > 6) throw new IllegalArgumentException("El tipo de cambio debe estar entre 2.50 y 6.00 soles por dólar");
        Imagen nueva = f.getOrDefault("qr", "").isBlank() ? null : recortarQr(desdeDataUrl(f.get("qr")));
        repo.transaccion(c -> {
            if (nueva == null && ajuste(c, "yape.qr").isEmpty()) throw new IllegalArgumentException("Sube la imagen de tu QR de Yape");
            fijar(c, "yape.titular", titular);
            fijar(c, "yape.numero", numero);
            fijar(c, "yape.tipoCambio", tc);
            if (nueva != null) {
                fijar(c, "yape.qr", nueva.tipo() + ";" + Base64.getEncoder().encodeToString(nueva.datos()));
                fijar(c, "yape.version", String.valueOf(System.currentTimeMillis()));
            }
            return null;
        });
    }

    /**
     * La imagen que comparte Yape trae el QR dentro de una tarjeta blanca sobre fondo morado,
     * con el logo y el nombre. Aquí se deja solo el código: se busca la tarjeta blanca y,
     * dentro de ella, los módulos oscuros del QR; se recorta con un margen blanco (zona de
     * silencio) y se guarda en PNG. Los píxeles no se tocan, así que el QR se sigue leyendo igual.
     * Si no se reconoce la forma (por ejemplo, un QR ya limpio o un WebP), se guarda tal cual.
     */
    static Imagen recortarQr(Imagen original) {
        try {
            var img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(original.datos()));
            if (img == null) return original;
            int w = img.getWidth(), h = img.getHeight();
            int[][] lum = new int[h][w];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y);
                lum[y][x] = (299 * ((rgb >> 16) & 255) + 587 * ((rgb >> 8) & 255) + 114 * (rgb & 255)) / 1000;
            }
            // 1. Tarjeta blanca: el tramo más largo de filas y columnas con al menos 20 % de píxeles blancos.
            int[] filas = tramo(h, y -> { int n = 0; for (int x = 0; x < w; x++) if (lum[y][x] > 215) n++; return n > w / 5; });
            if (filas[1] - filas[0] < h / 5) filas = new int[]{0, h - 1};
            final int y0 = filas[0], y1 = filas[1];
            int[] cols = tramo(w, x -> { int n = 0; for (int y = y0; y <= y1; y++) if (lum[y][x] > 215) n++; return n > (y1 - y0) / 5; });
            if (cols[1] - cols[0] < w / 5) cols = new int[]{0, w - 1};
            // 2. Dentro de la tarjeta, el cuadro que encierra los módulos oscuros del QR.
            // Se ignora un borde del 4 %: las esquinas redondeadas de la tarjeta dejan ver el fondo morado.
            int bx = (cols[1] - cols[0]) / 25, by = (y1 - y0) / 25;
            int minX = w, minY = h, maxX = -1, maxY = -1;
            for (int y = y0 + by; y <= y1 - by; y++) for (int x = cols[0] + bx; x <= cols[1] - bx; x++)
                if (lum[y][x] < 110) { minX = Math.min(minX, x); maxX = Math.max(maxX, x); minY = Math.min(minY, y); maxY = Math.max(maxY, y); }
            int lado = Math.max(maxX - minX, maxY - minY) + 1;
            if (maxX < 0 || lado < 60) return original;
            // 3. Recorte cuadrado con margen blanco.
            int margen = Math.max(12, lado / 12), total = lado + 2 * margen;
            var salida = new java.awt.image.BufferedImage(total, total, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var g = salida.createGraphics();
            g.setColor(java.awt.Color.WHITE); g.fillRect(0, 0, total, total);
            g.drawImage(img.getSubimage(minX, minY, Math.min(lado, w - minX), Math.min(lado, h - minY)), margen, margen, null);
            g.dispose();
            var bytes = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(salida, "png", bytes);
            return new Imagen("image/png", bytes.toByteArray());
        } catch (Exception e) {
            return original;
        }
    }

    /** [inicio, fin] del tramo continuo más largo de índices que cumplen la condición. */
    private static int[] tramo(int n, java.util.function.IntPredicate cumple) {
        int mejorIni = 0, mejorFin = -1, ini = -1;
        for (int i = 0; i <= n; i++) {
            if (i < n && cumple.test(i)) { if (ini < 0) ini = i; }
            else if (ini >= 0) { if (i - 1 - ini > mejorFin - mejorIni) { mejorIni = ini; mejorFin = i - 1; } ini = -1; }
        }
        return new int[]{mejorIni, mejorFin};
    }

    /** Acepta solo PNG, JPEG o WebP, comprobando los bytes y no solo lo que dice el navegador. */
    static Imagen desdeDataUrl(String dataUrl) {
        var m = java.util.regex.Pattern.compile("^data:(image/(?:png|jpeg|webp));base64,([A-Za-z0-9+/=]+)$").matcher(dataUrl.strip());
        if (!m.matches()) throw new IllegalArgumentException("La imagen debe ser PNG, JPG o WebP");
        byte[] b;
        try { b = Base64.getDecoder().decode(m.group(2)); } catch (IllegalArgumentException e) { throw new IllegalArgumentException("La imagen está dañada"); }
        if (b.length > MAX_IMAGEN) throw new IllegalArgumentException("La imagen pesa demasiado (máximo 1,5 MB)");
        boolean png = b.length > 8 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
        boolean jpg = b.length > 3 && (b[0] & 0xff) == 0xFF && (b[1] & 0xff) == 0xD8;
        boolean webp = b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[8] == 'W' && b[9] == 'E';
        String tipo = m.group(1);
        if (!(tipo.equals("image/png") && png || tipo.equals("image/jpeg") && jpg || tipo.equals("image/webp") && webp))
            throw new IllegalArgumentException("El archivo no es una imagen válida");
        return new Imagen(tipo, b);
    }

    // =========================================================
    //  Cliente: reporta el pago
    // =========================================================
    /** Al crear el pedido (misma transacción): si trae número de operación y el cobro real está activo, pasa a POR_VERIFICAR. */
    static void alCrear(Connection c, String id, Map<String, String> f) throws SQLException {
        String metodo = f.get("metodo"), operacion = f.getOrDefault("billeteraOperacion", "").strip();
        if (!("YAPE".equals(metodo) || "PLIN".equals(metodo))) return;
        boolean real = activo(c);
        if (operacion.isEmpty()) {
            if (real) throw new IllegalArgumentException("Escribe el número de operación de tu Yape o Plin");
            if (!ModoPagos.simulados()) throw new IllegalArgumentException("Yape no está disponible por ahora. Elige otro método.");
            return;   // modo prueba: sin QR configurado sigue la simulación con código de aprobación
        }
        if (!real) throw new IllegalArgumentException("El cobro con Yape no está disponible en este momento");
        registrar(c, id, metodo, operacion);
    }

    private static void registrar(Connection c, String id, String app, String operacion) throws SQLException {
        if (!operacion.matches("[0-9]{6,12}")) throw new IllegalArgumentException("El número de operación debe tener de 6 a 12 dígitos");
        // Un mismo voucher no puede pagar dos pedidos.
        if (!TiendaRepository.filas(c, "SELECT 1 FROM tienda_pagos_yape y JOIN tienda_pedidos p ON p.id=y.pedido_id WHERE y.app=? AND y.operacion=? AND y.pedido_id<>? AND y.estado<>'RECHAZADO' AND p.estado<>'CANCELADO'", app, operacion, id).isEmpty())
            throw new IllegalArgumentException("Ese número de operación ya se usó en otro pedido");
        var p = TiendaRepository.filas(c, "SELECT * FROM tienda_pedidos WHERE id=? FOR UPDATE", id).get(0);
        PedidoTienda ctx = TiendaRepository.contexto(p);
        ctx.reportarPago((app.equals("PLIN") ? "Plin" : "Yape") + ", operación " + operacion);
        TiendaRepository.guardar(c, id, ctx);
        TiendaRepository.ejecutar(c, "INSERT INTO tienda_pagos_yape(pedido_id,app,operacion) VALUES(?,?,?)", id, app, operacion);
        TiendaRepository.ejecutar(c, "UPDATE tienda_pedidos SET metodo=?,metodo_detalle=? WHERE id=?", app, "Operación •••• " + operacion.substring(operacion.length() - 4), id);
    }

    /** Tras un rechazo, el cliente vuelve a enviar el número de operación (puede cambiar de app). */
    public void reportar(String id, String u, String app, String operacion) throws SQLException {
        if (!"YAPE".equals(app) && !"PLIN".equals(app)) throw new IllegalArgumentException("Elige Yape o Plin");
        repo.transaccion(c -> {
            var p = repo.autorizado(c, id, u, false);
            if (!"YAPE".equals(p.get("metodo")) && !"PLIN".equals(p.get("metodo"))) throw new IllegalArgumentException("Este pedido no se paga con Yape o Plin");
            if (!activo(c)) throw new IllegalArgumentException("El cobro con Yape no está disponible en este momento");
            registrar(c, id, app, operacion.strip());
            return null;
        });
    }

    /** Captura opcional del voucher; se guarda en el último reporte del pedido. */
    public void captura(String id, String u, String dataUrl) throws SQLException {
        Imagen img = desdeDataUrl(dataUrl);
        repo.transaccion(c -> {
            repo.autorizado(c, id, u, false);
            int n = TiendaRepository.ejecutar(c, "UPDATE tienda_pagos_yape SET captura=?,captura_tipo=? WHERE pedido_id=? AND estado='POR_VERIFICAR' ORDER BY id DESC LIMIT 1", img.datos(), img.tipo(), id);
            if (n == 0) throw new IllegalArgumentException("Este pedido no tiene un pago por verificar");
            return null;
        });
    }

    public Imagen verCaptura(int pagoId, String u, boolean personal) throws SQLException {
        return repo.transaccion(c -> {
            var r = TiendaRepository.filas(c, "SELECT pedido_id,COALESCE(captura_tipo,'') captura_tipo FROM tienda_pagos_yape WHERE id=?", pagoId);
            if (r.isEmpty() || r.get(0).get("captura_tipo").isEmpty()) throw new IllegalArgumentException("Este pago no tiene captura");
            repo.autorizado(c, r.get(0).get("pedido_id"), u, personal);
            try (var s = c.prepareStatement("SELECT captura FROM tienda_pagos_yape WHERE id=?")) {
                s.setInt(1, pagoId);
                try (var rs = s.executeQuery()) { rs.next(); return new Imagen(r.get(0).get("captura_tipo"), rs.getBytes(1)); }
            }
        });
    }

    // =========================================================
    //  Personal: verificar
    // =========================================================
    public String pendientes() throws SQLException {
        return repo.transaccion(c -> "{\"items\":" + TiendaRepository.json(TiendaRepository.filas(c,
            "SELECT y.id pago_id,p.id,COALESCE(p.numero,'') numero,p.nombre,COALESCE(p.dni,'') dni,p.telefono,p.total,y.app,y.operacion,y.creado,"
          + "IF(y.captura IS NULL,'0','1') captura FROM tienda_pagos_yape y JOIN tienda_pedidos p ON p.id=y.pedido_id "
          + "WHERE y.estado='POR_VERIFICAR' AND p.estado='POR_VERIFICAR' ORDER BY y.creado")) + "}");
    }

    public int contarPendientes() throws SQLException {
        return repo.transaccion(c -> Integer.parseInt(TiendaRepository.filas(c,
            "SELECT COUNT(*) n FROM tienda_pagos_yape y JOIN tienda_pedidos p ON p.id=y.pedido_id WHERE y.estado='POR_VERIFICAR' AND p.estado='POR_VERIFICAR'").get(0).get("n")));
    }

    /** Aprobar o rechazar con un clic. El motivo solo se pide al rechazar. */
    public void verificar(String id, String u, boolean aprobado, String motivo) throws SQLException {
        String razon = motivo == null ? "" : motivo.strip();
        if (!aprobado && (razon.length() < 4 || razon.length() > 160)) throw new IllegalArgumentException("Escribe el motivo del rechazo (4 a 160 caracteres)");
        Map<String, String> aviso = repo.transaccion(c -> {
            var p = repo.autorizado(c, id, u, true);
            PedidoTienda ctx = TiendaRepository.contexto(p);
            ctx.verificarPago(aprobado, razon);
            TiendaRepository.guardar(c, id, ctx);
            TiendaRepository.ejecutar(c, "UPDATE tienda_pagos_yape SET estado=?,motivo=?,revisado_por=?,revisado=NOW() WHERE pedido_id=? AND estado='POR_VERIFICAR'",
                aprobado ? "APROBADO" : "RECHAZADO", aprobado ? null : razon, u, id);
            TiendaRepository.evento(c, id, (aprobado ? "Pago verificado" : "Pago rechazado") + " por " + TiendaRepository.personalQue(c, u) + ".");
            return p;
        });
        AvisosDePago.pagoRevisado(aviso.get("correo"), aviso.get("nombre"), aviso.get("numero"), aprobado, razon);
    }

    /** Para el detalle del pedido: los reportes de pago con su resultado (sin la imagen). */
    static List<Map<String, String>> historial(Connection c, String id) throws SQLException {
        return TiendaRepository.filas(c, "SELECT id pago_id,app,operacion,estado,COALESCE(motivo,'') motivo,creado,IF(captura IS NULL,'0','1') captura FROM tienda_pagos_yape WHERE pedido_id=? ORDER BY id DESC", id);
    }
}
