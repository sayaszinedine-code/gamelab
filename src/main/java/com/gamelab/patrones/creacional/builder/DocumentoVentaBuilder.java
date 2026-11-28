package com.gamelab.patrones.creacional.builder;

import com.gamelab.patrones.creacional.abstractfactory.FabricaReporte;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * BUILDER concreto: proforma (cotización) y comprobante de venta en HTML imprimible.
 *
 * Cumple el MISMO contrato abstracto que ReporteTextoBuilder (iniciar → agregarFila →
 * finalizar), pero construye otra representación: un documento con membrete, datos del
 * cliente y del vendedor, tabla de equipos y total. El director (tienda/VentasRepository)
 * repite los mismos pasos que ReportesFacade y no sabe qué HTML sale al final.
 *
 * La última columna de cada fila es el subtotal en USD: el builder los va sumando para
 * escribir el total al finalizar, así el director no calcula nada de presentación.
 */
public final class DocumentoVentaBuilder extends ReporteBuilder {

    /**
     * Datos del encabezado. vence, entrega y notas pueden venir vacíos (el comprobante no vence).
     * documento ya trae su tipo ("DNI 12345678" o "RUC 20…"). Con desgloseIgv el total se
     * separa en operación gravada e IGV 18 %, como en una boleta o factura del Perú.
     */
    public record Encabezado(String tipo, String numero, String fecha, String vence, String cliente, String documento,
                             String vendedor, String entrega, String notas, boolean desgloseIgv) {}

    /** Tasa del IGV en el Perú (16 % + 2 % de impuesto de promoción municipal). */
    public static final BigDecimal IGV = new BigDecimal("0.18");

    private final Encabezado e;
    private StringBuilder html;
    private BigDecimal total;
    private boolean terminado;

    public DocumentoVentaBuilder(Encabezado encabezado) {
        this.e = encabezado;
    }

    private static String esc(String s) { return FabricaReporte.escapar(s == null ? "" : s); }

    @Override
    public void iniciar(String titulo, List<String> columnas) {
        total = BigDecimal.ZERO;
        terminado = false;
        html = new StringBuilder("<!doctype html><html lang='es'><meta charset='utf-8'><meta name='viewport' content='width=device-width'>")
            .append("<title>").append(esc(titulo)).append("</title><style>")
            .append("body{font:15px/1.5 system-ui,sans-serif;margin:0;background:#0f172a;color:#0f172a}")
            .append(".hoja{max-width:820px;margin:32px auto;background:#f5ecd7;border-radius:16px;padding:40px;box-shadow:0 20px 60px #0007}")
            .append(".membrete{display:flex;justify-content:space-between;gap:24px;border-bottom:2px solid #c59645;padding-bottom:16px}")
            .append(".marca{font:700 26px system-ui;letter-spacing:-.02em}.marca b{color:#8a6114}")
            .append(".tipo{text-align:right}.tipo h1{margin:0;font-size:20px;color:#8a6114}.tipo p{margin:2px 0;font-size:13px}")
            .append(".prueba{display:inline-block;margin-top:6px;padding:3px 10px;border-radius:999px;background:#b91c1c1a;color:#991b1b;font-weight:700;font-size:11px;letter-spacing:.06em}")
            .append(".datos{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin:20px 0}.datos div{background:#ebdfc2;border-radius:10px;padding:12px 14px}.datos .ancho{grid-column:1/-1}")
            .append(".datos small{display:block;color:#5b5340;font-size:11px;text-transform:uppercase;letter-spacing:.06em}")
            .append("table{width:100%;border-collapse:collapse;margin-top:8px}th{background:#0f172a;color:#f5ecd7;text-align:left;padding:10px;font-size:12px}")
            .append("td{padding:10px;border-bottom:1px solid #0f172a1f}td:nth-child(n+2),th:nth-child(n+2){text-align:right}")
            .append(".total{text-align:right;font-size:20px;font-weight:700;margin:18px 0 6px}.notas{font-size:12px;color:#5b5340}")
            .append(".importes{margin:16px 0 0 auto;width:min(100%,340px);border-collapse:collapse}.importes td{padding:5px 10px;border:0}.importes tr:last-child td{font-size:19px;font-weight:700;border-top:2px solid #0f172a}")
            .append(".letras{font-size:13px;margin:10px 0;padding:8px 12px;border:1px dashed #8a6114;border-radius:8px}.emisor{font-size:12px;color:#5b5340;margin:2px 0 0}")
            .append(".imprimir{margin-top:20px}.imprimir button{font:600 14px system-ui;padding:10px 18px;border-radius:10px;border:0;background:#c59645;color:#0f172a;cursor:pointer}")
            .append("@media print{body{background:#fff}.hoja{box-shadow:none;margin:0;max-width:none;border-radius:0}.imprimir{display:none}}")
            .append("</style><main class='hoja'><header class='membrete'><div class='marca'>Game<b>Lab</b><br><small style='font:400 12px system-ui'>Tienda de laptops gaming</small>")
            .append("<p class='emisor'>GameLab · Av. Arequipa 2450, Lince, Lima</p></div>")
            .append("<div class='tipo'><h1>").append(esc(e.tipo())).append("</h1><p>N.º ").append(esc(e.numero())).append("</p><p>Fecha: ").append(esc(e.fecha())).append("</p>")
            .append(e.vence() == null || e.vence().isEmpty() ? "" : "<p><strong>Válida hasta: " + esc(e.vence()) + "</strong></p>")
            .append("<span class='prueba'>DOCUMENTO INTERNO DE GAMELAB</span></div></header>")
            .append("<section class='datos'><div><small>").append(e.documento() != null && e.documento().startsWith("RUC") ? "Adquiriente" : "Cliente").append("</small>").append(esc(e.cliente())).append("<br>").append(esc(e.documento())).append("</div>")
            .append("<div><small>Atendido por</small>").append(esc(e.vendedor())).append("</div>")
            .append(e.entrega() == null || e.entrega().isEmpty() ? "" : "<div class='ancho'><small>Entrega</small>" + esc(e.entrega()) + "</div>")
            .append("</section><table><thead><tr>");
        for (String c : columnas) html.append("<th>").append(esc(c)).append("</th>");
        html.append("</tr></thead><tbody>");
    }

