package com.mahuaman.academia;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/**
 * App de Android de la Academia Santander.
 * Muestra el portal de capacitación y BLOQUEA las capturas y grabaciones de pantalla (FLAG_SECURE).
 * Todo el contenido sigue viniendo en vivo del portal: la app no guarda material.
 */
public class MainActivity extends Activity {
    private static final String URL_APP = "https://mahuaman-hash.github.io/academia/";
    private static final String HOST_APP = "mahuaman-hash.github.io";

    private FrameLayout raiz;
    private WebView web;
    private View pantallaCompleta;
    private WebChromeClient.CustomViewCallback salirPantallaCompleta;
    private WebChromeClient cromo;
    private ValueCallback<Uri[]> archivosElegidos;
    private static final int ELEGIR_ARCHIVO = 41;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        // Sin capturas, sin grabación de pantalla y sin vista previa en apps recientes
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(Color.parseColor("#EC0000"));

        raiz = new FrameLayout(this);
        web = new WebView(this);
        raiz.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(raiz);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);   // para leer los archivos que se eligen al subir

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!r.isForMainFrame() || HOST_APP.equals(u.getHost())) return false;
                abrirFuera(u);   // otras webs (herramientas, formularios) se abren en el navegador
                return true;
            }
        });

        cromo = new WebChromeClient() {
            // Enlaces "Abrir ↗" (pestaña nueva): se abren en el navegador del móvil
            @Override
            public boolean onCreateWindow(WebView v, boolean dialogo, boolean gesto, Message msg) {
                WebView temporal = new WebView(MainActivity.this);
                temporal.setWebViewClient(new WebViewClient() {
                    private boolean hecho = false;
                    private void abrir(WebView w, Uri u) {
                        if (hecho || u == null || "about:blank".equals(u.toString())) return;
                        hecho = true; abrirFuera(u); w.stopLoading(); w.destroy();
                    }
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView w, WebResourceRequest r) { abrir(w, r.getUrl()); return true; }
                    @Override
                    public void onPageStarted(WebView w, String url, Bitmap icono) { abrir(w, Uri.parse(url)); }
                });
                ((WebView.WebViewTransport) msg.obj).setWebView(temporal);
                msg.sendToTarget();
                return true;
            }

            // Subir archivos desde el panel: abre el selector de archivos del móvil
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (archivosElegidos != null) archivosElegidos.onReceiveValue(null);
                archivosElegidos = callback;
                try {
                    Intent elegir = params.createIntent();
                    elegir.addCategory(Intent.CATEGORY_OPENABLE);
                    startActivityForResult(Intent.createChooser(elegir, "Elegir archivo"), ELEGIR_ARCHIVO);
                } catch (Exception e) {
                    archivosElegidos = null;
                    return false;
                }
                return true;
            }

            // Videos a pantalla completa
            @Override
            public void onShowCustomView(View vista, CustomViewCallback cb) {
                if (pantallaCompleta != null) { cb.onCustomViewHidden(); return; }
                pantallaCompleta = vista; salirPantallaCompleta = cb;
                raiz.addView(vista, new FrameLayout.LayoutParams(-1, -1));
                web.setVisibility(View.GONE);
            }

            @Override
            public void onHideCustomView() {
                if (pantallaCompleta == null) return;
                raiz.removeView(pantallaCompleta); pantallaCompleta = null;
                web.setVisibility(View.VISIBLE);
                if (salirPantallaCompleta != null) salirPantallaCompleta.onCustomViewHidden();
            }
        };
        web.setWebChromeClient(cromo);

        if (estado != null) web.restoreState(estado);
        else web.loadUrl(URL_APP);
    }

    @Override
    protected void onActivityResult(int peticion, int resultado, Intent datos) {
        if (peticion == ELEGIR_ARCHIVO) {
            if (archivosElegidos != null) archivosElegidos.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultado, datos));
            archivosElegidos = null;
            return;
        }
        super.onActivityResult(peticion, resultado, datos);
    }

    private void abrirFuera(Uri u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
    }

    @Override
    public void onBackPressed() {
        if (pantallaCompleta != null) { cromo.onHideCustomView(); return; }
        if (web.canGoBack()) web.goBack(); else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle salida) {
        super.onSaveInstanceState(salida);
        web.saveState(salida);
    }
}
