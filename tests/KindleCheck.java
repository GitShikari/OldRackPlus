package com.oldrack;
import java.io.*;
class KindleCheck {
 public static void main(String[] args)throws Exception{
    File file=File.createTempFile("kindle",".jpg");
    for(int version:new int[]{6,8}){
        try(RandomAccessFile out=new RandomAccessFile(file,"rw")){
            out.seek(60);out.writeBytes("BOOKMOBI");
            out.seek(76);out.writeShort(2);out.writeInt(100);
            out.seek(86);out.writeInt(200);
            out.seek(100);out.writeShort(2);out.writeShort(0);out.writeInt(5);out.writeShort(1);out.writeShort(4096);
            out.seek(116);out.writeBytes("MOBI");out.seek(136);out.writeInt(version);
            out.seek(200);out.writeBytes("hello");
        }
        assert Formats.detect(file).equals(version==8?"azw3":"mobi");
        assert Documents.kindle(file).equals("hello");
    }
    file.delete();
    System.out.println("Basic PalmDOC checks passed");
 }
}
