package com.oldrack;

import java.io.*;
import java.net.*;
import java.util.regex.*;

final class Fetch {
    interface Listener {
        void check() throws IOException;
        void status(String text);
        void update(long bytes,long size) throws IOException;
    }
    private static final class Permanent extends IOException {
        Permanent(String reason) {super(reason);}
    }
    private final URL origin;
    private final String agent,cookie;
    private String tag,resource;
    private long expected=-1;
    Fetch(URL url,String agent,String cookie) {
        this.origin=url; this.agent=agent; this.cookie=cookie;
    }
    void run(File tmp,Listener listener) throws IOException,InterruptedException {
        for(int retry=0;;retry++) {
            listener.check();
            try { attempt(tmp,listener); return; }
            catch(Permanent e) {throw e;}
            catch(IOException e) {
                listener.check();
                if(retry==4) throw e;
                listener.status("Connection interrupted • Retry "+(retry+1)+" of 4");
                for(int i=0;i<(8<<retry);i++) { listener.check(); Thread.sleep(250); }
            }
        }
    }
    private void attempt(File tmp,Listener listener) throws IOException {
        URL url=origin;
        for(int hop=0;hop<6;hop++) {
            listener.check();
            if(!"https".equals(url.getProtocol())) throw new Permanent("HTTPS required");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();
            try {
                c.setConnectTimeout(20000); c.setReadTimeout(45000);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent",agent);
                c.setRequestProperty("Accept-Encoding","identity");
                if(cookie!=null && hop==0) c.setRequestProperty("Cookie",cookie);
                long offset=tag!=null && url.toString().equals(resource)?tmp.length():0;
                if(offset>0) {
                    c.setRequestProperty("Range","bytes="+offset+"-");
                    c.setRequestProperty("If-Range",tag);
                }
                int code=c.getResponseCode();
                if(code>=300 && code<400 && c.getHeaderField("Location")!=null) {
                    url=new URL(url,c.getHeaderField("Location")); continue;
                }
                String etag=c.getHeaderField("ETag");
                if(code==206) {
                    Matcher m=Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)")
                        .matcher(String.valueOf(c.getHeaderField("Content-Range")));
                    if(offset==0 || !m.matches() || Long.parseLong(m.group(1))!=offset
                        || Long.parseLong(m.group(2))!=expected-1 || Long.parseLong(m.group(3))!=expected
                        || (etag!=null && !etag.equals(tag))) {
                        tag=null; throw new IOException("Invalid resume response");
                    }
                } else if(code==200) {
                    offset=0;
                    expected=c.getContentLengthLong();
                    resource=url.toString();
                    tag=expected>0 && etag!=null && etag.startsWith("\"")?etag:null;
                } else if(code==416 || code>=500 || code==408 || code==429) {
                    if(code==416) tag=null;
                    throw new IOException("HTTP "+code);
                } else throw new Permanent("Download failed (HTTP "+code+")");
                if(expected>1073741824L) throw new Permanent("File exceeds 1 GB");
                long total=offset;
                try(OutputStream out=new FileOutputStream(tmp,offset>0); InputStream in=c.getInputStream()) {
                    byte[] buf=new byte[65536];
                    for(int n;(n=in.read(buf))!=-1;) {
                        listener.check();
                        total+=n;
                        if(total>1073741824L) throw new Permanent("File exceeds 1 GB");
                        out.write(buf,0,n);
                        listener.update(total,expected);
                    }
                }
                if(expected>=0 && total!=expected) throw new IOException("Incomplete download");
                return;
            } finally {c.disconnect();}
        }
        throw new Permanent("Too many redirects");
    }
}
