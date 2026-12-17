package com.oldrack;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;

public final class DownloadService extends Service {
    private static final String CHANNEL="comic_downloads";
    private static final Map<String,Runnable> pending=new HashMap<>();
    private static final ExecutorService queue=Executors.newSingleThreadExecutor();
    private static DownloadService current;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private long last;

    static void enqueue(Context context,Runnable job) {
        String key=UUID.randomUUID().toString();
        pending.put(key,job);
        try {
            context.startForegroundService(new Intent(context,DownloadService.class).putExtra("job",key));
        } catch(RuntimeException e) { pending.remove(key); throw e; }
    }
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL,"Comic downloads",NotificationManager.IMPORTANCE_LOW));
        startForeground(42,notification("Starting download…",-1));
        current=this;
    }
    private Notification notification(String text,int progress) {
        Intent open=new Intent(this,Main.class).setAction("com.oldrack.DOWNLOADS")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Old Rack • Downloading comics")
            .setContentText(text).setOnlyAlertOnce(true).setOngoing(true)
            .setProgress(100,Math.max(0,progress),progress<0)
            .setContentIntent(PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE))
            .build();
    }
    static void progress(String text,int percent) {
        DownloadService s=current;
        if(s==null) return;
        long now=SystemClock.elapsedRealtime();
        if(percent>=0 && now-s.last<1000) return;
        s.last=now;
        s.getSystemService(NotificationManager.class).notify(42,s.notification(text,percent));
    }
    public int onStartCommand(Intent intent,int flags,int id) {
        Runnable job=pending.remove(intent.getStringExtra("job"));
        queue.execute(()->{
            try { if(job!=null) job.run(); }
            finally { handler.post(()->stopSelfResult(id)); }
        });
        return START_NOT_STICKY;
    }
    public void onTimeout(int id,int type) { stopSelf(); }
    public void onDestroy() { if(current==this) current=null; super.onDestroy(); }
    public IBinder onBind(Intent i) {return null;}
}
