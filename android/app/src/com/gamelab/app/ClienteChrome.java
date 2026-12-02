package com.gamelab.app;

import android.net.Uri;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebView;

/** Selector de archivos para los <input type="file"> de la web (captura del pago con Yape). */
final class ClienteChrome extends WebChromeClient {
    private final MainActivity app;

    ClienteChrome(MainActivity app) { this.app = app; }

    @Override
    public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
        return app.elegirArchivo(callback, params);
    }
}
