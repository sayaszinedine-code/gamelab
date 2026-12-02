package com.gamelab.app;

import android.net.Uri;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Navegación: GameLab dentro de la app; cualquier otro enlace (Mercado Pago, WhatsApp, mapas…) fuera. */
final class ClienteWeb extends WebViewClient {
    private final MainActivity app;

    ClienteWeb(MainActivity app) { this.app = app; }

    @Override
    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
        Uri u = req.getUrl();
        if (app.propio(u)) return false;
        app.abrirFuera(u);
        return true;
    }

    @Override
    public void onReceivedError(WebView v, WebResourceRequest req, WebResourceError error) {
        if (req.isForMainFrame()) app.sinConexion();
    }
}
