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
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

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
        // Microsoft Forms (evaluaciones de Santander) necesita sus cookies para responder dentro del portal
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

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
        web.addJavascriptInterface(new Huella(), "AcademiaHuella");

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

    /* ================= Acceso con huella o rostro =================
     * La huella o la cara se comprueban en el propio móvil: la app nunca las ve ni las envía.
     * Lo único que se guarda (cifrado con una clave del móvil) es el DNI del agente; al entrar con huella
     * la app lo pasa al portal, que lo valida igual que siempre contra la base de datos de agentes. */
    private static final String ALIAS = "academia_huella";
    private boolean huellaEnCurso = false;

    private interface Hecho { void listo(boolean ok, String error); }

    private class Huella {
        @JavascriptInterface public boolean disponible() { return huellaDisponible(); }
        /* Administrador principal: su clave se guarda cifrada en el móvil y se envía al servidor, que la comprueba como siempre */
        @JavascriptInterface public boolean guardadoAdmin() { return prefs().contains("dato_admin"); }
        @JavascriptInterface public void quitarAdmin() { prefs().edit().remove("dato_admin").apply(); }
        @JavascriptInterface public void activarAdmin(final String claveAdm) {
            runOnUiThread(() -> pedirHuella("Activar acceso de administrador con huella", (ok, error) -> {
                if (!ok) { responder("activarAdmin", false, null, error); return; }
                try { prefs().edit().putString("dato_admin", cifrar(claveAdm)).apply(); responder("activarAdmin", true, null, null); }
                catch (Exception e) { responder("activarAdmin", false, null, "No se pudo activar en este móvil."); }
            }));
        }
        @JavascriptInterface public void entrarAdmin() {
            runOnUiThread(() -> {
                final String dato = prefs().getString("dato_admin", null);
                if (dato == null) { responder("entrarAdmin", false, null, "No hay huella de administrador activada en este móvil."); return; }
                pedirHuella("Entrar al panel de administración", (ok, error) -> {
                    if (!ok) { responder("entrarAdmin", false, null, error); return; }
                    try { responder("entrarAdmin", true, descifrar(dato), null); }
                    catch (Exception e) { prefs().edit().remove("dato_admin").apply(); responder("entrarAdmin", false, null, "Vuelve a entrar con tu clave y activa de nuevo la huella."); }
                });
            });
        }
        /* Capturas de pantalla: solo se permiten mientras el administrador tiene abierto su panel; en el portal de agentes siguen bloqueadas */
        @JavascriptInterface public void capturas(final boolean permitir) {
            runOnUiThread(() -> {
                if (permitir) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                else getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
            });
        }
        @JavascriptInterface public boolean guardado() { return prefs().contains("dato"); }
        @JavascriptInterface public void quitar() { prefs().edit().remove("dato").apply(); }
        @JavascriptInterface public void activar(final String dni) {
            runOnUiThread(() -> pedirHuella("Activar acceso con huella o rostro", (ok, error) -> {
                if (!ok) { responder("activar", false, null, error); return; }
                try { prefs().edit().putString("dato", cifrar(dni)).apply(); responder("activar", true, null, null); }
                catch (Exception e) { responder("activar", false, null, "No se pudo activar en este móvil."); }
            }));
        }
        @JavascriptInterface public void entrar() {
            runOnUiThread(() -> {
                final String dato = prefs().getString("dato", null);
                if (dato == null) { responder("entrar", false, null, "No hay ninguna huella activada en este móvil."); return; }
                pedirHuella("Entrar a la Academia", (ok, error) -> {
                    if (!ok) { responder("entrar", false, null, error); return; }
                    try { responder("entrar", true, descifrar(dato), null); }
                    catch (Exception e) { prefs().edit().remove("dato").apply(); responder("entrar", false, null, "Vuelve a ingresar con tu DNI y activa de nuevo la huella."); }
                });
            });
        }
    }

    private SharedPreferences prefs() { return getSharedPreferences("huella", Context.MODE_PRIVATE); }

    private boolean huellaDisponible() {
        if (Build.VERSION.SDK_INT >= 29) {
            BiometricManager bm = getSystemService(BiometricManager.class);
            return bm != null && bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS;
        }
        if (Build.VERSION.SDK_INT >= 28) return getPackageManager().hasSystemFeature(PackageManager.FEATURE_FINGERPRINT);
        return false;
    }

    private void pedirHuella(String titulo, final Hecho hecho) {
        if (Build.VERSION.SDK_INT < 28) { hecho.listo(false, "Este móvil no permite el acceso con huella."); return; }
        if (huellaEnCurso) return;
        huellaEnCurso = true;
        final boolean[] dado = { false };
        final Hecho h0 = hecho;
        final Hecho hecho1 = (ok, error) -> { if (dado[0]) return; dado[0] = true; h0.listo(ok, error); };
        BiometricPrompt p = new BiometricPrompt.Builder(this)
            .setTitle(titulo)
            .setSubtitle("Usa tu huella o tu rostro")
            .setNegativeButton("Usar mi DNI", getMainExecutor(), (d, w) -> { huellaEnCurso = false; hecho1.listo(false, ""); })
            .build();
        p.authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
            @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { huellaEnCurso = false; hecho1.listo(true, null); }
            @Override public void onAuthenticationError(int codigo, CharSequence msg) {
                huellaEnCurso = false;
                boolean cancelado = codigo == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED || codigo == BiometricPrompt.BIOMETRIC_ERROR_CANCELED;
                hecho1.listo(false, cancelado ? "" : String.valueOf(msg));
            }
        });
    }

    private SecretKey clave() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if (ks.containsAlias(ALIAS)) return ((KeyStore.SecretKeyEntry) ks.getEntry(ALIAS, null)).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    private String cifrar(String texto) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, clave());
        return Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(c.doFinal(texto.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP);
    }
    private String descifrar(String dato) throws Exception {
        String[] p = dato.split(":");
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, clave(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    // Respuesta a la página: solo a la app de la Academia (nunca a otra web)
    private void responder(String op, boolean ok, String dni, String error) {
        runOnUiThread(() -> {
            try {
                String url = web.getUrl();
                if (url == null || !HOST_APP.equals(Uri.parse(url).getHost())) return;
                JSONObject j = new JSONObject();
                j.put("op", op); j.put("ok", ok);
                if (dni != null) j.put("dni", dni);
                if (error != null) j.put("error", error);
                web.evaluateJavascript("window.__huella&&window.__huella(" + j.toString() + ")", null);
            } catch (Exception e) { }
        });
    }

    private void abrirFuera(Uri u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
    }

    @Override
    protected void onStop() {
        super.onStop();
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE);
        try { web.evaluateJavascript("window.__alVolver&&window.__alVolver()", null); } catch (Exception e) { }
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
