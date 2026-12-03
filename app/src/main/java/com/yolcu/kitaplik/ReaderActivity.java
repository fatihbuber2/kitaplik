package com.yolcu.kitaplik;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.pdf.PdfRenderer;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/**
 * Okuma ekranı. PDF'yi PdfRenderer ile, EPUB'u WebView ile açar.
 * Gece modu, yazı boyutu ve kaldığı yeri hatırlar.
 */
public class ReaderActivity extends Activity {

    private String path;
    private boolean isPdf;
    private boolean night = false;
    private SharedPreferences prefs;

    // PDF
    private ParcelFileDescriptor pfd;
    private PdfRenderer renderer;
    private ImageView imageView;
    private int pdfIndex = 0;
    private int pdfCount = 0;

    // EPUB
    private WebView webView;
    private Epub epub;
    private int epubIndex = 0;
    private int textZoom = 110;
    private int restoreScroll = -1;

    private TextView info;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("kitaplik", MODE_PRIVATE);

        path = getIntent().getStringExtra("path");
        isPdf = "pdf".equals(getIntent().getStringExtra("type"));

        if (path == null) {
            Toast.makeText(this, "Dosya bulunamadı", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        night = prefs.getBoolean(path + "_night", false);
        textZoom = prefs.getInt(path + "_zoom", 110);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // İçerik alanı
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);

        if (isPdf) {
            ScrollView sv = new ScrollView(this);
            imageView = new ImageView(this);
            imageView.setAdjustViewBounds(true);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            sv.addView(imageView, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            content.addView(sv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            webView = new WebView(this);
            webView.getSettings().setJavaScriptEnabled(true);
            webView.getSettings().setAllowFileAccess(true);
            webView.getSettings().setTextZoom(textZoom);
            webView.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    injectStyle();
                    if (restoreScroll > 0) {
                        final int y = restoreScroll;
                        restoreScroll = -1;
                        view.postDelayed(new Runnable() {
                            public void run() { webView.scrollTo(0, y); }
                        }, 350);
                    }
                }
            });
            content.addView(webView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        root.addView(content, cp);

        // Alt kontrol çubuğu
        root.addView(buildBar());

        setContentView(root);

        if (isPdf) {
            openPdf();
        } else {
            openEpub();
        }
        applyNightToBars();
    }

    private View buildBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(6), dp(6), dp(6), dp(6));
        bar.setBackgroundColor(Color.parseColor("#5B4636"));
        bar.setGravity(Gravity.CENTER_VERTICAL);

