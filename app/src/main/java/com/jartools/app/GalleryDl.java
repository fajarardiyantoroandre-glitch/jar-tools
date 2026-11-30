package com.jartools.app;

import android.content.Context;
import android.content.pm.PackageInfo;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Engine kedua: gallery-dl, dijalankan lewat runtime Python milik yt-dlp (youtubedl-android).
 * Dipakai sebagai cadangan untuk membaca metadata ukuran & bitrate ketika yt-dlp tidak memberikannya.
 * Paket Python gallery-dl (pylib.zip) dibundel saat build oleh jt.sh ke assets/gallerydl/.
 */
final class GalleryDl{
    private GalleryDl(){}
    private static volatile String lastLog="";
    static String lastLog(){return lastLog;}

    static boolean hasBundle(Context c){
        try{String[] l=c.getAssets().list("gallerydl");if(l!=null)for(String s:l)if(s.equals("pylib.zip"))return true;}catch(Exception ignored){}
        return false;
    }

    /** Salin pylib.zip dari aset ke penyimpanan privat (diperbarui bila aplikasi diperbarui). */
    private static File libZip(Context c)throws Exception{
        File dir=new File(c.getFilesDir(),"gallerydl");dir.mkdirs();
        File out=new File(dir,"pylib.zip");
        PackageInfo pi=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
        if(out.isFile()&&out.length()>0&&out.lastModified()>=pi.lastUpdateTime)return out;
        try(InputStream in=c.getAssets().open("gallerydl/pylib.zip");OutputStream os=new FileOutputStream(out)){Util.copy(in,os);}
        return out;
    }

    private static File pythonBin(Context c){
        File nl=new File(c.getApplicationInfo().nativeLibraryDir);
        File f=new File(nl,"libpython.so");if(f.isFile())return f;
        File[] fs=nl.listFiles();
        if(fs!=null)for(File x:fs)if(x.isFile()&&x.getName().startsWith("libpython"))return x;
        return null;
    }

    private static File findPyHome(File dir,int depth){
        if(dir==null||!dir.isDirectory()||depth>6)return null;
        File lib=new File(dir,"lib");
        File[] l=lib.listFiles();
        if(l!=null)for(File x:l)if(x.isDirectory()&&x.getName().startsWith("python3"))return dir;
        File[] fs=dir.listFiles();
        if(fs!=null)for(File f:fs)if(f.isDirectory()){File r=findPyHome(f,depth+1);if(r!=null)return r;}
        return null;
    }

    private static File pythonHome(Context c){
        File base=new File(c.getNoBackupFilesDir(),"youtubedl-android");
        File py=new File(base,"packages/python");
        File h=findPyHome(py.isDirectory()?py:base,0);
        return h;
    }

    private static File ytdlpZip(Context c){
        File base=new File(c.getNoBackupFilesDir(),"youtubedl-android");
        File f=Util.findNamedFile(base,"yt-dlp",0);
        return (f!=null&&f.length()>500000)?f:null;
    }

