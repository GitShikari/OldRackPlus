package com.oldrack;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
import org.apache.commons.compress.archivers.sevenz.*;
import org.apache.commons.compress.archivers.tar.*;

final class Formats {
    static final String EXT="pdf|cbz|cbr|cb7|cbt|epub|mobi|azw3|djvu|jpg|png|webp|avif|heic|fb2|txt|html|gif|bmp";
    static String ext(String name){return name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);}
    static boolean image(String type){return type.matches("jpg|png|webp|avif|heic|gif|bmp");}
    static String mime(String name){
        String t=ext(name);
        if(image(t)) return "image/"+(t.equals("jpg")?"jpeg":t);
        switch(t){
            case "cbz":return "application/vnd.comicbook+zip";
            case "cbr":return "application/vnd.comicbook-rar";
            case "cb7":return "application/x-7z-compressed";
            case "cbt":return "application/x-tar";
            case "epub":return "application/epub+zip";
            case "azw3":return "application/vnd.amazon.ebook";
            case "mobi":return "application/x-mobipocket-ebook";
            case "djvu":return "image/vnd.djvu";
            case "fb2":return "application/x-fictionbook+xml";
            case "txt":return "text/plain";
            case "html":return "text/html";
            default:return "application/pdf";
        }
    }
    static String detect(File f) throws IOException {
        try(RandomAccessFile in=new RandomAccessFile(f,"r")){
            byte[] b=new byte[(int)Math.min(8192,in.length())];
            in.readFully(b);
            String s=new String(b,StandardCharsets.ISO_8859_1);
            if(s.startsWith("%PDF-")) return "pdf";
            if(s.startsWith("PK\003\004")) try(ZipFile zip=new ZipFile(f)){
                return zip.getEntry("META-INF/container.xml")!=null?"epub":"cbz";
            }
            if(s.startsWith("Rar!\032\007")) return "cbr";
            if(s.startsWith("7z\274\257\047\034")) return "cb7";
            if(s.startsWith("ustar",257)) return "cbt";
            if(s.startsWith("AT&TFORM")) return "djvu";
            if(s.startsWith("BOOKMOBI",60)||s.startsWith("TEXtREAd",60)){
                in.seek(78);
                long base=in.readInt()&0xffffffffL;
                if(base+40<=f.length()){
                    in.seek(base+36);
                    if(in.readInt()==8)return "azw3";
                }
                return "mobi";
            }
            if(s.startsWith("\377\330\377"))return "jpg";
            if(s.startsWith("\211PNG"))return "png";
            if(s.startsWith("GIF8"))return "gif";
            if(s.startsWith("BM")&&b.length>=54 && b[2]==(byte)f.length())return "bmp";
            if(s.startsWith("RIFF")&&s.startsWith("WEBP",8))return "webp";
            if(s.startsWith("ftyp",4)) {
                String brands=s.substring(8,Math.min(s.length(),48));
                if(brands.contains("avif")||brands.contains("avis")) return "avif";
                if(brands.matches("(?s).*(heic|heix|mif1|msf1).*")) return "heic";
            }
            String text=new String(b,StandardCharsets.UTF_8).replace("\ufeff","").trim().toLowerCase(Locale.ROOT);
            if(text.contains("<fictionbook"))return "fb2";
            if(text.contains("<html")||text.startsWith("<!doctype html")||text.startsWith("<body"))return "html";
            if(!text.isEmpty() && !text.contains("\u0000") && (!text.contains("\ufffd") || (b.length==8192 && text.indexOf("\ufffd")==text.length()-1)))return "txt";
            throw new IOException("Unknown or damaged file");
        }
    }
    static void convert(File input,File dest,String type)throws IOException{
        try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(dest))){
            long[] budget={1073741824L};
            if(type.equals("cb7")){
                SevenZFileOptions opts=SevenZFileOptions.builder().withMaxMemoryLimitInKb(65536).build();
                try(SevenZFile z=new SevenZFile(input,opts)){
                    SevenZArchiveEntry e;
                    while((e=z.getNextEntry())!=null){
                        if(e.isDirectory()) continue;
                        copy(e.getName(),e.getSize(),z::read,out,budget);
                    }
                }
            }else{
                try(TarArchiveInputStream t=new TarArchiveInputStream(new FileInputStream(input))){
                    TarArchiveEntry e;
                    while((e=t.getNextEntry())!=null) if(e.isFile())copy(e.getName(),e.getSize(),t::read,out,budget);
                }
            }
        }
    }
    interface Source {int read(byte[] buf)throws IOException;}
    static void copy(String name,long size,Source src,ZipOutputStream out,long[] left)throws IOException{
        if(size<0 || size>67108864 || size>left[0])throw new IOException("Archive too large");
        left[0]-=size;
        if(name==null||!name.matches("(?i).*\\.(png|jpe?g|webp|bmp|gif|avif|heic)"))return;
        out.putNextEntry(new ZipEntry(name.replace('/','_').replace('\\','_')));
        byte[] buf=new byte[32768];
        for(int n;(n=src.read(buf))!=-1;){
            if((size-=n)<0)throw new IOException("Bad archive size");
            out.write(buf,0,n);
        }
        out.closeEntry();
    }
}
