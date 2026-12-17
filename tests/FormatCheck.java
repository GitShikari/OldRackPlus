package com.oldrack;

import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.sevenz.*;
import org.apache.commons.compress.archivers.tar.*;

class FormatCheck {
    public static void main(String[] args)throws Exception {
        File wrong=File.createTempFile("mislabeled",".pdf");
        byte[] img=java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=");
        Files.write(wrong.toPath(),img);
        assert Formats.detect(wrong).equals("png");
        try(Book b=new Book(wrong)){assert b.count()==1;}
        wrong.delete();
        try(SevenZOutputFile z=new SevenZOutputFile(wrong)){
            for(String name:new String[]{"10.png","2.png"}){
                SevenZArchiveEntry e=new SevenZArchiveEntry();e.setName(name);
                z.putArchiveEntry(e); z.write(img);z.closeArchiveEntry();
            }
        }
        assert Formats.detect(wrong).equals("cb7");
        try(Book b=new Book(wrong)){assert b.count()==2;}
        try(TarArchiveOutputStream t=new TarArchiveOutputStream(new FileOutputStream(wrong))){
            TarArchiveEntry e=new TarArchiveEntry("1.png");e.setSize(img.length);
            t.putArchiveEntry(e);t.write(img);t.closeArchiveEntry();
        }
        assert Formats.detect(wrong).equals("cbt");
        try(Book b=new Book(wrong)){assert b.count()==1;}
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(wrong))){
            z.putNextEntry(new ZipEntry("META-INF/container.xml")); z.closeEntry();
        }
        assert Formats.detect(wrong).equals("epub");
        for(String[] test:new String[][]{{"txt","book"},{"html","<!doctype html>"},{"fb2","<FictionBook>"},{"djvu","AT&TFORM"},{"cbr","Rar!\032\007"},{"webp","RIFFxxxxWEBP"},{"avif","xxxxftypavif"},{"heic","xxxxftypheic"}}){
            Files.write(wrong.toPath(),test[1].getBytes());
            assert Formats.detect(wrong).equals(test[0]):test[0];
        }
        wrong.delete();
        System.out.println("Archive and format checks passed");
    }
}
