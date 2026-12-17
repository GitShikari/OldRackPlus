package com.oldrack;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.net.URI;
import java.nio.charset.*;
import org.xmlpull.v1.XmlPullParser;
import android.util.Xml;

final class Documents {
    static String read(InputStream in,int limit)throws IOException{
        try(InputStream src=in; ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];
            for(int n;(n=src.read(buf))!=-1;){
                if(bytes.size()+n>limit)throw new IOException("Document too large");
                bytes.write(buf,0,n);
            }
            return bytes.toString("UTF-8");
        }
    }
    static String entry(ZipFile zip,String name)throws IOException{
        ZipEntry e=zip.getEntry(name);
        if(e==null)throw new IOException("Missing chapter");
        return read(zip.getInputStream(e),8<<20);
    }
    static XmlPullParser xml(String text)throws Exception{
        XmlPullParser parser=Xml.newPullParser();
        parser.setInput(new StringReader(text));
        return parser;
    }
    static List<String> chapters(File file)throws Exception{
        List<String> result=new ArrayList<>();
        try(ZipFile z=new ZipFile(file)){
            XmlPullParser p=xml(entry(z,"META-INF/container.xml"));
            String opf=null;
            while(p.next()!=XmlPullParser.END_DOCUMENT)
                if(p.getEventType()==XmlPullParser.START_TAG && p.getName().equals("rootfile")){
                    opf=p.getAttributeValue(null,"full-path");break;
                }
            if(opf==null)throw new IOException("Missing EPUB manifest");
            p=xml(entry(z,opf));
            Map<String,String> paths=new HashMap<>();
            while(p.next()!=XmlPullParser.END_DOCUMENT){
                if(p.getEventType()!=XmlPullParser.START_TAG)continue;
                if(p.getName().equals("item")){
                    String href=p.getAttributeValue(null,"href");
                    if(href!=null)paths.put(p.getAttributeValue(null,"id"),new URI(null,null,"/"+opf,null)
                        .resolve(href.replace(" ","%20")).getPath().substring(1));
                }else if(p.getName().equals("itemref")){
                    String path=paths.get(p.getAttributeValue(null,"idref"));
                    if(path!=null && z.getEntry(path)!=null)result.add(path);
                }
            }
        }
        if(result.isEmpty())throw new IOException("Empty EPUB");
        return result;
    }
    static String chapter(File file,String path)throws Exception{
        if(path!=null)try(ZipFile z=new ZipFile(file)){return entry(z,path);}
        String ext=Formats.ext(file.getName());
        if(ext.matches("mobi|azw3"))return kindle(file);
        String text=read(new FileInputStream(file),12<<20);
        if(ext.equals("txt"))return "<pre style='white-space:pre-wrap'>"+android.text.TextUtils.htmlEncode(text)+"</pre>";
        if(ext.equals("fb2")){
            StringBuilder html=new StringBuilder();
            XmlPullParser p=xml(text);
            boolean body=false;
            for(int event=p.next();event!=XmlPullParser.END_DOCUMENT;event=p.next()){
                if(event==XmlPullParser.START_TAG && p.getName().equals("body"))body=true;
                if(!body)continue;
                if(event==XmlPullParser.TEXT)html.append(android.text.TextUtils.htmlEncode(p.getText()));
                if(event==XmlPullParser.END_TAG){
                    if(p.getName().equals("body"))body=false;
                    if(p.getName().matches("p|title|v|empty-line"))html.append("<br><br>");
                }
            }
            if(html.length()==0)throw new IOException("No text");
            return html.toString();
        }
        return text;
    }
    static String kindle(File file)throws IOException{
        try(RandomAccessFile r=new RandomAccessFile(file,"r")){
            r.seek(76);int records=r.readUnsignedShort();
            long[] offsets=new long[records+1];
            for(int i=0;i<records;i++){offsets[i]=r.readInt()&0xffffffffL;r.skipBytes(4);}
            offsets[records]=r.length();
            r.seek(offsets[0]);int compression=r.readUnsignedShort();
            r.skipBytes(2);int length=r.readInt(),count=r.readUnsignedShort();
            r.skipBytes(2);
            if(r.readUnsignedShort()!=0 || compression<1 || compression>2 || count>=records || length<=0 || length>12<<20)
                throw new IOException("Unsupported Kindle encoding");
            r.seek(offsets[0]+28);
            String charset=r.readInt()==1252?"windows-1252":"UTF-8";
            byte[] plain=new byte[length];int pos=0;
            for(int i=1;i<=count && pos<length;i++){
                r.seek(offsets[i]);
                int start=pos;
                while(r.getFilePointer()<offsets[i+1] && pos<length && pos-start<4096){
                    int c=r.readUnsignedByte();
                    if(compression==1||c==0||(c>=9 && c<=127))plain[pos++]=(byte)c;
                    else if(c<9) {r.readFully(plain,pos,c);pos+=c;}
                    else if(c>=192){plain[pos++]=32;plain[pos++]=(byte)(c^128);}
                    else{
                        int v=((c&63)<<8)|r.readUnsignedByte(),distance=v>>3;
                        if(distance==0 || distance>pos-start)throw new IOException("Invalid PalmDOC data");
                        for(int j=0;j<(v&7)+3;j++){plain[pos]=plain[pos-distance];pos++;}
                    }
                }
            }
            if(pos!=length)throw new IOException("Incomplete book");
            return new String(plain,charset);
        }
    }
}
