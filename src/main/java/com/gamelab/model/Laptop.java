package com.gamelab.model;

import java.sql.ResultSet;
import java.sql.SQLException;

/** Fila de la tabla laptops. Se serializa a JSON con los mismos nombres que espera el frontend. */
public record Laptop(
    String id, String marca, String modelo, String serie, int precio,
    String cpu, int nucleos, double turbo, int npu,
    String gpu, int vram, int tgp,
    int ram, String ramTipo, double ssd,
    double pantalla, String resolucion, String panel, int hz, int brillo,
    double peso, double grosor, double bateria,
    String so, String puertos, String refrigeracion, String teclado, String color, String chasis, String wifi,
    String temaA, String temaB, boolean destacado, int lanzamiento
) {
    /**
     * Se conserva por comodidad, pero la creacion real la hace el FACTORY METHOD
     * FabricaDesdeBD, que a su vez usa el BUILDER (LaptopBuilder).
     */
    public static Laptop from(ResultSet r) throws SQLException {
        return new Laptop(
            r.getString("id"), r.getString("marca"), r.getString("modelo"), r.getString("serie"), r.getInt("precio"),
            r.getString("cpu"), r.getInt("nucleos"), r.getDouble("turbo"), r.getInt("npu"),
            r.getString("gpu"), r.getInt("vram"), r.getInt("tgp"),
            r.getInt("ram"), r.getString("ram_tipo"), r.getDouble("ssd"),
            r.getDouble("pantalla"), r.getString("resolucion"), r.getString("panel"), r.getInt("hz"), r.getInt("brillo"),
            r.getDouble("peso"), r.getDouble("grosor"), r.getDouble("bateria"),
            r.getString("so"), r.getString("puertos"), r.getString("refrigeracion"), r.getString("teclado"),
            r.getString("color"), r.getString("chasis"), r.getString("wifi"),
            r.getString("tema_a"), r.getString("tema_b"), r.getBoolean("destacado"), r.getInt("lanzamiento")
        );
    }

    public String toJson() {
        return "{"
            + s("id", id) + s("marca", marca) + s("modelo", modelo) + s("serie", serie) + n("precio", precio)
            + s("cpu", cpu) + n("nucleos", nucleos) + n("turbo", turbo) + n("npu", npu)
            + s("gpu", gpu) + n("vram", vram) + n("tgp", tgp)
            + n("ram", ram) + s("ramTipo", ramTipo) + n("ssd", ssd)
            + n("pantalla", pantalla) + s("resolucion", resolucion) + s("panel", panel) + n("hz", hz) + n("brillo", brillo)
            + n("peso", peso) + n("grosor", grosor) + n("bateria", bateria)
            + s("so", so) + s("puertos", puertos) + s("refrigeracion", refrigeracion) + s("teclado", teclado)
            + s("color", color) + s("chasis", chasis) + s("wifi", wifi)
            + "\"tema\":[\"" + Json.esc(temaA) + "\",\"" + Json.esc(temaB) + "\"],"
            + "\"destacado\":" + destacado + ","
            + "\"lanzamiento\":" + lanzamiento
            + "}";
    }

    private static String s(String k, String v) { return "\"" + k + "\":\"" + Json.esc(v) + "\","; }
    private static String n(String k, double v) { return "\"" + k + "\":" + (v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v)) + ","; }
}
