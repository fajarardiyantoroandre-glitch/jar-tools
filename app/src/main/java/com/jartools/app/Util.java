package com.jartools.app;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fungsi bersama untuk panel Bagikan (ShareActivity) dan unduhan latar belakang (DownloadService). */
final class Util{
    private Util(){}
    static final String UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    static final String UA_MOBILE="Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
    static final String FORMAT="bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/b";
    static final String PREF="jartools_settings";

    static class Info{
        String title="-",uploader="-",thumb="",vcodec="",platform="",directVideo="";
        int w,h;double fps,duration;long size;boolean estSize,isPhoto;
        ArrayList<String> photos=new ArrayList<>(),mediaUrls=new ArrayList<>();
        ArrayList<Boolean> isVid=new ArrayList<>();
        String media(int i){return i<mediaUrls.size()?mediaUrls.get(i):photos.get(i);}
        boolean vid(int i){return i<isVid.size()&&isVid.get(i);}
        boolean anyVid(){for(Boolean b:isVid)if(b)return true;return false;}
    }

    static String hostOf(String url){try{return new URL(url).getHost().toLowerCase(Locale.US);}catch(Exception e){return "";}}

    static String platform(String url){
        String h=hostOf(url);
        if(h.endsWith("tiktok.com"))return "TikTok";
        if(h.endsWith("youtube.com")||h.equals("youtu.be"))return "YouTube";
        if(h.endsWith("instagram.com"))return "Instagram";
        if(h.equals("x.com")||h.endsWith(".x.com")||h.endsWith("twitter.com"))return "X";
        if(h.endsWith("facebook.com")||h.equals("fb.watch"))return "Facebook";
        if(h.endsWith("soundcloud.com")||h.equals("snd.sc"))return "SoundCloud";
        if(h.endsWith("pinterest.com")||h.equals("pin.it")||h.contains(".pinterest."))return "Pinterest";
        if(h.endsWith("reddit.com")||h.equals("redd.it"))return "Reddit";
        if(h.endsWith("threads.net")||h.endsWith("threads.com"))return "Threads";
        if(h.endsWith("twitch.tv"))return "Twitch";
        if(h.endsWith("vimeo.com"))return "Vimeo";
        if(h.endsWith("bilibili.com")||h.equals("b23.tv"))return "Bilibili";
        if(h.endsWith("dailymotion.com")||h.equals("dai.ly"))return "Dailymotion";
        if(h.endsWith("snapchat.com"))return "Snapchat";
        return "Web";
    }

    /** Ambil link pertama dari teks yang dibagikan (TikTok biasanya mengirim caption + link). */
    static String extractUrl(String text){
        if(text==null)return null;
        Matcher m=Pattern.compile("https?://[^\\s]+").matcher(text);
        if(!m.find())return null;
        String u=m.group();
        while(u.length()>0&&".,;)]}'\"".indexOf(u.charAt(u.length()-1))>=0)u=u.substring(0,u.length()-1);
        return u.isEmpty()?null:u;
    }

    /** 1080 × 1920 (1080p), dst. dari 144p sampai 4K (berdasarkan sisi pendek). */
    static String resLabel(int w,int h){
        if(w<=0||h<=0)return "—";
        int s=Math.min(w,h);
        String p=s>=2000?"4K":s>=1300?"1440p":s>=1000?"1080p":s>=700?"720p":s>=450?"480p":s>=300?"360p":s>=200?"240p":"144p";
        return w+" × "+h+" ("+p+")";
    }

    static String resolveTikUrl(String url){
        if(!hostOf(url).endsWith("tiktok.com"))return url;
        try{
            String cur=url;
            for(int i=0;i<6;i++){
                if(cur.contains("/photo/")||cur.contains("/video/"))return cur;
                HttpURLConnection c=(HttpURLConnection)new URL(cur).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestProperty("User-Agent",UA);
                int code=c.getResponseCode();String loc=c.getHeaderField("Location");c.disconnect();
                if(code>=300&&code<400&&loc!=null&&!loc.isEmpty())cur=new URL(new URL(cur),loc).toString();else return cur;
            }
            return cur;
        }catch(Exception e){return url;}
    }