    /** Jalankan "python -m gallery_dl <args>" dan kembalikan stdout. */
    static String run(Context c,List<String> args,int timeoutSec)throws Exception{
        File py=pythonBin(c);if(py==null)throw new IOException("Runtime Python tidak ditemukan.");
        File home=pythonHome(c);if(home==null)throw new IOException("Python runtime belum diekstrak. Buka aplikasi dulu sampai yt-dlp siap.");
        File zip=libZip(c);
        ArrayList<String> cmd=new ArrayList<>();cmd.add(py.getAbsolutePath());cmd.add("-m");cmd.add("gallery_dl");cmd.addAll(args);
        ProcessBuilder pb=new ProcessBuilder(cmd);
        Map<String,String> env=pb.environment();
        StringBuilder ld=new StringBuilder(new File(home,"lib").getAbsolutePath()).append(':').append(c.getApplicationInfo().nativeLibraryDir);
        LinkedHashSet<String> dirs=new LinkedHashSet<>();Util.collectSoDirs(new File(c.getNoBackupFilesDir(),"youtubedl-android"),0,dirs);
        for(String d:dirs)ld.append(':').append(d);
        env.put("LD_LIBRARY_PATH",ld.toString());
        env.put("PYTHONHOME",home.getAbsolutePath());
        StringBuilder pp=new StringBuilder(zip.getAbsolutePath());
        File ytz=ytdlpZip(c);if(ytz!=null)pp.append(':').append(ytz.getAbsolutePath());   // gallery-dl memakai yt-dlp untuk sebagian situs
        env.put("PYTHONPATH",pp.toString());
        File cert=Util.findNamedFile(home,"cert.pem",0);
        if(cert!=null){env.put("SSL_CERT_FILE",cert.getAbsolutePath());env.put("REQUESTS_CA_BUNDLE",cert.getAbsolutePath());}
        File hd=new File(c.getFilesDir(),"gallerydl/home");hd.mkdirs();
        env.put("HOME",hd.getAbsolutePath());env.put("TMPDIR",c.getCacheDir().getAbsolutePath());
        env.put("PYTHONDONTWRITEBYTECODE","1");env.put("PYTHONIOENCODING","utf-8");env.put("PYTHONUNBUFFERED","1");
        final java.lang.Process p=pb.start();
        final StringBuilder so=new StringBuilder(),se=new StringBuilder();
        Thread to=new Thread(()->pump(p.getInputStream(),so));Thread te=new Thread(()->pump(p.getErrorStream(),se));to.start();te.start();
        final long limit=timeoutSec*1000L;
        Thread killer=new Thread(()->{try{Thread.sleep(limit);}catch(InterruptedException e){return;}p.destroy();});killer.start();
        int ec=p.waitFor();killer.interrupt();to.join(2000);te.join(2000);
        String err=se.toString();
        lastLog="exit="+ec+"\n"+(err.length()>1500?err.substring(err.length()-1500):err)+"\n--stdout--\n"+(so.length()>1200?so.substring(0,1200):so.toString());
        android.util.Log.i("JarTools","gallery-dl "+lastLog);
        if(ec!=0&&so.length()==0){
            String tail=err.trim();if(tail.length()>300)tail=tail.substring(tail.length()-300);
            throw new IOException("gallery-dl gagal (exit "+ec+"). "+tail);
        }
        return so.toString();
    }

