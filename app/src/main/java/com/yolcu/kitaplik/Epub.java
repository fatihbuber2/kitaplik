package com.yolcu.kitaplik;

import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * EPUB dosyasını açar: zip'i klasöre çıkarır, OPF'yi okuyup bölümleri
 * (spine sırasında) absolut dosya yolları olarak döndürür.
 */
public class Epub {

    public final List<String> chapterPaths = new ArrayList<String>();
    public File rootDir;

    public static Epub open(File epubFile, File cacheRoot) throws Exception {
        Epub e = new Epub();
        // Her kitap için ayrı klasör (yola göre)
        String id = Integer.toHexString(epubFile.getAbsolutePath().hashCode());
        File dir = new File(cacheRoot, "epub_" + id);
        if (!dir.exists() || dir.listFiles() == null || dir.listFiles().length == 0) {
            unzip(epubFile, dir);
        }
        e.rootDir = dir;

        // container.xml -> opf yolu
        String opfRel = findOpfPath(new File(dir, "META-INF/container.xml"));
        if (opfRel == null) opfRel = "content.opf";
        File opf = new File(dir, opfRel);
        File opfDir = opf.getParentFile();

        parseOpf(opf, opfDir, e);
        return e;
    }

    private static void unzip(File zip, File outDir) throws Exception {
        outDir.mkdirs();
        ZipInputStream zis = new ZipInputStream(new FileInputStream(zip));
        ZipEntry entry;
        byte[] buf = new byte[8192];
        try {
            while ((entry = zis.getNextEntry()) != null) {
                File f = new File(outDir, entry.getName());
                // güvenlik: dışarı çıkmayı engelle
                if (!f.getCanonicalPath().startsWith(outDir.getCanonicalPath())) {
                    continue;
                }
                if (entry.isDirectory()) {
                    f.mkdirs();
                } else {
                    File p = f.getParentFile();
                    if (p != null) p.mkdirs();
                    FileOutputStream fos = new FileOutputStream(f);
                    int n;
                    while ((n = zis.read(buf)) != -1) fos.write(buf, 0, n);
                    fos.close();
                }
                zis.closeEntry();
            }
        } finally {
            zis.close();
        }
    }

    private static String findOpfPath(File container) {
        if (!container.exists()) return null;
        try {
            InputStream is = new FileInputStream(container);
            XmlPullParser p = Xml.newPullParser();
            p.setInput(is, "UTF-8");
            int ev = p.getEventType();
            while (ev != XmlPullParser.END_DOCUMENT) {
                if (ev == XmlPullParser.START_TAG && "rootfile".equals(p.getName())) {
                    String path = p.getAttributeValue(null, "full-path");
                    is.close();
                    return path;
                }
                ev = p.next();
            }
            is.close();
        } catch (Exception e) {
            return null;
        }
        return null;
    }

    private static void parseOpf(File opf, File opfDir, Epub e) throws Exception {
        Map<String, String> manifest = new HashMap<String, String>(); // id -> href
        List<String> spine = new ArrayList<String>(); // idref sırası

        InputStream is = new FileInputStream(opf);
        XmlPullParser p = Xml.newPullParser();
        p.setInput(is, "UTF-8");
        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String tag = p.getName();
                if ("item".equals(tag)) {
                    String id = p.getAttributeValue(null, "id");
                    String href = p.getAttributeValue(null, "href");
                    if (id != null && href != null) manifest.put(id, href);
                } else if ("itemref".equals(tag)) {
                    String idref = p.getAttributeValue(null, "idref");
                    if (idref != null) spine.add(idref);
                }
            }
            ev = p.next();
        }
        is.close();

        for (String idref : spine) {
            String href = manifest.get(idref);
            if (href == null) continue;
            // href opf'ye göreli; URL kodlamasını çöz
            href = href.replace("%20", " ");
            File chapter = new File(opfDir, href);
            if (chapter.exists()) {
                e.chapterPaths.add(chapter.getAbsolutePath());
            }
        }

        // spine boşsa, manifestteki html dosyalarını yedek olarak al
        if (e.chapterPaths.isEmpty()) {
            for (String href : manifest.values()) {
                String low = href.toLowerCase();
                if (low.endsWith(".xhtml") || low.endsWith(".html") || low.endsWith(".htm")) {
                    File chapter = new File(opfDir, href.replace("%20", " "));
                    if (chapter.exists()) e.chapterPaths.add(chapter.getAbsolutePath());
                }
            }
        }
    }
}
