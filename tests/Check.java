package com.oldrack;
import java.io.*;
import java.util.zip.*;
public class Check {
    public static void main(String[] args) throws Exception {
        assert Book.query("Marvel Comics (1939 series) #1").equals("Marvel Comics 1939 1");
        assert Book.key("p02.jpg").compareTo(Book.key("p10.jpg")) < 0;
        File file=File.createTempFile("test",".cbz");
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(file))) {
            for(String s:new String[]{"folder/10.JPG","folder/2.png","notes.txt","__MACOSX/test.jpg","._cover.png"}) {
                z.putNextEntry(new ZipEntry(s));
                z.closeEntry();
            }
        }
        try(Book b=new Book(file)) { assert b.type.equals("CBZ") && b.count()==2; }
        file.delete();
        System.out.println("Passed");
    }
}