    static String readAll(InputStream in)throws IOException{
        StringBuilder sb=new StringBuilder();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,"UTF-8"))){char[] buf=new char[8192];int n;while((n=r.read(buf))>0&&sb.length()<6000000)sb.append(buf,0,n);}
        return sb.toString();
    }

    static String refererFor(String u){String l=u.toLowerCase(Locale.US);return(l.contains("instagram")||l.contains("fbcdn"))?"https://www.instagram.com/":"https://www.tiktok.com/";}

    static Bitmap downloadBitmap(String u){
        if(u==null||u.isEmpty())return null;
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Referer",refererFor(u));
            try(InputStream in=c.getInputStream()){return BitmapFactory.decodeStream(in);}
        }catch(Exception e){return null;}
    }

    /** Thumbnail persegi kecil untuk galeri foto di panel. */
    static Bitmap downloadThumb(String u,int w,int h){
        Bitmap b=downloadBitmap(u);if(b==null)return null;
        try{
            float sc=Math.max((float)w/b.getWidth(),(float)h/b.getHeight());
            int sw=Math.max(1,Math.round(b.getWidth()*sc)),sh=Math.max(1,Math.round(b.getHeight()*sc));
            Bitmap s=Bitmap.createScaledBitmap(b,sw,sh,true);
            int x=Math.max(0,(sw-w)/2),y=Math.max(0,(sh-h)/2);
            return Bitmap.createBitmap(s,x,y,Math.min(w,sw),Math.min(h,sh));
        }catch(Throwable e){return b;}
    }

    // ───────── metadata yt-dlp ─────────
    static Info parseInfo(JSONObject j){
        Info t=new Info();
        t.title=j.isNull("title")?"-":j.optString("title","-");
        t.uploader=j.isNull("uploader")?(j.isNull("channel")?"-":j.optString("channel","-")):j.optString("uploader","-");
        t.thumb=j.isNull("thumbnail")?"":j.optString("thumbnail","");
        t.w=j.optInt("width",0);t.h=j.optInt("height",0);
        t.fps=j.isNull("fps")?0:j.optDouble("fps",0);
        t.vcodec=j.isNull("vcodec")?"":j.optString("vcodec","");
        t.duration=j.isNull("duration")?0:j.optDouble("duration",0);
        double tbr=j.isNull("tbr")?0:j.optDouble("tbr",0);
        long fs=j.optLong("filesize",0);if(fs<=0)fs=j.optLong("filesize_approx",0);
        JSONArray rf=j.optJSONArray("requested_formats");
        if(rf!=null&&rf.length()>0){
            // video + audio digabung: ukuran total = jumlah semua komponen (angka di level atas bisa hanya milik audio)
            long sum=0;boolean est=false;
            for(int i=0;i<rf.length();i++){
                JSONObject f=rf.optJSONObject(i);if(f==null)continue;
                long z=f.optLong("filesize",0);if(z<=0)z=f.optLong("filesize_approx",0);
                if(z<=0&&!f.isNull("tbr")&&t.duration>0){z=(long)(f.optDouble("tbr",0)*1000/8*t.duration);if(z>0)est=true;}
                sum+=z;
                if(t.w<=0&&f.optInt("width",0)>0){t.w=f.optInt("width",0);t.h=f.optInt("height",0);}
                if(t.fps<=0&&!f.isNull("fps"))t.fps=f.optDouble("fps",0);
            }
            if(sum>0){fs=sum;if(est)t.estSize=true;}
        }
        if(fs<=0&&tbr>0&&t.duration>0){fs=(long)(tbr*1000/8*t.duration);t.estSize=true;}
        t.size=fs;
        return t;
    }

    static long rangeTotal(String u,JSONObject hdrs){
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",UA);
            if(hdrs!=null){Iterator<String> it=hdrs.keys();while(it.hasNext()){String k=it.next();if(k.equalsIgnoreCase("Accept-Encoding")||k.equalsIgnoreCase("Range"))continue;c.setRequestProperty(k,hdrs.optString(k));}}
            c.setRequestProperty("Range","bytes=0-0");
            int rc=c.getResponseCode();String cr=c.getHeaderField("Content-Range");long total=0;
            if(cr!=null&&cr.contains("/")){try{total=Long.parseLong(cr.substring(cr.lastIndexOf('/')+1).trim());}catch(Exception ignored){}}
            if(total<=0&&rc==200)total=c.getContentLengthLong();
            c.disconnect();return Math.max(total,0L);
        }catch(Throwable e){return 0L;}
    }

    static void clearDir(File d){File[] fs=d.listFiles();if(fs!=null)for(File f:fs){if(f.isDirectory())clearDir(f);f.delete();}}

    /** Perkiraan ukuran/bitrate dari potongan 3 detik pertama (dipakai bila server tidak memberi ukuran). Mengembalikan {ukuranByte, bitrateBps}. */
    static long[] clipEstimate(Context c,String url,double durationSec){
        File dir=new File(c.getCacheDir(),"sizeprobe");dir.mkdirs();clearDir(dir);
        try{
            YoutubeDLRequest req=new YoutubeDLRequest(url);
            req.addOption("--no-playlist");req.addOption("--no-mtime");req.addOption("--no-warnings");
            req.addOption("-f",FORMAT);req.addOption("--download-sections","*0-3");
            req.addOption("-o",new File(dir,"probe.%(ext)s").getAbsolutePath());
            YoutubeDL.getInstance().execute(req,"JarToolsSizeProbe",(progress,eta,line)->{return kotlin.Unit.INSTANCE;});
            File[] fs=dir.listFiles();
            if(fs!=null)for(File f:fs){
                if(!f.getName().startsWith("probe")||f.length()<=0)continue;
                double clipSec=3.0;
                MediaMetadataRetriever r=new MediaMetadataRetriever();
                try{r.setDataSource(f.getAbsolutePath());String d=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);if(d!=null){double v=Long.parseLong(d.trim())/1000.0;if(v>=0.5)clipSec=v;}}catch(Throwable ignored){}finally{try{r.release();}catch(Throwable ignored2){}}
                long bps=(long)(f.length()*8/clipSec);long size=durationSec>0?(long)(bps/8.0*durationSec):0L;
                return new long[]{size,bps};
            }
        }catch(Throwable e){android.util.Log.w("JarTools","clipEstimate gagal: "+e);}
        finally{clearDir(dir);}
        return null;
    }

    /** Lengkapi ukuran bila kosong: ukuran dari server, lalu perkiraan dari potongan video. */
    static void fillSize(Context c,Info t,JSONObject jo,String url){
        try{
            if(t.size<=0){
                long[] g=GalleryDl.sizeBitrate(c,url,t.duration);
                if(g!=null&&g[0]>0){t.size=g[0];t.estSize=false;}
            }
            if(t.size<=0){
                long sum=0;boolean ok=true;
                JSONArray rf=jo.optJSONArray("requested_formats");
                if(rf!=null&&rf.length()>0){
                    for(int i=0;i<rf.length();i++){
                        JSONObject f=rf.optJSONObject(i);
                        long n=(f==null||f.isNull("url"))?0L:rangeTotal(f.optString("url"),f.optJSONObject("http_headers"));
                        if(n<=0){ok=false;break;}
                        sum+=n;
                    }
                }else if(!jo.isNull("url")){sum=rangeTotal(jo.optString("url"),jo.optJSONObject("http_headers"));ok=sum>0;}
                else ok=false;
                if(ok&&sum>0){t.size=sum;t.estSize=false;}
            }
            if(t.size<=0&&t.duration>0){
                long[] ce=clipEstimate(c,url,t.duration);
                if(ce!=null&&ce[0]>0){t.size=ce[0];t.estSize=true;}
            }
        }catch(Throwable e){android.util.Log.w("JarTools","fillSize gagal: "+e);}
    }

    // ───────── TikTok foto slide ─────────
    static JSONObject findParentWithKey(Object node,String key,int depth){
        if(depth>16)return null;
        if(node instanceof JSONObject){
            JSONObject o=(JSONObject)node;if(o.has(key)&&!o.isNull(key))return o;
            Iterator<String> it=o.keys();while(it.hasNext()){JSONObject r=findParentWithKey(o.opt(it.next()),key,depth+1);if(r!=null)return r;}
        }else if(node instanceof JSONArray){
            JSONArray a=(JSONArray)node;for(int i=0;i<a.length();i++){JSONObject r=findParentWithKey(a.opt(i),key,depth+1);if(r!=null)return r;}
        }
        return null;
    }

    static Info parsePhotoItem(JSONObject item)throws IOException{
        JSONObject ip=item.optJSONObject("imagePost");JSONArray imgs=ip==null?null:ip.optJSONArray("images");
        if(imgs==null||imgs.length()==0)throw new IOException("Tidak ada foto di postingan ini.");
        Info t=new Info();t.isPhoto=true;
        for(int i=0;i<imgs.length();i++){
            JSONObject im=imgs.optJSONObject(i);if(im==null)continue;
            JSONObject iu=im.optJSONObject("imageURL");JSONArray ul=iu==null?null:iu.optJSONArray("urlList");
            if(ul!=null&&ul.length()>0)t.photos.add(ul.optString(0));
        }
        if(t.photos.isEmpty())throw new IOException("URL foto tidak ditemukan di data postingan.");
        t.title=item.isNull("desc")||item.optString("desc","").trim().isEmpty()?"Slideshow TikTok":item.optString("desc","");
        JSONObject au=item.optJSONObject("author");t.uploader=au!=null?au.optString("uniqueId",au.optString("nickname","-")):item.optString("author","-");
        t.thumb=t.photos.get(0);
        return t;
    }

    static Info fetchTikTokPhotos(String url)throws Exception{
        for(String ua:new String[]{UA,UA_MOBILE}){
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent",ua);c.setRequestProperty("Accept-Language","en-US,en;q=0.9");c.setRequestProperty("Accept","text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
                if(c.getResponseCode()>=400)continue;
                String html=readAll(c.getInputStream());
                Matcher m=Pattern.compile("<script id=\"(?:__UNIVERSAL_DATA_FOR_REHYDRATION__|SIGI_STATE)\"[^>]*>(.*?)</script>",Pattern.DOTALL).matcher(html);
                if(!m.find())continue;
                JSONObject item=findParentWithKey(new JSONObject(m.group(1)),"imagePost",0);
                if(item!=null)return parsePhotoItem(item);
            }catch(IOException|org.json.JSONException e){}
        }
        throw new IOException("Data foto tidak ditemukan.");
    }

    // ───────── Instagram ─────────
    static File igSessionFile(Context c){return new File(c.getFilesDir(),"ig_session.txt");}
    static String igCookieValue(Context c,String name){
        File f=igSessionFile(c);if(!f.isFile())return "";
        try(BufferedReader r=new BufferedReader(new java.io.StringReader(Vault.readText(f)))){
            String line;
            while((line=r.readLine())!=null){
                if(line.startsWith("#")||line.trim().isEmpty())continue;
                String[] p=line.split("\t");
                if(p.length>=7&&p[5].equals(name))return p[6];
            }
        }catch(Exception e){return "";}
        return "";
    }
    static boolean igLoggedIn(Context c){File f=igSessionFile(c);return f.isFile()&&f.length()>0&&!igCookieValue(c,"sessionid").isEmpty();}
    static String igCookieHeader(Context c){
        File f=igSessionFile(c);if(!f.isFile())return "";
        StringBuilder sb=new StringBuilder();
        try(BufferedReader r=new BufferedReader(new java.io.StringReader(Vault.readText(f)))){
            String line;
            while((line=r.readLine())!=null){
                if(line.startsWith("#")||line.trim().isEmpty())continue;
                String[] p=line.split("\t");
                if(p.length>=7){if(sb.length()>0)sb.append("; ");sb.append(p[5]).append('=').append(p[6]);}
            }
        }catch(Exception e){return "";}
        return sb.toString();
    }
    static String igShortcode(String url){Matcher m=Pattern.compile("instagram\\.com/(?:[A-Za-z0-9_.]+/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)").matcher(url);return m.find()?m.group(1):null;}
    static String cleanJsonUrl(String raw){String r=raw;for(int i=0;i<3;i++)r=r.replace("\\\\","\\");return r.replace("\\/","/").replace("\\u0026","&").replace("\\u0025","%").replace("&amp;","&");}
    static long contentLengthOf(String u){
        try{HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setRequestMethod("HEAD");c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Referer",refererFor(u));long n=c.getContentLengthLong();c.disconnect();return n>0?n:0;}catch(Exception e){return 0;}
    }

    /** Cadangan Pinterest lewat gallery-dl (pin gambar, carousel, video mp4). */
    static Info pinterestInfo(Context c,String url)throws Exception{
        GalleryDl.Pin p=GalleryDl.pinterest(c,url);
        Info t=new Info();t.isPhoto=true;t.platform="Pinterest";t.title=p.title;t.uploader=p.uploader;t.w=p.w;t.h=p.h;
        for(GalleryDl.Media md:p.items){t.photos.add(md.thumb.isEmpty()?md.url:md.thumb);t.mediaUrls.add(md.url);t.isVid.add(md.video);}
        t.thumb=t.photos.get(0);
        return t;
    }

    static Info fetchInstagramPublic(String url)throws Exception{
        String code=igShortcode(url);
        if(code==null)throw new IOException("Instagram: gunakan link postingan atau reel (…/p/… atau …/reel/…).");
        String html=null;StringBuilder diag=new StringBuilder();
        for(String path:new String[]{"/p/"+code+"/embed/captioned/","/p/"+code+"/embed/"}){
            try{
                HttpURLConnection c=(HttpURLConnection)new URL("https://www.instagram.com"+path).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Accept-Language","en-US,en;q=0.9");c.setRequestProperty("Accept","text/html,application/xhtml+xml");
                int rc=c.getResponseCode();if(rc>=400){diag.append("kode ").append(rc).append("; ");continue;}
                String page=readAll(c.getInputStream());
                if(page.contains("video_url")||page.contains("display_url")||page.contains("EmbeddedMediaImage")){html=page;break;}
                diag.append("tanpa media; ");
            }catch(IOException e){diag.append(e.getClass().getSimpleName()).append("; ");}
        }
        if(html==null)throw new IOException("Instagram: media tidak bisa diambil tanpa login. Masuk dulu di Pengaturan aplikasi Jar Tools. ("+diag.toString().trim()+")");
        String h=html.replace("\\\"","\"");
        Info t=new Info();t.title="Postingan Instagram";
        Matcher um=Pattern.compile("\"username\":\"([A-Za-z0-9_.]+)\"").matcher(h);if(um.find())t.uploader=um.group(1);
        Matcher vm=Pattern.compile("\"video_url\":\"([^\"]+)\"").matcher(h);
        String video=vm.find()?cleanJsonUrl(vm.group(1)):"";
        LinkedHashSet<String> imgs=new LinkedHashSet<>();Set<String> seen=new HashSet<>();
        Matcher dm=Pattern.compile("\"display_url\":\"([^\"]+)\"").matcher(h);
        while(dm.find()){String u=cleanJsonUrl(dm.group(1));String key=u.contains("?")?u.substring(0,u.indexOf('?')):u;if(seen.add(key))imgs.add(u);}
        if(imgs.isEmpty()){Matcher im=Pattern.compile("class=\"EmbeddedMediaImage\"[^>]*src=\"([^\"]+)\"").matcher(html);if(im.find())imgs.add(cleanJsonUrl(im.group(1)));}
        Matcher dim=Pattern.compile("\"dimensions\":\\{\"height\":(\\d+),\"width\":(\\d+)\\}").matcher(h);
        if(dim.find()){t.h=Integer.parseInt(dim.group(1));t.w=Integer.parseInt(dim.group(2));}
        Matcher dur=Pattern.compile("\"video_duration\":([0-9.]+)").matcher(h);
        if(dur.find()){try{t.duration=Double.parseDouble(dur.group(1));}catch(Exception ignored){}}
        if(!video.isEmpty()){
            t.directVideo=video;t.thumb=imgs.isEmpty()?"":imgs.iterator().next();t.size=contentLengthOf(video);
        }else if(!imgs.isEmpty()){
            t.isPhoto=true;t.photos.addAll(imgs);t.thumb=t.photos.get(0);
        }else throw new IOException("Instagram: media tidak ditemukan di halaman embed.");
        return t;
    }

    static void addIgItem(Info t,JSONObject m){
        String img="";
        JSONObject iv2=m.optJSONObject("image_versions2");JSONArray cand=iv2==null?null:iv2.optJSONArray("candidates");
        if(cand!=null&&cand.length()>0){JSONObject c0=cand.optJSONObject(0);if(c0!=null){img=c0.optString("url","");if(t.w<=0){t.w=c0.optInt("width",0);t.h=c0.optInt("height",0);}}}
        boolean vid=m.optInt("media_type",1)==2;String media=img;
        if(vid){JSONArray vv=m.optJSONArray("video_versions");if(vv!=null&&vv.length()>0){JSONObject v0=vv.optJSONObject(0);if(v0!=null)media=v0.optString("url",img);}}
        if(img.isEmpty()&&!media.isEmpty())img=media;
        if(media.isEmpty())return;
        t.photos.add(img);t.mediaUrls.add(media);t.isVid.add(vid);
    }

    static Info fetchInstagramSession(Context ctx,String url)throws Exception{
        String code=igShortcode(url);
        if(code==null)throw new IOException("Instagram: gunakan link postingan atau reel (…/p/… atau …/reel/…).");
        String cookie=igCookieHeader(ctx);
        if(cookie.isEmpty())throw new IOException("Instagram: sesi tidak ditemukan. Masuk lagi di Pengaturan.");
        String alpha="ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
        String sc=code.length()>11?code.substring(0,11):code;
        java.math.BigInteger id=java.math.BigInteger.ZERO;
        for(int i=0;i<sc.length();i++){
            int ix=alpha.indexOf(sc.charAt(i));if(ix<0)throw new IOException("Instagram: kode postingan tidak valid.");
            id=id.multiply(java.math.BigInteger.valueOf(64)).add(java.math.BigInteger.valueOf(ix));
        }
        HttpURLConnection c=(HttpURLConnection)new URL("https://www.instagram.com/api/v1/media/"+id.toString()+"/info/").openConnection();
        c.setConnectTimeout(10000);c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent",UA);c.setRequestProperty("X-IG-App-ID","936619743392459");c.setRequestProperty("X-Requested-With","XMLHttpRequest");
        c.setRequestProperty("Referer","https://www.instagram.com/");c.setRequestProperty("Accept","*/*");c.setRequestProperty("Cookie",cookie);
        String csrf=igCookieValue(ctx,"csrftoken");if(!csrf.isEmpty())c.setRequestProperty("X-CSRFToken",csrf);
        int rc=c.getResponseCode();
        if(rc==401||rc==403)throw new IOException("Instagram: sesi ditolak atau kedaluwarsa. Keluar lalu masuk lagi di Pengaturan.");
        if(rc==404)throw new IOException("Instagram: postingan tidak ditemukan, atau akun ini tidak punya akses.");
        if(rc==429)throw new IOException("Instagram: terlalu banyak permintaan. Tunggu beberapa menit lalu coba lagi.");
        if(rc>=400)throw new IOException("Instagram: server menolak permintaan (kode "+rc+").");
        JSONObject root=new JSONObject(readAll(c.getInputStream()));
        JSONArray items=root.optJSONArray("items");
        if(items==null||items.length()==0)throw new IOException("Instagram: data postingan kosong.");
        JSONObject it=items.getJSONObject(0);
        Info t=new Info();
        JSONObject user=it.optJSONObject("user");t.uploader=user!=null?user.optString("username","-"):"-";
        JSONObject cap=it.isNull("caption")?null:it.optJSONObject("caption");
        String ct=cap==null?"":cap.optString("text","").trim();t.title=ct.isEmpty()?"Postingan Instagram":ct;
        int mt=it.optInt("media_type",1);
        if(mt==8){
            JSONArray cm=it.optJSONArray("carousel_media");
            if(cm!=null)for(int i=0;i<cm.length();i++){JSONObject m=cm.optJSONObject(i);if(m!=null)addIgItem(t,m);}
            if(t.photos.isEmpty())throw new IOException("Instagram: carousel tanpa media yang bisa diambil.");
            t.isPhoto=true;t.thumb=t.photos.get(0);
        }else if(mt==2){
            JSONArray vv=it.optJSONArray("video_versions");
            String video=(vv!=null&&vv.length()>0&&vv.optJSONObject(0)!=null)?vv.optJSONObject(0).optString("url",""):"";
            if(video.isEmpty())throw new IOException("Instagram: URL video tidak ditemukan.");
            JSONObject iv2=it.optJSONObject("image_versions2");JSONArray cand=iv2==null?null:iv2.optJSONArray("candidates");
            if(cand!=null&&cand.length()>0&&cand.optJSONObject(0)!=null)t.thumb=cand.optJSONObject(0).optString("url","");
            t.directVideo=video;
            t.w=it.optInt("original_width",0);t.h=it.optInt("original_height",0);
            t.duration=it.isNull("video_duration")?0:it.optDouble("video_duration",0);
            t.size=contentLengthOf(video);
        }else{
            addIgItem(t,it);
            if(t.photos.isEmpty())throw new IOException("Instagram: foto tidak ditemukan di data postingan.");
            t.isPhoto=true;t.thumb=t.photos.get(0);
        }
        return t;
    }

    // ───────── FFmpeg (konversi MP3 dari video langsung) ─────────
    static File findNamedFile(File dir,String name,int depth){
        if(dir==null||!dir.isDirectory()||depth>6)return null;File[] fs=dir.listFiles();if(fs==null)return null;
        for(File f:fs)if(f.isFile()&&f.getName().equals(name))return f;
        for(File f:fs)if(f.isDirectory()){File r=findNamedFile(f,name,depth+1);if(r!=null)return r;}
        return null;
    }
    static File findFfmpegBinary(Context c){
        File nativeDir=new File(c.getApplicationInfo().nativeLibraryDir);
        for(String n:new String[]{"libffmpeg.so","ffmpeg"}){File f=new File(nativeDir,n);if(f.isFile()&&f.canExecute())return f;}
        File[] roots={new File(c.getFilesDir(),"youtubedl-android"),new File(c.getNoBackupFilesDir(),"youtubedl-android")};
        String[] candidates={"packages/ffmpeg/bin/ffmpeg","packages/ffmpeg/ffmpeg","ffmpeg/bin/ffmpeg"};
        for(File base:roots){
            for(String rel:candidates){File f=new File(base,rel);if(f.isFile()&&f.canExecute())return f;if(f.isFile()){f.setReadable(true,false);f.setExecutable(true,false);if(f.canExecute())return f;}}
            File found=findNamedFile(base,"ffmpeg",0);if(found!=null){found.setReadable(true,false);found.setExecutable(true,false);if(found.canExecute())return found;}
        }
        return null;
    }
    static void collectSoDirs(File dir,int depth,Set<String> out){
        if(dir==null||!dir.isDirectory()||depth>8)return;File[] fs=dir.listFiles();if(fs==null)return;
        for(File f:fs){if(f.isDirectory())collectSoDirs(f,depth+1,out);else if(f.getName().contains(".so"))out.add(dir.getAbsolutePath());}
    }
    static void applyFfmpegEnv(Context c,ProcessBuilder pb,File binary){
        StringBuilder ld=new StringBuilder(c.getApplicationInfo().nativeLibraryDir);
        File usr=binary.getParentFile()==null?null:binary.getParentFile().getParentFile();
        if(usr!=null){File l=new File(usr,"lib");if(l.isDirectory())ld.append(":").append(l.getAbsolutePath());}
        File pkg=new File(c.getNoBackupFilesDir(),"youtubedl-android/packages/ffmpeg/usr/lib");if(pkg.isDirectory())ld.append(":").append(pkg.getAbsolutePath());
        LinkedHashSet<String> dirs=new LinkedHashSet<>();
        collectSoDirs(new File(c.getNoBackupFilesDir(),"youtubedl-android"),0,dirs);collectSoDirs(new File(c.getFilesDir(),"youtubedl-android"),0,dirs);
        for(String d:dirs)ld.append(":").append(d);
        String old=pb.environment().get("LD_LIBRARY_PATH");if(old!=null&&!old.isEmpty())ld.append(":").append(old);
        pb.environment().put("LD_LIBRARY_PATH",ld.toString());
    }

    // ───────── unduh & simpan ─────────
    /** Unduh satu berkas (foto/video) ke direktori; ekstensi ditentukan dari Content-Type. */
    static File downloadMedia(String u,File dir,String base)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(20000);c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Referer",refererFor(u));
        int code=c.getResponseCode();if(code>=400)throw new IOException("Media gagal diunduh (HTTP "+code+")");
        String ct=c.getContentType()==null?"":c.getContentType().toLowerCase(Locale.US);
        String ext=(ct.contains("video")||ct.contains("mp4"))?"mp4":ct.contains("png")?"png":ct.contains("webp")?"webp":"jpg";
        File f=new File(dir,base+"."+ext);
        try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(f)){copy(in,out);}
        return f;
    }

    /** Unduh video HLS (m3u8) lewat yt-dlp + FFmpeg dan hasilkan berkas .mp4. pid dipakai untuk membatalkan proses. */
    static File downloadHls(Context c,String url,File dir,String base,String pid)throws IOException{
        try{
            try{YoutubeDL.getInstance().init(c);}catch(Exception ignored){}
            try{com.yausername.ffmpeg.FFmpeg.getInstance().init(c);}catch(Exception ignored){}
            YoutubeDLRequest req=new YoutubeDLRequest(url);
            req.addOption("--no-playlist");req.addOption("--no-mtime");
            req.addOption("--merge-output-format","mp4");req.addOption("--remux-video","mp4");
            req.addOption("-o",new File(dir,base+".%(ext)s").getAbsolutePath());
            YoutubeDL.getInstance().execute(req,pid,(progress,eta,line)->{return kotlin.Unit.INSTANCE;});
        }catch(Exception e){throw new IOException("Video HLS gagal diunduh: "+safeMessage(e));}
        File[] fs=dir.listFiles();File best=null;
        if(fs!=null)for(File f:fs){
            if(!f.getName().startsWith(base)||f.length()<=0)continue;
            if(f.getName().endsWith(".mp4"))return f;
            if(best==null)best=f;
        }
        if(best!=null){File mp4=new File(dir,base+".mp4");if(best.renameTo(mp4))return mp4;}
        throw new IOException("File video HLS hasil unduhan tidak ditemukan.");
    }

    static String formatBytes(long n){if(n<=0)return "—";String[] u={"B","KB","MB","GB"};int i=(int)(Math.log(n)/Math.log(1024));i=Math.max(0,Math.min(i,3));return String.format(Locale.US,"%.1f %s",n/Math.pow(1024,i),u[i]);}

    static String fmtDur(long ms){if(ms<=0)return "-";long s=ms/1000;return s>=3600?String.format(Locale.US,"%d:%02d:%02d",s/3600,(s/60)%60,s%60):String.format(Locale.US,"%d:%02d",s/60,s%60);}

    static String safeMessage(Throwable e){
        String m=e.getMessage();if(m==null||m.trim().isEmpty())m=e.getClass().getSimpleName();
        String err=null;
        for(String ln:m.split("\n")){String t=ln.trim();if(t.startsWith("ERROR:"))err=t.substring(6).trim();}
        if(err!=null&&!err.isEmpty())m=err;
        String low=m.toLowerCase(Locale.US);
        if(low.contains("unsupported url")){
            if(low.contains("/photo/"))return "Link ini adalah postingan foto/slideshow TikTok.";
            return "Link tidak didukung oleh engine yang tersedia saat ini.";
        }
        if(low.contains("log in for access")||low.contains("comfortable for some audiences")||low.contains("login required")||low.contains("--cookies"))
            return "Konten ini dibatasi: perlu login atau verifikasi usia, jadi tidak bisa diunduh tanpa akun.";
        if(low.contains("private video")||low.contains("this video is private"))return "Video bersifat privat.";
        if(low.contains("video unavailable")||low.contains("has been removed")||low.contains("not available"))return "Video tidak tersedia atau sudah dihapus.";
        if(low.contains("no impersonate target")||low.contains("curl_cffi"))
            return "Runtime browser impersonation belum tersedia.";
        if(low.contains("unable to extract webpage")||low.contains("webpage video data"))
            return "TikTok mengubah proteksi halaman. Runtime yt-dlp perlu diperbarui.";
        if(low.contains("403")||low.contains("forbidden"))return "Akses ditolak oleh server (403).";
        if(low.contains("timed out")||low.contains("timeout"))return "Koneksi terlalu lama. Periksa internet lalu coba lagi.";
        if(low.contains("network")||low.contains("connection"))return "Koneksi internet bermasalah. Periksa jaringan lalu coba lagi.";
        if(m.length()>220)m=m.substring(0,220)+"…";return m;
    }

    static String stamp(){return new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());}
    static String outName(String kind,String ext){return "JarTools_"+kind+"_"+stamp()+"."+ext;}

    static void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[64*1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);out.flush();}

    static File newest(File dir,Set<String> old,String ext){
        File[] files=dir.listFiles();File best=null;
        if(files!=null)for(File f:files){
            if(!f.isFile()||old.contains(f.getName())||f.getName().endsWith(".part"))continue;
            if(ext!=null&&!f.getName().toLowerCase(Locale.US).endsWith(ext))continue;
            if(best==null||f.lastModified()>best.lastModified())best=f;
        }
        return best;
    }

    static Uri saveVideo(Context c,File file,String name,String folder)throws IOException{
        ContentValues v=new ContentValues();v.put(MediaStore.Video.Media.DISPLAY_NAME,name);v.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
        if(Build.VERSION.SDK_INT>=29){v.put(MediaStore.Video.Media.RELATIVE_PATH,folder);v.put(MediaStore.Video.Media.IS_PENDING,1);}
        Uri dest=c.getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,v);if(dest==null)throw new IOException("Tidak bisa membuat file galeri");
        try{
            try(InputStream in=new FileInputStream(file);OutputStream out=c.getContentResolver().openOutputStream(dest)){if(out==null)throw new IOException("Output galeri tidak tersedia");copy(in,out);}
            if(Build.VERSION.SDK_INT>=29){ContentValues d=new ContentValues();d.put(MediaStore.Video.Media.IS_PENDING,0);c.getContentResolver().update(dest,d,null,null);}
            return dest;
        }catch(Exception e){c.getContentResolver().delete(dest,null,null);if(e instanceof IOException)throw (IOException)e;throw new IOException(e);}
    }

    static Uri saveImage(Context c,File file,String name,String folder)throws IOException{
        String mime=name.endsWith(".png")?"image/png":name.endsWith(".webp")?"image/webp":"image/jpeg";
        ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,mime);
        if(Build.VERSION.SDK_INT>=29){v.put(MediaStore.Images.Media.RELATIVE_PATH,folder);v.put(MediaStore.Images.Media.IS_PENDING,1);}
        Uri dest=c.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(dest==null)throw new IOException("Tidak bisa membuat file foto");
        try{
            try(InputStream in=new FileInputStream(file);OutputStream out=c.getContentResolver().openOutputStream(dest)){if(out==null)throw new IOException("Output foto tidak tersedia");copy(in,out);}
            if(Build.VERSION.SDK_INT>=29){ContentValues d=new ContentValues();d.put(MediaStore.Images.Media.IS_PENDING,0);c.getContentResolver().update(dest,d,null,null);}
            return dest;
        }catch(Exception e){c.getContentResolver().delete(dest,null,null);if(e instanceof IOException)throw (IOException)e;throw new IOException(e);}
    }

    static Uri saveAudio(Context c,File file,String name,String folder)throws IOException{
        ContentValues v=new ContentValues();v.put(MediaStore.Audio.Media.DISPLAY_NAME,name);v.put(MediaStore.Audio.Media.MIME_TYPE,"audio/mpeg");
        if(Build.VERSION.SDK_INT>=29){v.put(MediaStore.Audio.Media.RELATIVE_PATH,folder);v.put(MediaStore.Audio.Media.IS_PENDING,1);}
        Uri dest=c.getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,v);if(dest==null)throw new IOException("Tidak bisa membuat file Music");
        try{
            try(InputStream in=new FileInputStream(file);OutputStream out=c.getContentResolver().openOutputStream(dest)){if(out==null)throw new IOException("Output audio tidak tersedia");copy(in,out);}
            if(Build.VERSION.SDK_INT>=29){ContentValues d=new ContentValues();d.put(MediaStore.Audio.Media.IS_PENDING,0);c.getContentResolver().update(dest,d,null,null);}
            return dest;
        }catch(Exception e){c.getContentResolver().delete(dest,null,null);if(e instanceof IOException)throw (IOException)e;throw new IOException(e);}
    }

    private static String clean(String s){return s==null?"":s.replace('\n',' ').replace('\t',' ');}
    /** Format sama dengan riwayat di MainActivity: jenis \t waktu \t judul \t detail. */
    static void addHistory(Context c,String kind,String title,String detail){
        SharedPreferences p=c.getSharedPreferences(PREF,Context.MODE_PRIVATE);String old=p.getString("history","");
        StringBuilder sb=new StringBuilder(kind+"\t"+System.currentTimeMillis()+"\t"+clean(title)+"\t"+clean(detail));
        String[] lines=old.isEmpty()?new String[0]:old.split("\n");
        for(int i=0;i<Math.min(lines.length,29);i++)sb.append('\n').append(lines[i]);
        p.edit().putString("history",sb.toString()).apply();
    }
}
