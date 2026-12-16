package com.tms.scanner;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * 上方兩個 WebView 疊在一起:
 *  - scanner:載入 App 內建的掃描頁(https://appassets.androidplatform.net,屬安全來源,可用相機)
 *  - tms:載入使用者設定的 TMS 網址(Cookie 會保留,登入一次即可)
 * 掃描頁按「填入 TMS」時,切到 TMS 畫面並注入 filler_inject.js 填寫 Item/PO/D/C/QTY。
 */
public class MainActivity extends Activity {
    private static final String HOME = "https://appassets.androidplatform.net/assets/index.html";
    private static final String ASSET_HOST = "appassets.androidplatform.net";
    private static final int REQ_CAM = 100;

    private WebView scanner;
    private WebView tms;
    private SharedPreferences prefs;
    private PermissionRequest pendingPerm;
    private String fillerJs = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("cfg", MODE_PRIVATE);
        fillerJs = readAsset("filler_inject.js");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        FrameLayout content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        scanner = buildScanner();
        tms = buildTms();
        content.addView(scanner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(tms, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tms.setVisibility(View.GONE);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(0xFF37474F);
        bar.addView(barButton("掃描", new View.OnClickListener() {
            @Override public void onClick(View v) { showScanner(); }
        }));
        bar.addView(barButton("TMS", new View.OnClickListener() {
            @Override public void onClick(View v) { showTms(); }
        }));
        bar.addView(barButton("重新整理 TMS", new View.OnClickListener() {
            @Override public void onClick(View v) { if (tms.getUrl() != null) tms.reload(); }
        }));
        bar.addView(barButton("設定 TMS 網址", new View.OnClickListener() {
            @Override public void onClick(View v) { askUrl(false); }
        }));
        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);

        if (!hasCam() && Build.VERSION.SDK_INT >= 23) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAM);
        }
        scanner.clearCache(true);
        scanner.loadUrl(HOME);
    }

    private Button barButton(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(16f);
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return b;
    }

    private boolean hasCam() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    private String readAsset(String name) {
        try {
            InputStream in = getAssets().open(name);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    /** JS 的 alert/confirm 在 WebView 預設不會顯示,這裡接成對話框。 */
    private class Chrome extends WebChromeClient {
        @Override
        public boolean onJsAlert(WebView view, String url, String message, final JsResult result) {
            new AlertDialog.Builder(MainActivity.this)
                    .setMessage(message)
                    .setCancelable(false)
                    .setPositiveButton("確定", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int i) { result.confirm(); }
                    }).show();
            return true;
        }

        @Override
        public boolean onJsConfirm(WebView view, String url, String message, final JsResult result) {
            new AlertDialog.Builder(MainActivity.this)
                    .setMessage(message)
                    .setCancelable(false)
                    .setPositiveButton("確定", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int i) { result.confirm(); }
                    })
                    .setNegativeButton("取消", new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(android.content.DialogInterface d, int i) { result.cancel(); }
                    }).show();
            return true;
        }

        @Override
        public void onPermissionRequest(final PermissionRequest request) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    // 只讓 App 內建掃描頁使用相機
                    if (!ASSET_HOST.equals(request.getOrigin().getHost())) { request.deny(); return; }
                    if (hasCam()) {
                        request.grant(request.getResources());
                    } else if (Build.VERSION.SDK_INT >= 23) {
                        pendingPerm = request;
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAM);
                    } else {
                        request.deny();
                    }
                }
            });
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_CAM && pendingPerm != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                pendingPerm.grant(pendingPerm.getResources());
            } else {
                pendingPerm.deny();
                Toast.makeText(this, "未允許相機,無法掃描", Toast.LENGTH_LONG).show();
            }
            pendingPerm = null;
        }
    }

    private WebView buildScanner() {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();
        w.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }
        });
        w.setWebChromeClient(new Chrome());
        w.addJavascriptInterface(new Bridge(), "Android"); // 只掛在內建掃描頁,不掛在 TMS
        return w;
    }

    private WebView buildTms() {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(w, true);
        w.setWebViewClient(new WebViewClient());
        w.setWebChromeClient(new Chrome());
        return w;
    }

    private void showScanner() {
        tms.setVisibility(View.GONE);
        scanner.setVisibility(View.VISIBLE);
    }

    /** @return 是否已切到 TMS 畫面(尚未設定網址時會先跳出設定視窗) */
    private boolean showTms() {
        String u = prefs.getString("tms_url", "");
        if (u.length() == 0) {
            askUrl(true);
            return false;
        }
        if (tms.getUrl() == null) tms.loadUrl(u);
        // 離開掃描頁前關閉相機
        scanner.evaluateJavascript("if(window.stopCam&&S.stream)stopCam();", null);
        scanner.setVisibility(View.GONE);
        tms.setVisibility(View.VISIBLE);
        return true;
    }

    private void askUrl(final boolean thenShow) {
        final EditText et = new EditText(this);
        et.setHint("https://TMS 網址");
        et.setText(prefs.getString("tms_url", ""));
        et.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("TMS 網址")
                .setView(et)
                .setPositiveButton("儲存", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int i) {
                        String u = et.getText().toString().trim();
                        if (u.length() > 0 && !u.startsWith("http://") && !u.startsWith("https://")) {
                            u = "https://" + u;
                        }
                        prefs.edit().putString("tms_url", u).apply();
                        if (u.length() > 0) {
                            tms.loadUrl(u);
                            if (thenShow) showTms();
                        }
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 提供給內建掃描頁呼叫(window.Android.fill)。 */
    private class Bridge {
        @JavascriptInterface
        public void fill(final String json) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (!showTms()) return;
                    tms.evaluateJavascript(fillerJs + "\n;window.__tmsFill(" + json + ");", null);
                }
            });
        }

        /** 回傳 App 版本(顯示在標題,方便確認是不是最新版)。 */
        @JavascriptInterface
        public String version() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) {
                return "";
            }
        }

        /** 關閉 App:結束所有畫面並從最近使用清單移除。 */
        @JavascriptInterface
        public void exitApp() {
            runOnUiThread(() -> {
                try { scanner.stopLoading(); tms.stopLoading(); } catch (Exception ignored) {}
                finishAndRemoveTask();
            });
        }

        /** 匯出檔案(Excel)到「下載」資料夾。 */
        @JavascriptInterface
        public void saveFile(final String name, final String base64, final String mime) {
            String msg;
            try {
                byte[] data = Base64.decode(base64, Base64.DEFAULT);
                String where;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                    v.put(MediaStore.Downloads.MIME_TYPE, mime);
                    v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    OutputStream o = getContentResolver().openOutputStream(u);
                    o.write(data);
                    o.close();
                    where = "「下載」資料夾";
                } else {
                    File f = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name);
                    FileOutputStream o = new FileOutputStream(f);
                    o.write(data);
                    o.close();
                    where = f.getAbsolutePath();
                }
                msg = "已匯出:" + name + "\n位置:" + where;
            } catch (Exception e) {
                msg = "匯出失敗:" + e.getMessage();
            }
            final String m = msg;
            runOnUiThread(new Runnable() {
                @Override public void run() { Toast.makeText(MainActivity.this, m, Toast.LENGTH_LONG).show(); }
            });
        }
    }

    @Override
    public void onBackPressed() {
        if (tms.getVisibility() == View.VISIBLE) {
            if (tms.canGoBack()) tms.goBack(); else showScanner();
        } else {
            super.onBackPressed();
        }
    }
}
