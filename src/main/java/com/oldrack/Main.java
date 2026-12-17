package com.oldrack;

import android.app.*;
import android.provider.DocumentsContract;
import java.util.zip.ZipOutputStream;
import java.util.zip.ZipEntry;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Main extends Activity {
    static final String CATALOG="https://www.comics.org/publisher/78/issues/?page=1&sort=on_sale_date";
    final ExecutorService files=Executors.newSingleThreadExecutor(), pages=Executors.newSingleThreadExecutor();
    SharedPreferences prefs;
    LinearLayout root;
    WebView web;
    Book book;
    File current;
    PageView image;
    Button counter;
    int screen, generation, page, request;
    String issue="";
    int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs=getSharedPreferences("rack",0);
        root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff101010);
        root.setFitsSystemWindows(true);
        setContentView(root);
        home();
        handleIntent(getIntent());
    }
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }
    void handleIntent(Intent intent) {
        if(Intent.ACTION_SEND.equals(intent.getAction())){
            Object incoming=intent.getParcelableExtra(Intent.EXTRA_STREAM);
            Uri u=incoming instanceof Uri?(Uri)incoming:null;
            if(u!=null && "content".equals(u.getScheme()) && !ComicProvider.AUTH.equals(u.getAuthority())) {
                shelf(); importUri(u);
            }
        }
        if("com.oldrack.DOWNLOADS".equals(intent.getAction()) && manager==null) {
            for(Transfer t:transfers) t.dialog.dismiss();
            downloads();
        }
    }
    void clear(int next) {
        generation++;
        screen=next;
        root.removeAllViews();
        if (web!=null) { web.destroy(); web=null; }
        if (book!=null) {
            Book old=book;
            pages.execute(()->{ try { old.close(); } catch(IOException ignored){} });
            book=null;
        }
        image=null;
    }
    void title(String s) {
        TextView t=new TextView(this);
        t.setText(s); t.setTextColor(Color.WHITE); t.setTextSize(17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(10),dp(7),dp(10),dp(7));
        t.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff535353,0xff292929}));
        root.addView(t,-1,-2);
        View line=new View(this); line.setBackgroundColor(0xffa4c639); root.addView(line,-1,dp(2));
    }
    Button button(String label,Runnable action) {
        Button b=new Button(this);
        b.setText(label); b.setAllCaps(false); b.setTextSize(16);
        b.setOnClickListener(v->action.run());
        return b;
    }
    LinearLayout bar() {
        LinearLayout row=new LinearLayout(this);
        root.addView(row,-1,-2);
        return row;
    }
    void slot(LinearLayout row,Button b) { row.addView(b,new LinearLayout.LayoutParams(0,-2,1)); }
    void fill(View v) { root.addView(v,new LinearLayout.LayoutParams(-1,0,1)); }
    void home() {
        clear(0); title("Old Rack Plus");
        LinearLayout menu=new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL); menu.setGravity(Gravity.CENTER);
        menu.setPadding(dp(24),0,dp(24),0);
        menu.addView(button("Download Comics",this::catalog),-1,dp(64));
        menu.addView(button("Read Comics",this::shelf),-1,dp(64));
        menu.addView(button("Downloads",this::downloads),-1,dp(64));
        fill(menu);
    }
    void toast(String msg) { Toast.makeText(this,msg,Toast.LENGTH_LONG).show(); }
    void error(Exception e) { runOnUiThread(()->toast(e.getMessage()==null?e.toString():e.getMessage())); }

    void catalog() {
        clear(1); title("Download Comics");
        LinearLayout row=bar();
        slot(row,button("Home",this::home));
        slot(row,button("Downloads",this::downloads));
        slot(row,button("Reload",()->web.reload()));
        slot(row,button("Domain",()->configure(null)));
        web=new WebView(this);
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        web.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r) {
                Uri u=r.getUrl();
                if (r.isForMainFrame() && "search.invalid".equals(u.getHost())) {
                    String title=u.getQueryParameter("title");
                    if (title!=null && !title.trim().isEmpty()) search(title);
                    return true;
                }
                if (r.isForMainFrame() && detail(u) && isCatalog(v.getUrl())) {
                    String path=org.json.JSONObject.quote(u.getPath());
                    v.evaluateJavascript("(()=>{for(const a of document.links)if(a.pathname==="+path+
                        "&&a.textContent.trim())return a.textContent.trim();return '';})()",result->{
                        if (web!=v) return;
                        String name=decode(result);
                        if(name.isEmpty()) v.loadUrl(u.toString());
                        else search(name);
                    });
                    return true;
                }
                return !"https".equals(u.getScheme());
            }
            public void onPageFinished(WebView v,String url) {
                if (v!=web || !url.equals(v.getUrl())) return;
                if (isCatalog(url)) {
                    issue="";
                    v.evaluateJavascript(CatalogScript.CLICK,null);
                } else if (detail(Uri.parse(url))) {
                    v.evaluateJavascript("document.title",result->{
                        if(web!=v || !url.equals(v.getUrl())) return;
                        String title=decode(result).replaceFirst("(?i)^GCD\\s*::\\s*(Issue|Series)\\s*::\\s*","").trim();
                        if (!title.isEmpty() && !title.contains("Just a moment") && !title.startsWith("GCD"))
                            search(title);
                    });
                }
            }
        });
        web.setDownloadListener((url,agent,disposition,mime,size)->{
            if (!url.startsWith("https://")) { toast("A direct HTTPS download is required."); return; }
            String guessed=URLUtil.guessFileName(url,disposition,mime);
            String name=issue.isEmpty()?guessed:issue+(guessed.matches("(?i).*[.](html?|txt)")?"."+Formats.ext(guessed):"");
            String cookie=android.webkit.CookieManager.getInstance().getCookie(url);
            new AlertDialog.Builder(this).setTitle("Save to Read Comics?")
                .setMessage(name+"\n"+Uri.parse(url).getHost()+" • "+mime+(size>0?" • "+size/1048576+" MB":""))
                .setNegativeButton("Cancel",null).setPositiveButton("Download",(d,i)->{
                    Transfer transfer=new Transfer(name);
                    try {
                        DownloadService.enqueue(this,()->download(url,agent,cookie,name,transfer));
                    } catch(RuntimeException e) {
                        transfer.finish("Could not start download service"); error(e); return;
                    }
                    if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0
                            && !prefs.getBoolean("askedNotifications",false)) {
                        prefs.edit().putBoolean("askedNotifications",true).apply();
                        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},22);
                    }
                }).show();
        });
        fill(web); web.loadUrl(CATALOG);
    }
    String decode(String json) {
        try { return new org.json.JSONArray("["+json+"]").optString(0,"").trim(); }
        catch(Exception e) { return ""; }
    }
    boolean gcd(Uri u) {
        return "https".equals(u.getScheme()) && ("www.comics.org".equals(u.getHost()) || "comics.org".equals(u.getHost()));
    }
    boolean detail(Uri u) {
        return gcd(u) && u.getPath()!=null && u.getPath().matches("/(issue|series)/[0-9]+(/.*)?");
    }
    boolean isCatalog(String url) {
        if(url==null) return false;
        Uri u=Uri.parse(url);
        return gcd(u) && u.getPath()!=null && u.getPath().matches("/publisher/78/issues(/.*)?");
    }
    final List<Transfer> transfers=new ArrayList<>();
    DownloadsAdapter manager;

    void downloads() {
        ListView list=new ListView(this);
        manager=new DownloadsAdapter();
        list.setAdapter(manager);
        manager.refresh();
        AlertDialog panel=new AlertDialog.Builder(this).setTitle("Downloads")
            .setView(list).setNegativeButton("Close",null).create();
        panel.setOnDismissListener(d->manager=null);
        panel.show();
        panel.getWindow().setLayout(-1,-1);
        list.setOnItemClickListener((parent,v,index,id)->{
            Object item=manager.getItem(index);
            if(item instanceof Transfer) {
                Transfer t=(Transfer)item;
                if(t.finished || t.cancelled) {
                    transfers.remove(t);
                    manager.refresh();
                } else t.dialog.show();
                return;
            }
            File f=(File)item;
            new AlertDialog.Builder(this).setTitle(f.getName())
                .setItems(new String[]{"Read","Share","Delete"},(dialog,which)->{
                    if(which==0) { panel.dismiss(); open(f); }
                    if(which==1) share(f);
                    if(which==2) removeBook(f);
                }).show();
        });
    }
    void share(File f) {
        Uri uri=new Uri.Builder().scheme("content").authority(ComicProvider.AUTH).appendPath(f.getName()).build();
        Intent send=new Intent(Intent.ACTION_SEND).setType(ComicProvider.mime(f.getName()))
            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newUri(getContentResolver(),f.getName(),uri));
        try { startActivity(Intent.createChooser(send,"Share comic")); }
        catch(ActivityNotFoundException e) {toast("No sharing app installed");}
    }
    void removeBook(File f) {
        new AlertDialog.Builder(this).setTitle("Delete local copy?")
            .setMessage(f.getName()+"\n\nThis removes it from Downloads and Read Comics.")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,j)->{
                if(f.delete()) prefs.edit().remove(f.getName()).apply();
                else toast("Could not delete file");
                if(manager!=null) manager.refresh();
                if(screen==2) shelf();
            }).show();
    }
    class DownloadsAdapter extends BaseAdapter {
        final List<Object> items=new ArrayList<>();
        void refresh() {
            items.clear();
            items.addAll(transfers);
            File[] saved=getFilesDir().listFiles(f->ComicProvider.valid(f.getName()) && f.isFile());
            if(saved!=null) {
                Arrays.sort(saved,Comparator.comparingLong(File::lastModified).reversed());
                Collections.addAll(items,saved);
            }
            if(items.isEmpty()) items.add("No downloads yet");
            notifyDataSetChanged();
        }
        public int getCount(){return items.size();}
        public Object getItem(int index){return items.get(index);}
        public long getItemId(int index){return index;}
        public boolean areAllItemsEnabled(){return false;}
        public boolean isEnabled(int index){return !(items.get(index) instanceof String);}
        public View getView(int index,View reuse,ViewGroup parent) {
            TextView label=reuse instanceof TextView?(TextView)reuse:new TextView(Main.this);
            label.setPadding(dp(14),dp(14),dp(14),dp(14));
            label.setTextSize(16);
            Object item=items.get(index);
            if(item instanceof File) {
                File f=(File)item;
                label.setText(f.getName()+"\nComplete • "+android.text.format.Formatter.formatFileSize(Main.this,f.length())+"\nRead  /  Share  /  Delete");
            } else if(item instanceof Transfer) {
                Transfer t=(Transfer)item;
                label.setText(t.name+"\n"+t.status+"\n"+(t.finished||t.cancelled?"Tap to dismiss":"Tap for progress or cancel"));
            } else label.setText(item.toString());
            return label;
        }
    }

    class Transfer {
        String status="Queued";
        boolean finished;
        volatile boolean committed;
        void status(String value) {
            if(cancelled || finished || isDestroyed()) return;
            status=value;
            dialog.setMessage(name+"\n"+value);
            if(manager!=null) manager.notifyDataSetChanged();
        }
        synchronized void cancel() {
            if(committed) return;
            cancelled=true;
            status="Cancelled";
            if(manager!=null) manager.notifyDataSetChanged();
        }
        synchronized void commit(File tmp,File dest) throws IOException {
            if(cancelled) throw new InterruptedIOException();
            if(!tmp.renameTo(dest)) throw new IOException("Cannot save file");
            committed=true;
        }
        void finish(String failure) {
            finished=true;
            if(isDestroyed()) return;
            dialog.dismiss();
            if(committed) transfers.remove(this);
            else if(!cancelled) status="Failed • "+failure;
            if(manager!=null) manager.refresh();
        }
        final ProgressDialog dialog=new ProgressDialog(Main.this,android.R.style.Theme_Dialog);
        final String name;
        volatile boolean cancelled;
        long last;
        Transfer(String title) {
            name=title;
            transfers.add(0,this);
            dialog.setTitle("Downloading comic");
            dialog.setMessage(name+"\nQueued");
            dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
            dialog.setMax(100);
            dialog.setProgressNumberFormat(null);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(false);
            dialog.setButton(DialogInterface.BUTTON_POSITIVE,"Minimize",(d,i)->{});
            dialog.setButton(DialogInterface.BUTTON_NEUTRAL,"Downloads",(d,i)->{if(manager==null) downloads();});
            dialog.setButton(DialogInterface.BUTTON_NEGATIVE,"Cancel",(d,i)->cancel());
            dialog.show();
            dialog.setIndeterminate(true);
        }
        void update(long bytes,long size) throws IOException {
            if(cancelled) throw new InterruptedIOException("Cancelled");
            long now=SystemClock.elapsedRealtime();
            if(now-last<150 && bytes!=size) return;
            last=now;
            String message=android.text.format.Formatter.formatFileSize(Main.this,bytes)
                +(size>0?" of "+android.text.format.Formatter.formatFileSize(Main.this,size):" downloaded");
            runOnUiThread(()->{
                if(cancelled || isDestroyed()) return;
                DownloadService.progress(name+" • "+message,size>0?(int)Math.min(100,100L*bytes/size):-1);
                status((size>0?Math.min(100,100L*bytes/size)+"% • ":"")+message);
                dialog.setIndeterminate(size<=0);
                if(size>0) dialog.setProgress((int)Math.min(100,100L*bytes/size));
            });
        }
    }
    void configure(String query) {
        EditText input=new EditText(this);
        input.setText(prefs.getString("url","https://libgen.li/index.php?req={query}"));
        input.setHint("https://…/search?q={query}");
        new AlertDialog.Builder(this).setTitle("Library Genesis search URL")
            .setMessage("Enter a domain or edit the full search URL. Keep {query} in a full URL.")
            .setView(input).setNegativeButton("Cancel",null).setPositiveButton("Save",(d,i)->{
                String s=input.getText().toString().trim();
                if (s.matches("[a-zA-Z0-9.-]+")) s="https://"+s+"/index.php?req={query}";
                if (!s.startsWith("https://") || !s.contains("{query}")) { toast("Use HTTPS and include {query}"); return; }
                prefs.edit().putString("url",s).apply();
                if (query!=null) search(query);
            }).show();
    }
    void search(String name) {
        String template=prefs.getString("url","https://libgen.li/index.php?req={query}");
        if (template.isEmpty()) { configure(name); return; }
        issue=name;
        String q=Book.query(name);
        web.loadUrl(template.replace("{query}",Uri.encode(q).replace("%20","+")));
    }
    void download(String url,String agent,String cookie,String name,Transfer transfer) {
        String failure="Connection interrupted";
        try {
            File tmp=File.createTempFile("download",".part",getCacheDir());
            try {
                Fetch.Listener listener=new Fetch.Listener() {
                    public void check() throws IOException {
                        if(transfer.cancelled) throw new InterruptedIOException("Cancelled");
                    }
                    public void status(String value) {
                        runOnUiThread(()->{
                            transfer.status(value);
                            DownloadService.progress(name+" • "+value,-1);
                        });
                    }
                    public void update(long bytes,long size) throws IOException {transfer.update(bytes,size);}
                };
                listener.check();
                listener.status("Connecting…");
                new Fetch(new URL(url),agent,cookie).run(tmp,listener);
                listener.check();
                listener.status("Checking file…");
                store(tmp,name,transfer);
            } finally { tmp.delete(); }
        } catch(Exception e) {
            failure=e.getMessage()==null?"Download error":e.getMessage();
            if(!transfer.cancelled) error(e);
        } finally {
            String message=failure;
            runOnUiThread(()->transfer.finish(message));
        }
    }
    void save(InputStream source,String name) throws Exception {
        File tmp=File.createTempFile("incoming",".part",getCacheDir());
        try {
            try(InputStream in=source; OutputStream out=new FileOutputStream(tmp)) {
                byte[] buf=new byte[65536]; int n; long total=0;
                while ((n=in.read(buf))!=-1) {
                    if ((total+=n)>1073741824L) throw new IOException("File exceeds 1 GB");
                    out.write(buf,0,n);

                }

            }
            store(tmp,name,null);
        } finally { tmp.delete(); }
    }
    void store(File tmp,String name,Transfer transfer) throws Exception {
        synchronized(Main.class) {
            String type=Formats.detect(tmp);
            if(transfer!=null && (type.equals("html")||type.equals("txt")) && !name.toLowerCase(Locale.ROOT).matches(".*[.](txt|html?)"))
                throw new IOException("The server returned a web page or text instead of the comic.");
            if(type.matches("pdf|cbz")) try(Book check=new Book(tmp)) {check.count();}
            if(name==null)name="Book";
            String clean=name.replaceAll("(?i)\\.("+Formats.EXT+"|zip|rar|7z|tar|jpeg|htm)$","").replaceAll("[^a-zA-Z0-9 ._#()_-]","_").trim();
            if (clean.isEmpty()) clean="Comic";
            clean=clean.substring(0,Math.min(100,clean.length()));
            File dest;
            int n=1;
            do {
                dest=new File(getFilesDir(),clean+(n==1?"":" ("+n+")")+"."+type.toLowerCase(Locale.ROOT));
                n++;
            } while(dest.exists());
            if(transfer!=null) transfer.commit(tmp,dest);
            else if(!tmp.renameTo(dest)) throw new IOException("Cannot save file");
            runOnUiThread(()->{ if(isDestroyed()) return; toast("Saved to Read Comics"); if(manager!=null && transfer==null) manager.refresh(); if(screen==2 && !isDestroyed()) shelf(); });
        }
    }
    void shelf() {
        clear(2); title("Read Comics");
        LinearLayout row=bar();
        slot(row,button("Home",this::home));
        slot(row,button("Import file",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1)));
        slot(row,button("Folder",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),2)));
        File[] books=getFilesDir().listFiles(f->ComicProvider.valid(f.getName()));
        if (books==null || books.length==0) {
            TextView empty=new TextView(this); empty.setGravity(Gravity.CENTER);
            empty.setText("No comics yet.\nDownload a comic, import a book or choose an image folder.");
            fill(empty); return;
        }
        Arrays.sort(books,Comparator.comparing(f->Book.key(f.getName())));
        List<String> labels=new ArrayList<>();
        for(File f:books) {
            String ext=Formats.ext(f.getName());
            String detail=ext.equals("djvu")?"External reader":ext.equals("cbr")?"Compressed RAR needs another reader":ext.matches("txt|html|fb2|mobi|azw3")?"Document":
                (ext.equals("epub")?"Chapter ":"Page ")+(1+prefs.getInt(f.getName(),0));
            labels.add(f.getName()+"\n"+detail);
        }
        ListView list=new ListView(this);
        list.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,labels));
        list.setOnItemClickListener((parent,v,i,id)->open(books[i]));
        list.setOnItemLongClickListener((parent,v,i,id)->{
            File f=books[i];
            removeBook(f);
            return true;
        });
        fill(list);
    }
    protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        if(code==2) files.execute(()->importFolder(uri));
        else if(code==1) importUri(uri);
    }
    void importUri(Uri uri) {
        files.execute(()->{
            try {
                String name="Comic";
                try(android.database.Cursor c=getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)) {
                    if(c!=null && c.moveToFirst()) name=c.getString(0);
                }
                save(getContentResolver().openInputStream(uri),name);
            } catch(Exception e) { error(e); }
        });
    }
    void external(File f) {
        Uri uri=new Uri.Builder().scheme("content").authority(ComicProvider.AUTH).appendPath(f.getName()).build();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,Formats.mime(f.getName()))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch(ActivityNotFoundException e) {
            toast("Install a reader for "+Formats.ext(f.getName()).toUpperCase(Locale.ROOT)+" files to open this book.");
        }
    }
    void fallback(File f) {
        new AlertDialog.Builder(this).setTitle("Open with another reader?")
            .setMessage("Old Rack Plus couldn't decode this file. The original is saved in your library.")
            .setNegativeButton("Cancel",null).setPositiveButton("Open with…",(d,i)->external(f)).show();
    }
    void importFolder(Uri tree) {
        File tmp=null;
        try {
            String rootId=DocumentsContract.getTreeDocumentId(tree);
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,rootId);
            tmp=File.createTempFile("folder",".zip",getCacheDir());
            long remaining=1073741824L;
            int count=0;
            try(android.database.Cursor c=getContentResolver().query(children,new String[]{"document_id","_display_name","mime_type"},null,null,null);
                ZipOutputStream out=new ZipOutputStream(new FileOutputStream(tmp))){
                byte[] buf=new byte[32768];
                while(c!=null && c.moveToNext()){
                    String name=c.getString(1);
                    if(name==null || !name.matches("(?i).*\\.(jpe?g|png|webp|avif|heic|bmp|gif)"))continue;
                    Uri item=DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0));
                    try(InputStream in=getContentResolver().openInputStream(item)){
                        out.putNextEntry(new ZipEntry(name.replace('/','_')));
                        for(int n;(n=in.read(buf))!=-1;){
                            if((remaining-=n)<0)throw new IOException("Folder exceeds 1 GB");
                            out.write(buf,0,n);
                        }
                        out.closeEntry();count++;
                    }
                }
            }
            if(count==0)throw new IOException("No images in this folder");
            store(tmp,rootId.substring(Math.max(rootId.lastIndexOf('/'),rootId.lastIndexOf(':'))+1),null);
        }catch(Exception e){error(e);}
        finally{if(tmp!=null)tmp.delete();}
    }
    void document(File file) {
        clear(4);
        int id=generation;
        LinearLayout row=bar();
        Button prev=button("‹ Prev",()->{}), next=button("Next ›",()->{});
        Button middle=button("Library",this::shelf);
        slot(row,prev);slot(row,middle);slot(row,next);
        boolean epub=file.getName().endsWith(".epub");
        if(!epub){prev.setVisibility(View.GONE);next.setVisibility(View.GONE);}
        WebView view=new WebView(this);
        web=view; fill(view);
        WebSettings settings=view.getSettings();
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
        settings.setJavaScriptEnabled(false);settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);settings.setTextZoom(120);
        view.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
            public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                Uri uri=r.getUrl();
                if(epub && "book.invalid".equals(uri.getHost()) && uri.getPath()!=null && uri.getPath().length()>1){
                    try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(file)){
                        String path=uri.getPath().substring(1);
                        java.util.zip.ZipEntry entry=z.getEntry(path);
                        String mime=URLConnection.guessContentTypeFromName(path);
                        if(path.endsWith(".css"))mime="text/css";
                        if(path.endsWith(".svg"))mime="image/svg+xml";
                        if(entry!=null && entry.getSize()>0 && entry.getSize()<=12<<20 && mime!=null){
                            byte[] bytes=new byte[(int)entry.getSize()];
                            try(DataInputStream in=new DataInputStream(z.getInputStream(entry))){in.readFully(bytes);}
                            return new WebResourceResponse(mime,null,new ByteArrayInputStream(bytes));
                        }
                    }catch(Exception ignored){}
                }
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
        });
        pages.execute(()->{
            try{
                List<String> chapters=epub?Documents.chapters(file):Collections.singletonList(null);
                class Load {
                    void show(int index){
                        if(index<0 || index>=chapters.size())return;
                        pages.execute(()->{
                            try{
                                String path=chapters.get(index);
                                String html=Documents.chapter(file,path);
                                String base=new URI("https","book.invalid","/"+(path==null?"":path),null).toASCIIString();
                                runOnUiThread(()->{
                                    if(id!=generation)return;
                                    prev.setEnabled(index>0);next.setEnabled(index+1<chapters.size());
                                    prev.setOnClickListener(v->show(index-1)); next.setOnClickListener(v->show(index+1));
                                    if(epub)middle.setText((index+1)+" / "+chapters.size());
                                    prefs.edit().putInt(file.getName(),index).apply();
                                    view.loadDataWithBaseURL(base,"<meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; img-src 'self' data:; style-src 'self' 'unsafe-inline'\"><style>img,svg{max-width:100%;height:auto}body{line-height:1.55;overflow-wrap:anywhere}</style>"+html,"text/html","UTF-8",null);
                                });
                            }catch(Exception e){runOnUiThread(()->{if(id==generation)fallback(file);});}
                        });
                    }
                }
                new Load().show(Math.min(chapters.size()-1,prefs.getInt(file.getName(),0)));
            }catch(Exception e){runOnUiThread(()->{if(id==generation){shelf();fallback(file);}});}
        });
    }
    void open(File f) {
        String ext=Formats.ext(f.getName());
        if(ext.equals("djvu")) { external(f); return; }
        if(ext.matches("epub|txt|html|fb2|mobi|azw3")) { document(f); return; }
        clear(3); current=f;
        int id=generation;
        LinearLayout row=bar();
        slot(row,button("‹ Prev",()->render(page-1)));
        counter=button("Loading…",this::shelf);
        slot(row,counter);
        slot(row,button("Next ›",()->render(page+1)));
        image=new PageView(this,delta->render(page+delta),()->row.setVisibility(row.isShown()?View.GONE:View.VISIBLE));
        fill(image);
        pages.execute(()->{
            try {
                Book b=new Book(f);
                runOnUiThread(()->{
                    if(id!=generation) { try { b.close(); } catch(IOException ignored){} return; }
                    book=b;
                    render(Math.min(b.count()-1,prefs.getInt(f.getName(),0)));
                });
            } catch(Exception | LinkageError e) {
                runOnUiThread(()->{ if(id==generation) { shelf(); fallback(f); } });
            }
        });
    }
    void render(int index) {
        Book b=book;
        if(b==null || index<0 || index>=b.count()) return;
        page=index;
        int serial=++request;
        counter.setText("Loading…");
        pages.execute(()->{
            try {
                Bitmap bitmap=b.render(index);
                runOnUiThread(()->{
                    if(b!=book || request!=serial) { bitmap.recycle(); return; }
                    image.show(bitmap);
                    counter.setText((index+1)+" / "+b.count());
                    prefs.edit().putInt(current.getName(),index).apply();
                });
            } catch(Exception e) {
                runOnUiThread(()->{ if(b==book && request==serial) {
                    image.show(null); counter.setText("Error"); fallback(current);
                }});
            }
        });
    }
    void back() {
        if(screen==3 || screen==4) shelf();
        else if(screen==1 && web.canGoBack()) web.goBack();
        else if(screen!=0) home();
        else finish();
    }
    public void onBackPressed() { back(); }
    protected void onDestroy() {
        for(Transfer t:transfers) t.dialog.dismiss();
        clear(-1); pages.shutdown(); files.shutdown(); super.onDestroy();
    }
}
