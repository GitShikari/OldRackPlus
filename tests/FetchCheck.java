package com.oldrack;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
class FetchCheck {
    public static void main(String[] args) throws Exception {
        for(boolean resume:new boolean[]{true,false}) {
            int[] hits={0};
            URL origin=new URL(null,"https://example.invalid/comic",new URLStreamHandler(){
                protected URLConnection openConnection(URL u) {
                    int attempt=++hits[0];
                    return new HttpURLConnection(u) {
                        public void connect(){}
                        public void disconnect(){}
                        public boolean usingProxy(){return false;}
                        public long getContentLengthLong(){return 8;}
                        public int getResponseCode(){
                            if(attempt==1) return 200;
                            assert "bytes=4-".equals(getRequestProperty("Range"));
                            assert "\"version1\"".equals(getRequestProperty("If-Range"));
                            return resume?206:200;
                        }
                        public String getHeaderField(String key) {
                            return key.equals("ETag")?"\"version1\"":"bytes 4-7/8";
                        }
                        public InputStream getInputStream() {
                            if(attempt>1) return new ByteArrayInputStream((resume?"efgh":"abcdefgh").getBytes());
                            return new InputStream(){
                                int n;
                                public int read() throws IOException {
                                    if(n==4) throw new SocketException("Software caused connection abort");
                                    return 'a'+n++;
                                }
                            };
                        }
                    };
                }
            });
            File f=File.createTempFile("comic",".part");
            try {
                new Fetch(origin,"test",null).run(f,new Fetch.Listener(){
                    public void update(long bytes,long size){}
                    public void check(){}
                    public void status(String s){System.out.println(s);}
                });
                assert hits[0]==2;
                assert Arrays.equals(Files.readAllBytes(f.toPath()),"abcdefgh".getBytes());
                System.out.println(resume?"Resume passed":"Clean restart passed");
            } finally {f.delete();}
        }
    }
}
