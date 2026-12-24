package app.tide.player;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Shows the Tide web app (bundled in assets/www) and connects it to Android features. */
public class MainActivity extends Activity {
    static final String HOST = "appassets.androidplatform.net";
    static final String BASE = "https://" + HOST + "/";
    static final int REQ_FILES = 1, REQ_FOLDER = 2, REQ_NOTIF = 3;
    static final String AUDIO_EXT = ".*\\.(mp3|m4a|aac|flac|wav|ogg|oga|opus|webm|weba|mp4|lrc)$";

    static final String VERSION = "1.1";
    static MainActivity instance;

    WebView web;
    ValueCallback<Uri[]> fileCb;
    boolean askedNotif;
    /** Files from a picked folder, handed to the page by short token. */
    final Map<String, Uri> served = new ConcurrentHashMap<String, Uri>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        instance = this;

        web = new WebView(this);
        web.setBackgroundColor(isNight() ? 0xFF0b080d : 0xFFece5df);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);

        web.addJavascriptInterface(new Bridge(), "TideAndroid");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return serve(r.getUrl());
            }

            // Android 7+ (API 24) calls this; no @Override because the build uses the API 23 reference jar.
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { /* no browser */ }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "application/ogg", "application/octet-stream", "text/plain"});
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                try {
                    startActivityForResult(i, REQ_FILES);
                } catch (Exception e) {
                    fileCb = null;
                    return false;
                }
                return true;
            }
        });

        web.loadUrl(BASE + "index.html");
    }

    /** Serves the bundled app files, and files from a picked folder under /__file/. */
    WebResourceResponse serve(Uri u) {
        if (!HOST.equals(u.getHost())) return null;
        String p = u.getPath();
        if (p == null || p.equals("/")) p = "/index.html";
        try {
            if (p.startsWith("/__lrclib/")) return lrclib(p.substring(9), u.getEncodedQuery());
            if (p.startsWith("/__file/")) {
                Uri src = served.get(Uri.decode(p.substring(8)));
                if (src == null) return notFound();
                InputStream in = getContentResolver().openInputStream(src);
                if (in == null) return notFound();
                return new WebResourceResponse("application/octet-stream", null, in);
            }
            String name = p.substring(1);
            InputStream in = getAssets().open("www/" + name);
            String mime = mime(name);
            return new WebResourceResponse(mime, mime.startsWith("image/") ? null : "utf-8", in);
        } catch (IOException e) {
            return notFound();
        } catch (SecurityException e) {
            return notFound();
        }
    }

    /** Relays lyrics lookups to lrclib.net (only its /api/ paths), so the page needs no cross-site access. */
    WebResourceResponse lrclib(String path, String query) {
        if (!path.startsWith("/api/")) return notFound();
        HttpURLConnection c = null;
        try {
            URL url = new URL("https://lrclib.net" + path + (query == null ? "" : "?" + query));
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", "Tide/" + VERSION + " (https://github.com/kuroDAshiro/tide)");
            c.setRequestProperty("Accept", "application/json");
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) in = new ByteArrayInputStream(new byte[0]);
            Map<String, String> h = new HashMap<String, String>();
            h.put("Cache-Control", "no-store");
            String reason = c.getResponseMessage();
            return new WebResourceResponse("application/json", "utf-8", code,
                    reason == null || reason.length() == 0 ? (code == 200 ? "OK" : "Error") : reason, h, in);
        } catch (IOException e) {
            if (c != null) c.disconnect();
            WebResourceResponse r = new WebResourceResponse("application/json", "utf-8", new ByteArrayInputStream(new byte[0]));
            r.setStatusCodeAndReasonPhrase(502, "Bad Gateway");
            return r;
        }
    }

    static WebResourceResponse notFound() {
        WebResourceResponse r = new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
        r.setStatusCodeAndReasonPhrase(404, "Not Found");
        return r;
    }

    static String mime(String n) {
        n = n.toLowerCase(Locale.ROOT);
        if (n.endsWith(".html")) return "text/html";
        if (n.endsWith(".js")) return "text/javascript";
        if (n.endsWith(".css")) return "text/css";
        if (n.endsWith(".json") || n.endsWith(".webmanifest")) return "application/json";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_FILES) {
            if (fileCb == null) return;
            Uri[] out = null;
            if (res == RESULT_OK && data != null) {
                ClipData c = data.getClipData();
                if (c != null) {
                    out = new Uri[c.getItemCount()];
                    for (int i = 0; i < out.length; i++) out[i] = c.getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    out = new Uri[]{data.getData()};
                }
            }
            fileCb.onReceiveValue(out);
            fileCb = null;
        } else if (req == REQ_FOLDER) {
            if (res != RESULT_OK || data == null || data.getData() == null) {
                js("window.tideNativeFolder&&tideNativeFolder([])");
                return;
            }
            final Uri tree = data.getData();
            new Thread(new Runnable() {
                public void run() {
                    final JSONArray arr = new JSONArray();
                    try {
                        String rootId = DocumentsContract.getTreeDocumentId(tree);
                        String rootName = displayName(DocumentsContract.buildDocumentUriUsingTree(tree, rootId));
                        walk(tree, rootId, rootName == null ? "Music" : rootName, arr, 0);
                    } catch (Exception e) { /* report what was found */ }
                    runOnUiThread(new Runnable() {
                        public void run() { js("window.tideNativeFolder&&tideNativeFolder(" + arr.toString() + ")"); }
                    });
                }
            }).start();
        } else {
            super.onActivityResult(req, res, data);
        }
    }

    String displayName(Uri doc) {
        Cursor c = null;
        try {
            c = getContentResolver().query(doc, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception e) { /* ignore */ } finally { if (c != null) c.close(); }
        return null;
    }

    void walk(Uri tree, String docId, String path, JSONArray out, int depth) throws Exception {
        if (depth > 6 || out.length() >= 5000) return;
        Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
        Cursor c = getContentResolver().query(kids, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE}, null, null, null);
        if (c == null) return;
        try {
            while (c.moveToNext()) {
                String id = c.getString(0), name = c.getString(1), mime = c.getString(2);
                if (name == null) continue;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    walk(tree, id, path + "/" + name, out, depth + 1);
                } else if (name.toLowerCase(Locale.ROOT).matches(AUDIO_EXT)) {
                    String tok = Integer.toString(out.length()) + "-" + Long.toString(System.nanoTime(), 36);
                    served.put(tok, DocumentsContract.buildDocumentUriUsingTree(tree, id));
                    JSONObject o = new JSONObject();
                    o.put("t", tok);
                    o.put("n", name);
                    o.put("p", path + "/" + name);
                    out.put(o);
                }
            }
        } finally {
            c.close();
        }
    }

    boolean isNight() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        js("window.tideSystemDark&&tideSystemDark(" + isNight() + ")");
    }

    void applyBars(boolean dark) {
        int color = dark ? 0xFF0b080d : 0xFFece5df;
        getWindow().setStatusBarColor(color);
        getWindow().setNavigationBarColor(color);
        web.setBackgroundColor(color);
        View d = getWindow().getDecorView();
        int f = d.getSystemUiVisibility();
        int lightStatus = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR, lightNav = 0x10;
        f = dark ? (f & ~lightStatus) : (f | lightStatus);
        if (Build.VERSION.SDK_INT >= 26) f = dark ? (f & ~lightNav) : (f | lightNav);
        d.setSystemUiVisibility(f);
    }

    void js(String code) {
        if (web != null) web.evaluateJavascript(code, null);
    }

    /** Commands from the notification, lock screen and headphones. */
    void cmd(final String c) {
        runOnUiThread(new Runnable() {
            public void run() { js("window.tideCmd&&tideCmd('" + c + "')"); }
        });
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.tideBack&&tideBack())?1:0", new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if (!"1".equals(v)) moveTaskToBack(true);
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (instance == this) instance = null;
        stopService(new Intent(this, PlaybackService.class));
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /** Called from the page as window.TideAndroid. */
    class Bridge {
        @JavascriptInterface
        public void state(boolean playing, String title, String artist, String album, double durMs, double posMs) {
            if (playing && !askedNotif) {
                askedNotif = true;
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0) {
                    runOnUiThread(new Runnable() {
                        public void run() { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIF); }
                    });
                }
            }
            Intent i = new Intent(MainActivity.this, PlaybackService.class);
            i.setAction(PlaybackService.ACT_UPDATE);
            i.putExtra("playing", playing);
            i.putExtra("title", title);
            i.putExtra("artist", artist);
            i.putExtra("album", album);
            i.putExtra("dur", (long) durMs);
            i.putExtra("pos", (long) posMs);
            try { startService(i); } catch (Exception e) { /* not allowed right now */ }
        }

        @JavascriptInterface
        public void pickFolder() {
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER);
                    } catch (Exception e) {
                        js("window.tideNativeFolder&&tideNativeFolder([])");
                    }
                }
            });
        }

        @JavascriptInterface
        public boolean systemDark() { return isNight(); }

        @JavascriptInterface
        public void theme(final boolean dark) {
            runOnUiThread(new Runnable() {
                public void run() { if (web != null) applyBars(dark); }
            });
        }
    }
}
