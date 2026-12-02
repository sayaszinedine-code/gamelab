package com.gamelab.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;

/**
 * App Android de GameLab: muestra la tienda web (la misma de la PWA) en un WebView.
 * - Solo navega dentro del dominio de GameLab; Mercado Pago, WhatsApp, mapas, etc. se abren fuera.
 * - Permite subir la captura del Yape (selector de archivos).
 * - Sin conexión muestra un aviso con «Reintentar».
 */
public class MainActivity extends Activity {

    private static final int ELEGIR_ARCHIVO = 1;
    private WebView web;
    private Uri inicio;
    private ValueCallback<Uri[]> archivoPendiente;

    /** Lo llama ClienteChrome cuando la web pide un archivo (captura del Yape). */
    boolean elegirArchivo(ValueCallback<Uri[]> callback, WebChromeClient.FileChooserParams params) {
        if (archivoPendiente != null) archivoPendiente.onReceiveValue(null);
        archivoPendiente = callback;
        try {
            startActivityForResult(params.createIntent(), ELEGIR_ARCHIVO);
            return true;
        } catch (ActivityNotFoundException e) {
            archivoPendiente = null;
            return false;
        }
    }

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        inicio = Uri.parse(getString(R.string.url_inicio));
        web = new WebView(this);
        web.setBackgroundColor(0xFF0A1122);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportMultipleWindows(false);
        s.setUserAgentString(s.getUserAgentString() + " GameLabApp/1.0");
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);

        // Clases con nombre (no anónimas): el d8 8.2.2 del SDK instalado falla con clases anónimas.
        web.setWebViewClient(new ClienteWeb(this));
        web.setWebChromeClient(new ClienteChrome(this));

        if (estado != null) web.restoreState(estado);
        else web.loadUrl(inicio.toString());
    }

    boolean propio(Uri u) {
        String esquema = u.getScheme();
        return ("https".equals(esquema) || "http".equals(esquema)) && inicio.getHost() != null && inicio.getHost().equalsIgnoreCase(u.getHost());
    }

    void abrirFuera(Uri u) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u));
        } catch (ActivityNotFoundException ignorada) {
            // Ninguna app puede abrir ese enlace: se ignora.
        }
    }

    void sinConexion() {
        String html = "<!doctype html><html lang='es'><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#0a1122;color:#e8edf5;font-family:sans-serif;text-align:center}"
            + "p{color:#b4c0cf;line-height:1.5;padding:0 24px}a{display:inline-block;margin-top:16px;padding:14px 28px;border-radius:12px;"
            + "background:#e9c46a;color:#0a1122;font-weight:700;text-decoration:none}</style></head><body><div>"
            + "<h1>Sin conexión</h1><p>No pudimos conectar con GameLab. Revisa tu internet y vuelve a intentarlo.</p>"
            + "<a href='" + inicio + "'>Reintentar</a></div></body></html>";
        web.loadDataWithBaseURL(null, html, "text/html", "utf-8", null);
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        if (codigo == ELEGIR_ARCHIVO && archivoPendiente != null) {
            archivoPendiente.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultado, datos));
            archivoPendiente = null;
            return;
        }
        super.onActivityResult(codigo, resultado, datos);
    }

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle estado) {
        super.onSaveInstanceState(estado);
        web.saveState(estado);
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();   // la sesión sigue al volver a abrir la app
    }
}
