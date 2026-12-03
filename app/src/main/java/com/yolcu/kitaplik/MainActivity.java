package com.yolcu.kitaplik;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Environment;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Kitaplık ana ekranı. Depodaki PDF/EPUB kitapları tarar ve liste yapar.
 * Açılınca doğrudan buraya gelir (Kindle benzeri).
 */
public class MainActivity extends Activity {

    private LinearLayout listContainer;
    private TextView emptyText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadBooks();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#FAF8F3"));

        // Üst bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(Color.parseColor("#5B4636"));
        bar.setPadding(dp(16), dp(14), dp(16), dp(14));
        bar.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(this);
        title.setText("Kitaplık");
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(tp);
        bar.addView(title);

        Button refresh = new Button(this);
        refresh.setText("Yenile");
        refresh.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { loadBooks(); }
        });
        bar.addView(refresh);

        root.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Liste
        ScrollView scroll = new ScrollView(this);
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(12), dp(12), dp(12), dp(24));
        scroll.addView(listContainer);

        emptyText = new TextView(this);
        emptyText.setTextColor(Color.parseColor("#777777"));
        emptyText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        emptyText.setPadding(dp(8), dp(40), dp(8), dp(8));
        emptyText.setGravity(Gravity.CENTER_HORIZONTAL);

        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return root;
    }

    private void loadBooks() {
        listContainer.removeAllViews();
        List<File> books = new ArrayList<File>();
        try {
            // /sdcard/Kitaplar klasörünü oluştur (yoksa)
            File kitaplar = new File(Environment.getExternalStorageDirectory(), "Kitaplar");
            if (!kitaplar.exists()) kitaplar.mkdirs();

            scan(kitaplar, books, 2);
            File download = new File(Environment.getExternalStorageDirectory(), "Download");
            scan(download, books, 1);
        } catch (Exception e) {
            // asla çökme
        }

        // İsme göre sırala
        Collections.sort(books, new Comparator<File>() {
            public int compare(File a, File b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });

        if (books.isEmpty()) {
            emptyText.setText("Henüz kitap yok.\n\nKitaplarını (PDF ya da EPUB) telefonun\n/Kitaplar klasörüne at, sonra Yenile'ye bas.");
            listContainer.addView(emptyText);
            return;
        }

        for (final File f : books) {
            listContainer.addView(bookRow(f));
        }
    }

    private void scan(File dir, List<File> out, int depth) {
        if (dir == null || !dir.isDirectory() || depth < 0) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                scan(f, out, depth - 1);
            } else {
                String n = f.getName().toLowerCase();
                if (n.endsWith(".pdf") || n.endsWith(".epub")) {
                    out.add(f);
                }
            }
        }
    }

    private View bookRow(final File f) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundColor(Color.WHITE);
        row.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        row.setLayoutParams(lp);

        String name = f.getName();
        boolean isPdf = name.toLowerCase().endsWith(".pdf");
        String base = name;
        int dot = base.lastIndexOf('.');
        if (dot > 0) base = base.substring(0, dot);

        TextView t = new TextView(this);
        t.setText(base);
        t.setTextColor(Color.parseColor("#222222"));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        row.addView(t);

        TextView tag = new TextView(this);
        tag.setText(isPdf ? "PDF" : "EPUB");
        tag.setTextColor(isPdf ? Color.parseColor("#B23A48") : Color.parseColor("#2A7F62"));
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tag.setPadding(0, dp(4), 0, 0);
        row.addView(tag);

        final boolean fIsPdf = isPdf;
        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    Intent i = new Intent(MainActivity.this, ReaderActivity.class);
                    i.putExtra("path", f.getAbsolutePath());
                    i.putExtra("type", fIsPdf ? "pdf" : "epub");
                    startActivity(i);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Açılamadı: " + e.getMessage(),
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        return row;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
