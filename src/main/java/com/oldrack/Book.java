package com.oldrack;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import com.github.junrar.Archive;
import com.github.junrar.rarfile.FileHeader;

final class Book implements Closeable {
    private PdfRenderer pdf;
    private ZipFile zip;
    private File converted,single;
    private Archive rar;
    private final List<String> names = new ArrayList<>();
    private final Map<String, FileHeader> headers = new HashMap<>();
    final String type;

    Book(File file) throws Exception {
        String format=Formats.detect(file);
        if(Formats.image(format)){
            single=file;
            names.add(file.getName());
            type=format;
            return;
        }
        if(format.equals("cb7") || format.equals("cbt")){
            converted=File.createTempFile("pages",".zip");
            try { Formats.convert(file,converted,format); }
            catch(Exception e){ converted.delete(); throw e; }
            file=converted;
        }
        byte[] magic = new byte[5];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(magic);
        }
        try {
            String sig = new String(magic, "ISO-8859-1");
            if (sig.startsWith("%PDF-")) {
                type = "PDF";
                ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
                try { pdf = new PdfRenderer(fd); }
                catch (Exception e) { fd.close(); throw e; }
            } else if (sig.startsWith("PK")) {
                type = "CBZ";
                zip = new ZipFile(file);
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) add(entries.nextElement().getName());
            } else if (sig.startsWith("Rar!")) {
                type = "CBR";
                try {
                    rar = new Archive(file);
                    for (FileHeader h : rar.getFileHeaders()) {
                        headers.put(h.getFileName(), h);
                        add(h.getFileName());
                    }
                } catch (Exception e) { throw new IOException("Cannot open CBR. Use an unencrypted RAR 4 archive or CBZ.", e); }
            } else throw new IOException("Expected PDF, CBZ or CBR. Check the download link.");
            if (count() == 0) throw new IOException("No readable pages.");
            names.sort(Comparator.comparing(Book::key));
        } catch (Exception e) { close(); throw e; }
    }

    static String query(String name) { return name.replaceAll("(?i)\\((\\d{4}) series\\)","$1").replace("#",""); }
    static String key(String name) {
        StringBuilder s = new StringBuilder();
        for (int i=0; i<name.length();) {
            char c = name.charAt(i++);
            if (c >= '0' && c <= '9') {
                int start=i-1;
                while (i<name.length() && name.charAt(i)>='0' && name.charAt(i)<='9') i++;
                while (start<i-1 && name.charAt(start)=='0') start++;
                s.append('0').append((char)(i-start)).append(name,start,i);
            } else s.append(Character.toLowerCase(c));
        }
        return s.toString();
    }

    private void add(String name) {
        if (!name.contains("__MACOSX") && !name.matches(".*[/\\\\]?\\._[^/]*")
                && name.matches("(?i).*\\.(png|jpe?g|webp|bmp|gif|avif|heic)")) names.add(name);
    }
    int count() { return pdf == null ? names.size() : pdf.getPageCount(); }

    Bitmap render(int index) throws Exception {
        if (pdf != null) {
            try (PdfRenderer.Page p = pdf.openPage(index)) {
                float scale = 3000f / Math.max(p.getWidth(),p.getHeight());
                Bitmap b = Bitmap.createBitmap(Math.max(1,Math.round(p.getWidth()*scale)),
                        Math.max(1,Math.round(p.getHeight()*scale)), Bitmap.Config.ARGB_8888);
                b.eraseColor(Color.WHITE);
                p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return b;
            }
        }
        String name = names.get(index);
        File tmp = null;
        try {
            if (rar != null) {
                tmp = File.createTempFile("page", ".img");
                try (OutputStream out = new FileOutputStream(tmp)) {
                    rar.extractFile(headers.get(name), new FilterOutputStream(out) {
                        int remaining = 64 << 20;
                        public void write(byte[] b,int off,int n) throws IOException {
                            if ((remaining-=n)<0) throw new IOException("Page too large");
                            out.write(b,off,n);
                        }
                        public void write(int b) throws IOException {
                            if (--remaining<0) throw new IOException("Page too large");
                            out.write(b);
                        }
                    });
                }
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = stream(name,tmp)) { BitmapFactory.decodeStream(in,null,o); }
            o.inJustDecodeBounds = false;
            o.inSampleSize = 1;
            while ((long)(o.outWidth/o.inSampleSize)*(o.outHeight/o.inSampleSize)>9000000 ||
                    Math.max(o.outWidth,o.outHeight)/o.inSampleSize>4096) o.inSampleSize*=2;
            try (InputStream in = stream(name,tmp)) {
                Bitmap b = BitmapFactory.decodeStream(in,null,o);
                if (b == null) throw new IOException("Cannot decode "+name);
                return b;
            }
        } finally { if (tmp!=null) tmp.delete(); }
    }
    private InputStream stream(String name,File tmp) throws IOException {
        if(single!=null)return new FileInputStream(single);
        return tmp==null ? zip.getInputStream(zip.getEntry(name)) : new FileInputStream(tmp);
    }
    public void close() throws IOException {
        if (pdf!=null) pdf.close();
        if (zip!=null) zip.close();
        if (rar!=null) rar.close();
        if(converted!=null) converted.delete();
    }
}
