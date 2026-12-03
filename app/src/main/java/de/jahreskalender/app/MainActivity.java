package de.jahreskalender.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintManager;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.window.OnBackInvokedDispatcher;

import java.io.OutputStream;

/**
 * Jahreskalender als Android-App.
 * Die App ist eine Hülle um die Web-App (PWA) auf GitHub Pages:
 * Updates der Web-App kommen dadurch automatisch, ohne neue APK.
 * Zusätzlich kann die App Dateien (PDF, Sicherung) in "Download/Jahreskalender" speichern,
 * drucken und Dateien für den Import auswählen.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "https://herbigithubgpt.github.io/Jahreskalender/";
    private static final String HOST = "herbigithubgpt.github.io";
    private static final String PATH = "/Jahreskalender";
    private static final String OFFLINE_URL = "file:///android_asset/offline.html";
    private static final int FILE_CHOOSER = 1;

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Rahmen, der Statusleiste und Navigationsleiste freihält (Android 15 zeichnet sonst darunter)
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#1F4E79"));
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets in = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
                l = in.left; t = in.top; r = in.right; b = in.bottom;
            } else {
                l = insets.getSystemWindowInsetLeft(); t = insets.getSystemWindowInsetTop();
                r = insets.getSystemWindowInsetRight(); b = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(l, t, r, b);
            return insets;
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // localStorage: hier liegen die Kalenderdaten
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setBuiltInZoomControls(true);        // Jahresansicht mit zwei Fingern zoomen
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setUserAgentString(s.getUserAgentString() + " JahreskalenderApp/1.0");

        web.addJavascriptInterface(new Bridge(), "AndroidApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                String path = u.getPath() == null ? "" : u.getPath();
                if (HOST.equalsIgnoreCase(u.getHost()) && path.startsWith(PATH)) return false;
                // fremde Links im normalen Browser öffnen
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException ignored) { }
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) view.loadUrl(OFFLINE_URL);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            // Dateiauswahl für "Daten importieren"
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    Intent i = params.createIntent();
                    i.setType("*/*");
                    startActivityForResult(i, FILE_CHOOSER);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    Toast.makeText(MainActivity.this, "Keine Dateiauswahl verfügbar", Toast.LENGTH_LONG).show();
                    return false;
                }
                return true;
            }
        });

        // Zurück-Taste ab Android 13 (bei targetSdk 36 wird onBackPressed nicht mehr aufgerufen)
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
        }

        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl(START_URL);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    // Zurück-Taste: zuerst offene Fenster in der Web-App schließen bzw. zum Kalender wechseln
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleBack();       // Android 10–12
    }

    private void handleBack() {
        web.evaluateJavascript("(window.__androidBack ? window.__androidBack() : false)", value -> {
            if (!"true".equals(value)) {
                if (web.canGoBack()) web.goBack();
                else finish();
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }

    /** Schnittstelle, die die Web-App über window.AndroidApp aufruft. */
    private class Bridge {

        @JavascriptInterface
        public String version() { return "1.0"; }

        /** Speichert eine Datei (Base64) in "Download/Jahreskalender" und öffnet PDFs danach. */
        @JavascriptInterface
        public void saveFile(String name, String mime, String base64) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Jahreskalender");
                ContentResolver cr = getContentResolver();
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) throw new Exception("Speicherort nicht verfügbar");
                try (OutputStream os = cr.openOutputStream(uri)) {
                    if (os == null) throw new Exception("Datei kann nicht geschrieben werden");
                    os.write(bytes);
                }
                runOnUiThread(() -> {
                    Toast.makeText(MainActivity.this, "Gespeichert in Download/Jahreskalender:\n" + name, Toast.LENGTH_LONG).show();
                    if (mime.startsWith("application/pdf")) {
                        Intent view = new Intent(Intent.ACTION_VIEW);
                        view.setDataAndType(uri, mime);
                        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try { startActivity(Intent.createChooser(view, "PDF öffnen mit")); }
                        catch (ActivityNotFoundException ignored) { }
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Speichern nicht möglich: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }

        /** Druckt die aktuelle Seite (z. B. Jahresliste) über den Android-Druckdienst. */
        @JavascriptInterface
        public void print(String title) {
            runOnUiThread(() -> {
                PrintManager pm = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                String t = (title == null || title.isEmpty()) ? "Jahreskalender" : title;
                PrintDocumentAdapter adapter = web.createPrintDocumentAdapter(t);
                pm.print(t, adapter, new PrintAttributes.Builder().build());
            });
        }

        /** Startseite neu laden (Knopf auf der Offline-Seite). */
        @JavascriptInterface
        public void reload() {
            runOnUiThread(() -> web.loadUrl(START_URL));
        }
    }
}
