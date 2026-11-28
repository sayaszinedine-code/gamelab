package com.gamelab.patrones.creacional.builder;

import com.gamelab.model.Laptop;

/**
 * PATRÓN BUILDER  (familia: creacional)
 *
 * Problema: Laptop tiene 34 campos. Crearla con "new Laptop(a, b, c, … 34 valores)"
 * es ilegible y es facilísimo intercambiar dos parámetros del mismo tipo sin que el
 * compilador avise (por ejemplo `ram` y `tgp`, los dos int).
 *
 * Solución: construir el objeto paso a paso con métodos encadenables y valores por
 * defecto sensatos; build() entrega el producto ya terminado e inmutable.
 *
 *   Laptop l = LaptopBuilder.nueva()
 *                  .id("msi-katana").marca("MSI").modelo("Katana 15")
 *                  .precio(1299).gpu("RTX 5060", 8, 115)
 *                  .build();
 */
public class LaptopBuilder {

    private String id = "", marca = "", modelo = "", serie = "—";
    private int precio = 0;
    private String cpu = "—";
    private int nucleos = 8;
    private double turbo = 4.5;
    private int npu = 0;
    private String gpu = "—";
    private int vram = 8, tgp = 100, ram = 16;
    private String ramTipo = "DDR5-5600";
    private double ssd = 1, pantalla = 16;
    private String resolucion = "1920 × 1080 (FHD)", panel = "IPS";
    private int hz = 144, brillo = 300;
    private double peso = 2.2, grosor = 22, bateria = 70;
    private String so = "Windows 11 Home";
    private String puertos = "USB-C, USB-A, HDMI 2.1, 3.5 mm";
    private String refrigeracion = "Doble ventilador";
    private String teclado = "Retroiluminado";
    private String color = "Negro", chasis = "Aluminio";
    private String wifi = "Wi-Fi 6E + Bluetooth 5.3";
    private String temaA = "#f2c14e", temaB = "#0b1a3a";
    private boolean destacado = false;
    private int lanzamiento = 2026;

    /** Punto de partida legible: LaptopBuilder.nueva() */
    public static LaptopBuilder nueva() {
        return new LaptopBuilder();
    }

    // ---- identificación -------------------------------------------------
    public LaptopBuilder id(String v)      { this.id = v == null ? "" : v.trim().toLowerCase(); return this; }
    public LaptopBuilder marca(String v)   { this.marca = v; return this; }
    public LaptopBuilder modelo(String v)  { this.modelo = v; return this; }
    public LaptopBuilder serie(String v)   { this.serie = v; return this; }
    public LaptopBuilder precio(int v)     { this.precio = v; return this; }
    public LaptopBuilder lanzamiento(int v){ this.lanzamiento = v; return this; }
    public LaptopBuilder destacado(boolean v) { this.destacado = v; return this; }

    // ---- procesador y gráficos -------------------------------------------
    public LaptopBuilder cpu(String nombre, int nucleos, double turbo, int npu) {
        this.cpu = nombre; this.nucleos = nucleos; this.turbo = turbo; this.npu = npu; return this;
    }
    public LaptopBuilder gpu(String nombre, int vram, int tgp) {
        this.gpu = nombre; this.vram = vram; this.tgp = tgp; return this;
    }

    // ---- memoria y pantalla ----------------------------------------------
    public LaptopBuilder memoria(int ram, String tipo, double ssdTb) {
        this.ram = ram; this.ramTipo = tipo; this.ssd = ssdTb; return this;
    }
    public LaptopBuilder pantalla(double pulgadas, String resolucion, String panel, int hz, int brillo) {
        this.pantalla = pulgadas; this.resolucion = resolucion; this.panel = panel;
        this.hz = hz; this.brillo = brillo; return this;
    }

    // ---- chasis y conectividad -------------------------------------------
    public LaptopBuilder chasis(double peso, double grosor, String material, String color) {
        this.peso = peso; this.grosor = grosor; this.chasis = material; this.color = color; return this;
    }
    public LaptopBuilder bateria(double wh)          { this.bateria = wh; return this; }
    public LaptopBuilder so(String v)                { this.so = v; return this; }
    public LaptopBuilder puertos(String v)           { this.puertos = v; return this; }
    public LaptopBuilder refrigeracion(String v)     { this.refrigeracion = v; return this; }
    public LaptopBuilder teclado(String v)           { this.teclado = v; return this; }
    public LaptopBuilder wifi(String v)              { this.wifi = v; return this; }
    public LaptopBuilder tema(String a, String b)    { this.temaA = a; this.temaB = b; return this; }

    /** Entrega el producto terminado. */
    public Laptop build() {
        return new Laptop(id, marca, modelo, serie, precio,
                cpu, nucleos, turbo, npu,
                gpu, vram, tgp,
                ram, ramTipo, ssd,
                pantalla, resolucion, panel, hz, brillo,
                peso, grosor, bateria,
                so, puertos, refrigeracion, teclado, color, chasis, wifi,
                temaA, temaB, destacado, lanzamiento);
    }
}
