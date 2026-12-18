package com.cartographic.erp;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * Cartographic ERP (prueba): abre el ERP de un solo archivo (assets/erp.html)
 * dentro de un WebView. Los datos se guardan en el teléfono.
 */
public class MainActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final String INICIO = "https://" + HOST + "/assets/erp.html";
    private static final int REQ_ARCHIVO = 41;

    private WebView web;
    private ValueCallback<Uri[]> archivoCb;

    /** Convierte las descargas (blob o data) del ERP y de sus módulos en archivos en Descargas. */
    private static final String JS_DESCARGAS =
        "(function(){if(window.__cgApk)return;window.__cgApk=1;"
        + "function guardar(a,w){var h=a.href,n=a.getAttribute('download')||'archivo';"
        + "w.fetch(h).then(function(r){return r.blob()}).then(function(b){var f=new w.FileReader();"
        + "f.onload=function(){var s=String(f.result);AndroidERP.guardar(s.substring(s.indexOf(',')+1),n,b.type||'application/octet-stream')};f.readAsDataURL(b)})"
        + ".catch(function(e){AndroidERP.aviso('No se pudo descargar: '+e)})}"
        + "function engancha(w){try{if(!w||w.__cgApkH)return;w.__cgApkH=1;"
        + "var c=w.HTMLAnchorElement.prototype.click;"
        + "w.HTMLAnchorElement.prototype.click=function(){if(this.hasAttribute('download')&&/^(blob|data):/.test(this.href)){guardar(this,w);return}return c.call(this)};"
        + "w.document.addEventListener('click',function(e){var a=e.target&&e.target.closest&&e.target.closest('a[download]');"
        + "if(a&&/^(blob|data):/.test(a.href)){e.preventDefault();guardar(a,w)}},true);"
        + "w.print=function(){AndroidERP.aviso('Imprimir no está disponible en la app de prueba; usa la versión web.')};"
        + "}catch(e){}}"
        + "engancha(window);setInterval(function(){var f=document.querySelectorAll('iframe');"
        + "for(var i=0;i<f.length;i++){try{engancha(f[i].contentWindow)}catch(e){}}},800)})();";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        final WebViewAssetLoader cargador = new WebViewAssetLoader.Builder()
            .setDomain(HOST)
            .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
            .build();

        web.addJavascriptInterface(new Puente(), "AndroidERP");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return cargador.shouldInterceptRequest(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                String esq = u.getScheme();
                if ("http".equals(esq) || "https".equals(esq) || "mailto".equals(esq) || "tel".equals(esq)) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* sin app para abrirlo */ }
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                v.evaluateJavascript(JS_DESCARGAS, null);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (archivoCb != null) archivoCb.onReceiveValue(null);
                archivoCb = cb;
                Intent i = p.createIntent();
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                i.setType("*/*");
                try {
                    startActivityForResult(i, REQ_ARCHIVO);
                } catch (Exception e) {
                    archivoCb = null;
                    Toast.makeText(MainActivity.this, "No hay una app para elegir archivos", Toast.LENGTH_LONG).show();
                    return false;
                }
                return true;
            }
        });

        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl(INICIO);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_ARCHIVO || archivoCb == null) return;
        Uri[] r = null;
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                r = new Uri[n];
                for (int k = 0; k < n; k++) r[k] = data.getClipData().getItemAt(k).getUri();
            } else if (data.getData() != null) {
                r = new Uri[]{data.getData()};
            }
        }
        archivoCb.onReceiveValue(r);
        archivoCb = null;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    /** Funciones que el ERP puede llamar desde JavaScript. */
    private class Puente {
        @JavascriptInterface
        public void guardar(String base64, String nombre, String tipo) {
            try {
                byte[] datos = Base64.decode(base64, Base64.DEFAULT);
                String limpio = nombre.replaceAll("[\\\\/:*?\"<>|]", "_");
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.Downloads.DISPLAY_NAME, limpio);
                    cv.put(MediaStore.Downloads.MIME_TYPE, tipo);
                    cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Cartographic ERP");
                    Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (u == null) throw new Exception("sin acceso a Descargas");
                    try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(datos); }
                    aviso("Guardado en Descargas/Cartographic ERP: " + limpio);
                } else {
                    File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    File f = new File(dir, limpio);
                    try (FileOutputStream o = new FileOutputStream(f)) { o.write(datos); }
                    aviso("Guardado en " + f.getAbsolutePath());
                }
            } catch (Exception e) {
                aviso("No se pudo guardar el archivo: " + e.getMessage());
            }
        }

        @JavascriptInterface
        public void aviso(final String texto) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, texto, Toast.LENGTH_LONG).show());
        }
    }
}
