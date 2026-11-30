package com.jartools.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.os.SystemClock;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Unduhan di latar belakang dengan notifikasi progres (dipicu dari panel Bagikan). */
public class DownloadService extends Service{
    static final String ACTION_START="com.jartools.app.DL_START",ACTION_CANCEL="com.jartools.app.DL_CANCEL";
    private static final String CH_PROGRESS="jt_progress",CH_DONE="jt_done";
    private static final int FG_ID=4100;

    private static final class Task{String kind,url,title,plat,mediaUrl;String[] urls;boolean[] vid;}

    private final ExecutorService exec=Executors.newSingleThreadExecutor();
    private final AtomicInteger pending=new AtomicInteger(0),doneId=new AtomicInteger(4200);
    private volatile String currentPid=null;private volatile boolean cancelled=false;
    private volatile java.lang.Process currentProc=null;
    private NotificationManager nm;private long lastNotif=0L;

    /** Unduh lewat yt-dlp. kind: "mp4" atau "mp3". */
    static void start(Context c,String url,String kind,String title){
        launch(c,new Intent(c,DownloadService.class).setAction(ACTION_START).putExtra("kind",kind).putExtra("url",url).putExtra("title",title==null?"":title));
    }
    /** Unduh foto/video terpilih dari slideshow atau carousel. */
    static void startPhotos(Context c,String plat,String title,String[] urls,boolean[] vid){
        launch(c,new Intent(c,DownloadService.class).setAction(ACTION_START).putExtra("kind","photos").putExtra("plat",plat).putExtra("title",title==null?"":title).putExtra("urls",urls).putExtra("vid",vid));
    }
    /** Unduh video dari URL langsung (mis. Instagram). audio=true: konversi ke MP3. */
    static void startDirect(Context c,String plat,String title,String mediaUrl,boolean audio){
        launch(c,new Intent(c,DownloadService.class).setAction(ACTION_START).putExtra("kind",audio?"dmp3":"dmp4").putExtra("plat",plat).putExtra("title",title==null?"":title).putExtra("media_url",mediaUrl));
    }
    private static void launch(Context c,Intent i){ContextCompat.startForegroundService(c,i);}

    @Override public void onCreate(){
        super.onCreate();
        nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if(Build.VERSION.SDK_INT>=26&&nm!=null){
            nm.createNotificationChannel(new NotificationChannel(CH_PROGRESS,"Progres unduhan",NotificationManager.IMPORTANCE_LOW));
            nm.createNotificationChannel(new NotificationChannel(CH_DONE,"Unduhan selesai",NotificationManager.IMPORTANCE_DEFAULT));
        }
    }