    @Override
    public void agregarFila(List<String> valores) {
        if (html == null || terminado) throw new IllegalStateException("Inicia el documento antes de agregar filas");
        html.append("<tr>");
        for (String v : valores) html.append("<td>").append(esc(v)).append("</td>");
        html.append("</tr>");
        total = total.add(new BigDecimal(valores.get(valores.size() - 1).replace(",", "")));
    }

    @Override
    public String finalizar() {
        if (html == null || terminado) throw new IllegalStateException("Inicia el documento antes de finalizarlo");
        terminado = true;
        html.append("</tbody></table>");
        BigDecimal importe = total.setScale(2, RoundingMode.HALF_UP);
        if (e.desgloseIgv()) {
            // Los precios de la tienda ya incluyen IGV: se separa la base imponible del impuesto.
            BigDecimal gravada = importe.divide(BigDecimal.ONE.add(IGV), 2, RoundingMode.HALF_UP);
            html.append("<table class='importes'><tr><td>Op. gravada</td><td>USD ").append(gravada.toPlainString()).append("</td></tr>")
                .append("<tr><td>IGV (18 %)</td><td>USD ").append(importe.subtract(gravada).toPlainString()).append("</td></tr>")
                .append("<tr><td>Importe total</td><td>USD ").append(importe.toPlainString()).append("</td></tr></table>")
                .append("<p class='letras'><strong>SON:</strong> ").append(esc(MontoEnLetras.dolares(importe))).append("</p>");
        } else html.append("<p class='total'>Total USD ").append(importe.toPlainString()).append("</p>");
        return html
            .append(e.notas() == null || e.notas().isEmpty() ? "" : "<p class='notas'>" + esc(e.notas()) + "</p>")
            .append("<p class='imprimir'><button onclick='print()'>Imprimir o guardar como PDF (Ctrl+P)</button></p></main></html>")
            .toString();
    }

    /** Total acumulado de las filas (sirve para comprobar que coincide con el de la base). */
    public BigDecimal total() { return total; }
}