    private static void pump(InputStream in,StringBuilder out){
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,"UTF-8"))){
            char[] buf=new char[8192];int n;
            while((n=r.read(buf))>0){if(out.length()<3000000)out.append(buf,0,n);}
        }catch(Exception ignored){}
    }

    // ───────── metadata ukuran & bitrate ─────────
    private static final class Cand{String path;double v;Cand(String p,double v){path=p;this.v=v;}}

    private static void scan(Object node,String path,List<Cand> sizes,List<Cand> brs,int depth){
        if(depth>12||node==null)return;
        if(node instanceof JSONObject){
            JSONObject o=(JSONObject)node;Iterator<String> it=o.keys();
            while(it.hasNext()){
                String k=it.next();Object v=o.opt(k);String kl=k.toLowerCase(Locale.US);String p=path+"/"+kl;
                if(v instanceof Number||(v instanceof String&&((String)v).matches("\\d{3,}"))){
                    double d=v instanceof Number?((Number)v).doubleValue():Double.parseDouble((String)v);
                    if(kl.equals("filesize")||kl.equals("file_size")||kl.equals("filesize_approx")||kl.equals("datasize")||kl.equals("data_size")||kl.equals("content_length")||kl.equals("contentlength")||kl.equals("size")){
                        if(d>=200000)sizes.add(new Cand(p,d));
                    }else if(kl.equals("bitrate")||kl.equals("bit_rate")||kl.equals("tbr")||kl.equals("vbr")){
                        if(d>0)brs.add(new Cand(p,d<20000?d*1000:d));   // kbps -> bps
                    }
                }else if(v instanceof JSONObject||v instanceof JSONArray)scan(v,p,sizes,brs,depth+1);
            }
        }else if(node instanceof JSONArray){
            JSONArray a=(JSONArray)node;for(int i=0;i<a.length()&&i<200;i++)scan(a.opt(i),path,sizes,brs,depth+1);
        }
    }

    /** Cari rendisi di "bitrateInfo" yang URL-nya sama dengan berkas yang akan diunduh gallery-dl. */
    private static long[] matchRendition(Object node,String murl,int depth){
        if(depth>12||node==null||murl.isEmpty())return null;
        String mpath=murl.contains("?")?murl.substring(0,murl.indexOf('?')):murl;
        if(node instanceof JSONObject){
            JSONObject o=(JSONObject)node;Iterator<String> it=o.keys();
            while(it.hasNext()){
                String k=it.next();Object v=o.opt(k);
                if(k.equalsIgnoreCase("bitrateInfo")&&v instanceof JSONArray){
                    JSONArray arr=(JSONArray)v;
                    for(int i=0;i<arr.length();i++){
                        JSONObject e=arr.optJSONObject(i);if(e==null)continue;
                        JSONObject pa=e.optJSONObject("PlayAddr");if(pa==null)pa=e.optJSONObject("playAddr");if(pa==null)continue;
                        boolean hit=false;
                        JSONArray ul=pa.optJSONArray("UrlList");if(ul==null)ul=pa.optJSONArray("urlList");
                        if(ul!=null)for(int j=0;j<ul.length()&&!hit;j++){String u=ul.optString(j);String up=u.contains("?")?u.substring(0,u.indexOf('?')):u;if(!up.isEmpty()&&(up.equals(mpath)||mpath.contains(up)||up.contains(mpath)))hit=true;}
                        String uri=pa.optString("Uri","");if(!hit&&!uri.isEmpty()&&murl.contains(uri))hit=true;
                        if(hit){
                            long size=0;try{size=Long.parseLong(String.valueOf(pa.opt("DataSize")).trim());}catch(Exception ignored){}
                            long br=e.optLong("Bitrate",0);
                            return new long[]{size,br};
                        }
                    }
                }else if(v instanceof JSONObject||v instanceof JSONArray){long[] r=matchRendition(v,murl,depth+1);if(r!=null)return r;}
            }
        }else if(node instanceof JSONArray){
            JSONArray a=(JSONArray)node;for(int i=0;i<a.length()&&i<200;i++){long[] r=matchRendition(a.opt(i),murl,depth+1);if(r!=null)return r;}
        }
        return null;
    }

    private static JSONArray parseDump(String out)throws Exception{
        int s=out.indexOf('['),e=out.lastIndexOf(']');
        if(s<0||e<s)throw new IOException("Keluaran gallery-dl bukan JSON.");
        return new JSONArray(out.substring(s,e+1));
    }

    private static long[] pick(List<Cand> sizes,List<Cand> brs,double durationSec){
        double size=0,br=0;boolean inconsistent=false;
        if(!sizes.isEmpty()&&!brs.isEmpty()&&durationSec>0){
            // pilih pasangan yang konsisten: ukuran ≈ bitrate × durasi
            double bestErr=1e18;
            for(Cand s:sizes)for(Cand b:brs){double exp=b.v/8.0*durationSec;double err=Math.abs(Math.log(Math.max(s.v,1)/Math.max(exp,1)));if(err<bestErr){bestErr=err;size=s.v;br=b.v;}}
            if(bestErr>0.6){size=0;br=0;inconsistent=true;}   // ukuran tidak cocok dengan bitrate: ukuran itu kemungkinan bukan milik video
        }
        if(br<=0&&!brs.isEmpty())br=brs.get(0).v;
        if(size<=0&&!sizes.isEmpty()&&!inconsistent)size=sizes.get(0).v;
        if(size<=0&&br<=0)return null;
        return new long[]{(long)size,(long)br};
    }

    // ───────── Pinterest: cadangan bila yt-dlp gagal (pin gambar / carousel / video mp4) ─────────
    static final class Media{String thumb="",url="";boolean video;int w,h;}
    static final class Pin{String title="Pin Pinterest",uploader="-";int w,h;final ArrayList<Media> items=new ArrayList<>();}

    /** Hanya link satu pin (bukan pencarian/papan) yang dicoba, supaya tidak mengambil ratusan item. */
    static boolean isPinUrl(String u){
        String l=u==null?"":u.toLowerCase(Locale.US);
        return l.contains("pin.it/")||l.contains("/pin/");
    }

    private static String str(JSONObject o,String k){return(o==null||o.isNull(k))?"":o.optString(k,"").trim();}

    static Pin pinterest(Context c,String url)throws Exception{
        if(!hasBundle(c))throw new IOException("gallery-dl belum dibundel.");
        return parsePin(run(c,java.util.Arrays.asList("-J",url),60));   // -J: ikuti link pendek pin.it
    }

    /** Cari URL mp4 di video_list (HLS tidak bisa diunduh langsung, jadi dipilih mp4 dengan lebar terbesar). */
    private static String pinMp4(Object node,int depth){
        if(depth>8||node==null)return "";
        if(node instanceof JSONObject){
            JSONObject o=(JSONObject)node;
            JSONObject vl=o.optJSONObject("video_list");
            if(vl!=null){
                String best="";int bw=-1;Iterator<String> k=vl.keys();
                while(k.hasNext()){
                    JSONObject f=vl.optJSONObject(k.next());if(f==null)continue;
                    String fu=str(f,"url");if(fu.isEmpty()||!fu.toLowerCase(Locale.US).contains(".mp4"))continue;
                    int w=f.optInt("width",0);if(w>bw){bw=w;best=fu;}
                }
                if(!best.isEmpty())return best;
            }
            Iterator<String> it=o.keys();
            while(it.hasNext()){String r=pinMp4(o.opt(it.next()),depth+1);if(!r.isEmpty())return r;}
        }else if(node instanceof JSONArray){
            JSONArray a=(JSONArray)node;
            for(int i=0;i<a.length()&&i<50;i++){String r=pinMp4(a.opt(i),depth+1);if(!r.isEmpty())return r;}
        }
        return "";
    }

    static Pin parsePin(String out)throws Exception{
        JSONArray arr=parseDump(out);
        Pin p=new Pin();LinkedHashSet<String> seen=new LinkedHashSet<>();
        String err="";boolean gotTitle=false;
        for(int i=0;i<arr.length();i++){
            JSONArray it=arr.optJSONArray(i);if(it==null||it.length()<2)continue;
            int kind=it.optInt(0,0);
            JSONObject meta=it.optJSONObject(it.length()-1);
            if(kind==-1){err=meta==null?"":(!str(meta,"message").isEmpty()?str(meta,"message"):str(meta,"error"));continue;}
            if(meta==null)continue;
            if(!gotTitle&&(kind==2||kind==3)){
                String t=str(meta,"title");if(t.isEmpty())t=str(meta,"description");if(t.isEmpty())t=str(meta,"closeup_description");
                if(!t.isEmpty()){p.title=t.length()>120?t.substring(0,120)+"…":t;gotTitle=true;}
                JSONObject pr=meta.optJSONObject("pinner");String u=str(pr,"username");if(u.isEmpty())u=str(pr,"full_name");
                if(u.isEmpty()){JSONObject b=meta.optJSONObject("board");JSONObject ow=b==null?null:b.optJSONObject("owner");u=str(ow,"username");}
                if(!u.isEmpty())p.uploader=u;
            }
            if(kind!=3||it.length()<3)continue;
            String u=it.optString(1,"");if(u.isEmpty()||u.startsWith("text:"))continue;
            String ext=str(meta,"extension").toLowerCase(Locale.US);
            if(ext.equals("mp3")||ext.equals("m4a")||ext.equals("aac")||ext.equals("ogg")||ext.equals("wav")||ext.equals("txt"))continue;
            boolean hls=u.startsWith("ytdl:");
            boolean video=hls||ext.equals("mp4")||ext.equals("webm")||ext.equals("mov")||ext.equals("m4v");
            String media=u;
            if(hls){media=pinMp4(meta,0);if(media.isEmpty())media=u;}   // tanpa mp4: tetap "ytdl:…m3u8", diunduh lewat yt-dlp
            if(!seen.add(media))continue;
            Media m=new Media();m.url=media;m.video=video;m.w=meta.optInt("width",0);m.h=meta.optInt("height",0);
            if(video){
                String th=str(meta,"thumbnail");
                if(th.isEmpty()){JSONObject im=meta.optJSONObject("images");JSONObject og=im==null?null:im.optJSONObject("orig");th=str(og,"url");}
                m.thumb=th;
            }else m.thumb=media;
            if(p.w<=0&&m.w>0){p.w=m.w;p.h=m.h;}
            p.items.add(m);
        }
        if(p.items.isEmpty()){
            if(!err.isEmpty())throw new IOException("gallery-dl: "+err);
            throw new IOException("Tidak ada media yang bisa diunduh dari pin ini.");
        }
        return p;
    }

    /** Mengembalikan {ukuranByte, bitrateBps} dari metadata gallery-dl, atau null bila tidak tersedia. */
    static long[] sizeBitrate(Context c,String url,double durationSec){
        try{
            if(!hasBundle(c))return null;
            String out=run(c,java.util.Arrays.asList("-j",url),45);
            JSONArray arr=parseDump(out);
            List<Cand> sizes=new ArrayList<>(),brs=new ArrayList<>();
            for(int i=0;i<arr.length();i++){
                JSONArray it=arr.optJSONArray(i);if(it==null||it.length()<2)continue;
                String murl=(it.length()>2&&it.opt(1) instanceof String)?it.optString(1):"";
                JSONObject meta=it.optJSONObject(it.length()-1);if(meta==null)continue;
                long[] m=matchRendition(meta,murl,0);
                if(m!=null&&(m[0]>0||m[1]>0)){lastLog+="\n[cocok rendisi] size="+m[0]+" bitrate="+m[1];return m;}
                scan(meta,"",sizes,brs,0);
                if(!murl.isEmpty()&&sizes.isEmpty()){long n=Util.rangeTotal(murl,null);if(n>=200000)sizes.add(new Cand("/murl",n));}
            }
            return pick(sizes,brs,durationSec);
        }catch(Throwable e){
            lastLog+="\n[gagal] "+e;android.util.Log.w("JarTools","gallery-dl metadata gagal: "+e);
            return null;
        }
    }
}