        Button prev = barButton("‹ Geri");
        prev.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { go(-1); }
        });
        bar.addView(prev);

        if (!isPdf) {
            Button minus = barButton("A-");
            minus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { zoom(-10); }
            });
            bar.addView(minus);

            Button plus = barButton("A+");
            plus.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { zoom(10); }
            });
            bar.addView(plus);
        }

        info = new TextView(this);
        info.setTextColor(Color.WHITE);
        info.setGravity(Gravity.CENTER);
        info.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        info.setLayoutParams(ip);
        bar.addView(info);

        Button nm = barButton("Gece");
        nm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { toggleNight(); }
        });
        bar.addView(nm);

        Button next = barButton("İleri ›");
        next.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { go(1); }
        });
        bar.addView(next);

        return bar;
    }

    private Button barButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setPadding(dp(6), dp(2), dp(6), dp(2));
        return b;
    }

    // ---------- PDF ----------

    private void openPdf() {
        try {
            File f = new File(path);
            pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            renderer = new PdfRenderer(pfd);
            pdfCount = renderer.getPageCount();
            pdfIndex = prefs.getInt(path + "_page", 0);
            if (pdfIndex >= pdfCount) pdfIndex = 0;
            showPdfPage();
        } catch (Exception e) {
            Toast.makeText(this, "PDF açılamadı: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void showPdfPage() {
        try {
            if (renderer == null) return;
            if (pdfIndex < 0) pdfIndex = 0;
            if (pdfIndex >= pdfCount) pdfIndex = pdfCount - 1;

            PdfRenderer.Page page = renderer.openPage(pdfIndex);
            int screenW = getResources().getDisplayMetrics().widthPixels;
            if (screenW <= 0) screenW = 1000;
            float scale = (float) screenW / (float) page.getWidth();
            int w = screenW;
            int h = Math.max(1, (int) (page.getHeight() * scale));
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Color.WHITE);
            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            page.close();

            imageView.setImageBitmap(bmp);
            applyPdfNight();
            info.setText("Sayfa " + (pdfIndex + 1) + " / " + pdfCount);
            prefs.edit().putInt(path + "_page", pdfIndex).apply();
        } catch (Exception e) {
            Toast.makeText(this, "Sayfa gösterilemedi", Toast.LENGTH_SHORT).show();
        }
    }

    private void applyPdfNight() {
        if (imageView == null) return;
        if (night) {
            float[] neg = {
                    -1, 0, 0, 0, 255,
                    0, -1, 0, 0, 255,
                    0, 0, -1, 0, 255,
                    0, 0, 0, 1, 0
            };
            imageView.setColorFilter(new ColorMatrixColorFilter(new ColorMatrix(neg)));
            imageView.setBackgroundColor(Color.BLACK);
        } else {
            imageView.clearColorFilter();
            imageView.setBackgroundColor(Color.parseColor("#EEEEEE"));
        }
    }

    // ---------- EPUB ----------

    private void openEpub() {
        try {
            epub = Epub.open(new File(path), getCacheDir());
            if (epub.chapterPaths.isEmpty()) {
                Toast.makeText(this, "EPUB içeriği okunamadı", Toast.LENGTH_LONG).show();
                finish();
                return;
            }
            epubIndex = prefs.getInt(path + "_chapter", 0);
            if (epubIndex >= epub.chapterPaths.size()) epubIndex = 0;
            restoreScroll = prefs.getInt(path + "_scroll", -1);
            loadChapter();
        } catch (Exception e) {
            Toast.makeText(this, "EPUB açılamadı: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void loadChapter() {
        if (epub == null) return;
        if (epubIndex < 0) epubIndex = 0;
        if (epubIndex >= epub.chapterPaths.size()) epubIndex = epub.chapterPaths.size() - 1;
        String p = epub.chapterPaths.get(epubIndex);
        webView.loadUrl("file://" + p);
        info.setText("Bölüm " + (epubIndex + 1) + " / " + epub.chapterPaths.size());
        prefs.edit().putInt(path + "_chapter", epubIndex).apply();
    }

    private void injectStyle() {
        String colors = night
                ? "html,body{background:#121212!important;color:#d0d0d0!important}a{color:#6ea8fe!important}img{filter:brightness(.82)}"
                : "html,body{background:#FAF8F3!important;color:#222!important}";
        String base = "html,body{padding:16px!important;line-height:1.65!important;word-wrap:break-word!important;}";
        String css = base + colors;
        String js = "javascript:(function(){try{var id='kmstyle';var old=document.getElementById(id);if(old)old.parentNode.removeChild(old);"
                + "var s=document.createElement('style');s.id=id;s.innerHTML=\"" + css + "\";"
                + "(document.head||document.documentElement).appendChild(s);}catch(e){}})()";
        webView.loadUrl(js);
    }

    private void zoom(int delta) {
        textZoom += delta;
        if (textZoom < 60) textZoom = 60;
        if (textZoom > 260) textZoom = 260;
        webView.getSettings().setTextZoom(textZoom);
        prefs.edit().putInt(path + "_zoom", textZoom).apply();
    }

    // ---------- Ortak ----------

    private void go(int dir) {
        if (isPdf) {
            pdfIndex += dir;
            showPdfPage();
        } else {
            epubIndex += dir;
            loadChapter();
        }
    }

    private void toggleNight() {
        night = !night;
        prefs.edit().putBoolean(path + "_night", night).apply();
        applyNightToBars();
        if (isPdf) {
            applyPdfNight();
        } else {
            injectStyle();
        }
    }

    private void applyNightToBars() {
        View root = getWindow().getDecorView();
        if (root != null) {
            root.setBackgroundColor(night ? Color.BLACK : Color.parseColor("#FAF8F3"));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            if (!isPdf && webView != null) {
                prefs.edit().putInt(path + "_scroll", webView.getScrollY()).apply();
            }
        } catch (Exception e) {
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (renderer != null) renderer.close();
            if (pfd != null) pfd.close();
        } catch (Exception e) {
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