    @Override public IBinder onBind(Intent intent){return null;}

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null){if(pending.get()==0)stopSelf();return START_NOT_STICKY;}
        String action=intent.getAction();
        if(ACTION_CANCEL.equals(action)){cancelCurrent();return START_NOT_STICKY;}
        if(ACTION_START.equals(action)){
            final Task t=new Task();
            t.kind=intent.getStringExtra("kind");t.url=intent.getStringExtra("url");t.title=intent.getStringExtra("title");t.plat=intent.getStringExtra("plat");
            t.mediaUrl=intent.getStringExtra("media_url");t.urls=intent.getStringArrayExtra("urls");t.vid=intent.getBooleanArrayExtra("vid");
            pending.incrementAndGet();
            Notification n=progressNotif("Menyiapkan unduhan…",t.title==null?"":t.title,0,true);
            if(Build.VERSION.SDK_INT>=29)startForeground(FG_ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);else startForeground(FG_ID,n);
            exec.execute(()->runTask(t));
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy(){super.onDestroy();exec.shutdownNow();}

    private void cancelCurrent(){
        cancelled=true;String p=currentPid;
        if(p!=null){try{YoutubeDL.getInstance().destroyProcessById(p);}catch(Exception ignored){}}
        java.lang.Process pr=currentProc;if(pr!=null)pr.destroy();
    }

    private PendingIntent openAppIntent(){
        Intent open=new Intent(this,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification progressNotif(String title,String text,int pct,boolean indet){
        Intent cancel=new Intent(this,DownloadService.class).setAction(ACTION_CANCEL);
        PendingIntent cp=PendingIntent.getService(this,1,cancel,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this,CH_PROGRESS).setSmallIcon(R.drawable.ic_download).setContentTitle(title).setContentText(text)
            .setContentIntent(openAppIntent()).setOnlyAlertOnce(true).setOngoing(true).setColor(0xFFFF4D94)
            .setProgress(100,pct,indet).addAction(0,"Batal",cp).build();
    }

    private void showProgress(String title,String text,int pct,boolean indet){
        long now=SystemClock.elapsedRealtime();
        if(now-lastNotif<700&&pct<100&&!indet)return;
        lastNotif=now;
        if(nm!=null)nm.notify(FG_ID,progressNotif(title,text,pct,indet));
    }

    private void showResult(String title,String text){
        if(nm==null)return;
        nm.notify(doneId.incrementAndGet(),new NotificationCompat.Builder(this,CH_DONE).setSmallIcon(R.drawable.ic_download).setContentTitle(title).setContentText(text)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(openAppIntent()).setAutoCancel(true).setColor(0xFFFF4D94).build());
    }

    private void runTask(Task t){
        cancelled=false;
        final String kind=t.kind==null?"":t.kind;
        final boolean audio=kind.equals("mp3")||kind.equals("dmp3");
        final String plat=(t.plat!=null&&!t.plat.isEmpty())?t.plat:Util.platform(t.url==null?"":t.url);
        final String shownTitle=(t.title==null||t.title.isEmpty())?(t.url==null?plat:t.url):t.title;
        try{
            showProgress("Menyiapkan unduhan…",shownTitle,0,true);
            if(kind.equals("photos"))runPhotos(t,plat,shownTitle);
            else if(kind.equals("dmp4")||kind.equals("dmp3"))runDirect(t,audio,plat,shownTitle);
            else runYtdlp(t,audio,plat,shownTitle);
        }catch(Throwable e){
            if(cancelled)showResult("Unduhan dibatalkan",shownTitle);
            else showResult("Unduhan gagal",Util.safeMessage(e));
        }finally{
            currentPid=null;currentProc=null;
            if(pending.decrementAndGet()<=0){stopForeground(Service.STOP_FOREGROUND_REMOVE);stopSelf();}
        }
    }

    // ───────── yt-dlp (TikTok, YouTube, dll) ─────────
    private void runYtdlp(Task t,final boolean audio,String plat,final String shownTitle)throws Exception{
        final String label=(audio?"Musik MP3":"Video MP4")+" · "+plat;
        try{YoutubeDL.getInstance().init(getApplicationContext());}catch(Exception ignored){}
        try{FFmpeg.getInstance().init(getApplicationContext());}catch(Exception ignored){}
        File base=getExternalFilesDir(audio?Environment.DIRECTORY_MUSIC:Environment.DIRECTORY_MOVIES);
        if(base==null)base=new File(getFilesDir(),"dl");
        File dir=new File(base,plat+(audio?"Audio":""));dir.mkdirs();
        Set<String> old=new HashSet<>();File[] before=dir.listFiles();if(before!=null)for(File f:before)old.add(f.getName());
        final String pid="JarToolsSvc"+System.currentTimeMillis();currentPid=pid;
        YoutubeDLRequest req=new YoutubeDLRequest(t.url);
        req.addOption("--no-playlist");req.addOption("--no-mtime");
        if(audio){req.addOption("-x");req.addOption("--audio-format","mp3");req.addOption("--audio-quality","192K");}
        else{req.addOption("-f",Util.FORMAT);req.addOption("--merge-output-format","mp4");}
        req.addOption("--newline");req.addOption("-o",new File(dir,"%(title).70s [%(id)s].%(ext)s").getAbsolutePath());
        YoutubeDL.getInstance().execute(req,pid,(progress,eta,line)->{
            int pct=progress==null?0:Math.max(0,Math.min(100,progress.intValue()));
            showProgress("Mengunduh "+label,shownTitle+" · "+pct+"%",pct,false);
            return kotlin.Unit.INSTANCE;
        });
        File result=Util.newest(dir,old,audio?".mp3":null);
        if(result==null)throw new IOException(audio?"File MP3 hasil konversi tidak ditemukan.":"File video hasil unduhan tidak ditemukan.");
        showProgress("Menyimpan "+label,shownTitle,100,true);
        String name=audio?Util.outName("Musik","mp3"):Util.outName("Video","mp4");
        if(audio)Util.saveAudio(this,result,name,"Music/JarTools/"+plat);else Util.saveVideo(this,result,name,"Movies/JarTools/"+plat);
        long sz=result.length();result.delete();
        Util.addHistory(this,"tiktok",(audio?"Audio: ":"Video: ")+shownTitle,Util.formatBytes(sz)+" · "+(audio?"MP3":"MP4"));
        finishOk(audio,name,sz);
    }

    private void finishOk(boolean audio,String name,long sz){
        showResult("Selesai · "+(audio?"Musik":"Video"),name+" · "+Util.formatBytes(sz)+" · tersimpan di "+(audio?"perangkat":"Galeri"));
    }

    // ───────── foto slide / carousel ─────────
    private void runPhotos(Task t,String plat,String title)throws Exception{
        File dir=new File(getCacheDir(),"svcphotos");dir.mkdirs();Util.clearDir(dir);
        int total=t.urls==null?0:t.urls.length;
        if(total==0)throw new IOException("Tidak ada foto yang dipilih.");
        String st=Util.stamp();int saved=0;
        for(int i=0;i<total;i++){
            if(cancelled)throw new IOException("Dibatalkan");
            showProgress("Mengunduh "+(i+1)+" dari "+total,title,i*100/total,false);
            boolean isV=t.vid!=null&&i<t.vid.length&&t.vid[i];
            String bn="JarTools_"+(isV?"Video":"Foto")+"_"+st+"_"+String.format(Locale.US,"%02d",i+1);
            File f;
            if(t.urls[i].startsWith("ytdl:")){currentPid="JarToolsHls"+System.currentTimeMillis();f=Util.downloadHls(getApplicationContext(),t.urls[i].substring(5),dir,bn,currentPid);}
            else f=Util.downloadMedia(t.urls[i],dir,bn);
            try{
                if(f.getName().endsWith(".mp4"))Util.saveVideo(this,f,f.getName(),"Movies/JarTools/"+plat);
                else Util.saveImage(this,f,f.getName(),"Pictures/JarTools/"+plat);
                saved++;
            }finally{f.delete();}
        }
        Util.addHistory(this,"tiktok","Foto: "+title,saved+" item");
        showResult("Selesai · "+saved+" item","Tersimpan di Galeri (Pictures/JarTools/"+plat+")");
    }

    // ───────── video dari URL langsung (Instagram) ─────────
    private void runDirect(Task t,boolean audio,String plat,String title)throws Exception{
        if(t.mediaUrl==null||t.mediaUrl.isEmpty())throw new IOException("URL media tidak ditemukan.");
        File dir=new File(getCacheDir(),"svcdirect");dir.mkdirs();Util.clearDir(dir);
        File src=new File(dir,"media.mp4");
        String label=(audio?"Musik MP3":"Video MP4")+" · "+plat;
        HttpURLConnection c=(HttpURLConnection)new URL(t.mediaUrl).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent",Util.UA);c.setRequestProperty("Referer",Util.refererFor(t.mediaUrl));
        int rc=c.getResponseCode();if(rc>=400)throw new IOException("Server menolak unduhan (kode "+rc+")");
        long total=c.getContentLengthLong();long done=0;
        try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(src)){
            byte[] buf=new byte[32768];int n;
            while((n=in.read(buf))>0){
                if(cancelled)throw new IOException("Dibatalkan");
                out.write(buf,0,n);done+=n;
                if(total>0)showProgress("Mengunduh "+label,title+" · "+(int)Math.min(99,done*100/total)+"%",(int)Math.min(99,done*100/total),false);
            }
        }
        try{
            if(!audio){
                showProgress("Menyimpan "+label,title,100,true);
                String name=Util.outName("Video","mp4");
                Util.saveVideo(this,src,name,"Movies/JarTools/"+plat);
                long sz=src.length();
                Util.addHistory(this,"tiktok","Video: "+title,Util.formatBytes(sz)+" · MP4");
                finishOk(false,name,sz);
            }else{
                showProgress("Mengonversi ke MP3",title,100,true);
                File bin=Util.findFfmpegBinary(this);if(bin==null)throw new IOException("FFmpeg belum siap. Buka aplikasi Jar Tools dulu satu kali.");
                String name=Util.outName("Musik","mp3");File mp3=new File(dir,name);
                ProcessBuilder pb=new ProcessBuilder(bin.getAbsolutePath(),"-y","-hide_banner","-nostdin","-i",src.getAbsolutePath(),"-vn","-c:a","libmp3lame","-b:a","192k",mp3.getAbsolutePath());
                pb.redirectErrorStream(true);Util.applyFfmpegEnv(this,pb,bin);
                java.lang.Process p=pb.start();currentProc=p;
                try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){while(r.readLine()!=null){}}
                int ec=p.waitFor();currentProc=null;
                if(cancelled)throw new IOException("Dibatalkan");
                if(ec!=0||!mp3.isFile()||mp3.length()==0)throw new IOException("Konversi MP3 gagal (exit "+ec+"). Video mungkin tanpa audio.");
                Util.saveAudio(this,mp3,name,"Music/JarTools/"+plat);
                long sz=mp3.length();
                Util.addHistory(this,"tiktok","Audio: "+title,Util.formatBytes(sz)+" · MP3");
                finishOk(true,name,sz);
            }
        }finally{Util.clearDir(dir);}
    }
}
