package com.jartools.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import org.json.JSONObject;
import java.util.ArrayList;

/**
 * Panel kecil dari bawah yang muncul saat pengguna memilih "Jar Tools" di menu Bagikan (TikTok, YouTube, Instagram, dll).
 * Video: tampil resolusi + ukuran, unduh MP4 / MP3 di latar belakang. Foto slide/carousel: geser dan pilih foto lalu unduh.
 * Metadata lengkap tetap ada di aplikasi utama ("Buka di aplikasi Jar Tools").
 */
public class ShareActivity extends Activity{
    private static final int CARD=0xFF0F172A,INPUT=0xFF0B1120,STROKE=0xFF1E293B,ACCENT=0xFFFF4D94,WHITE=0xFFFFFFFF,MUTED=0xFF94A3B8,WARN=0xFFFFB45C;
    private LinearLayout sheet,body;
    private TextView stepView,titleDots,countView,dlBtn;
    private String url,plat;
    private Util.Info info;
    private Bitmap thumb;
    private final ArrayList<Bitmap> thumbs=new ArrayList<>();
    private boolean[] sel;
    private TextView[] badges;
    private View[] cards;
    private volatile boolean closed=false,loading=false;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private int dots=0;
    private final Runnable dotsTick=new Runnable(){@Override public void run(){
        if(!loading||titleDots==null)return;
        dots=(dots+1)%4;StringBuilder sb=new StringBuilder("Menganalisis link");for(int i=0;i<dots;i++)sb.append('.');
        titleDots.setText(sb.toString());handler.postDelayed(this,400);
    }};

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!SecurityGuard.ok(this)){SecurityGuard.deny(this);return;}
        url=Util.extractUrl(getIntent().getStringExtra(Intent.EXTRA_TEXT));
        if(url==null){Toast.makeText(this,"Tidak ada link yang bisa diproses.",Toast.LENGTH_SHORT).show();finish();return;}
        plat=Util.platform(url);
        buildShell();
        showLoading();
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);
        analyze();
    }

    @Override protected void onDestroy(){super.onDestroy();closed=true;loading=false;handler.removeCallbacksAndMessages(null);}

    // ───────── helper tampilan ─────────
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable rounded(int color,int radiusDp){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radiusDp));return d;}
    private GradientDrawable framed(int color,int radiusDp,int stroke){GradientDrawable d=rounded(color,radiusDp);d.setStroke(dp(1),stroke);return d;}
    private TextView tv(String s,int sp,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(sp);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));return t;}
    private LinearLayout.LayoutParams lp(int w,int h,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);p.topMargin=top;return p;}
    private String shortUrl(){String u=url.replaceFirst("^https?://","");return u.length()>42?u.substring(0,42)+"…":u;}
    private void fadeIn(){body.setAlpha(0f);body.animate().alpha(1f).setDuration(220).start();}

    private void buildShell(){
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0x99000000);root.setOnClickListener(v->close());
        sheet=new LinearLayout(this);sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g=new GradientDrawable();g.setColor(CARD);float r=dp(26);g.setCornerRadii(new float[]{r,r,r,r,0f,0f,0f,0f});sheet.setBackground(g);
        sheet.setPadding(dp(20),dp(10),dp(20),dp(28));sheet.setClickable(true);
        View handle=new View(this);handle.setBackground(rounded(STROKE,3));
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(dp(40),dp(4));hp.gravity=Gravity.CENTER_HORIZONTAL;hp.bottomMargin=dp(14);sheet.addView(handle,hp);
        body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);sheet.addView(body,new LinearLayout.LayoutParams(-1,-2));
        root.addView(sheet,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        setContentView(root);
        sheet.setTranslationY(dp(600));
        sheet.post(()->sheet.animate().translationY(0f).setDuration(240).start());
    }

    private void close(){
        if(closed)return;closed=true;loading=false;
        sheet.animate().translationY(sheet.getHeight()).setDuration(180).withEndAction(()->{finish();overridePendingTransition(0,0);}).start();
    }

    private TextView button(String label,boolean filled){
        TextView t=tv(label,14,WHITE,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(8),dp(14),dp(8),dp(14));
        GradientDrawable g=rounded(filled?ACCENT:INPUT,16);if(!filled)g.setStroke(dp(1),ACCENT);t.setBackground(g);t.setClickable(true);return t;
    }

    private LinearLayout chip(String label,String value){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(14),dp(10),dp(14),dp(10));c.setBackground(framed(INPUT,14,STROKE));
        c.addView(tv(label,9,MUTED,true));
        TextView v=tv(value,14,WHITE,true);v.setSingleLine(true);c.addView(v,lp(-1,-2,dp(2)));
        return c;
    }

    // ───────── status analisis (dengan animasi) ─────────
    private void showLoading(){
        loading=true;body.removeAllViews();
        body.addView(tv(plat+" · "+shortUrl(),11,ACCENT,true));
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        ProgressBar spin=new ProgressBar(this);spin.setIndeterminate(true);spin.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        row.addView(spin,new LinearLayout.LayoutParams(dp(30),dp(30)));
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);col.setPadding(dp(14),0,0,0);
        titleDots=tv("Menganalisis link",18,WHITE,true);col.addView(titleDots);
        stepView=tv("Membaca link…",12,MUTED,false);col.addView(stepView,lp(-1,-2,dp(2)));
        row.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(row,lp(-1,-2,dp(12)));
        ProgressBar pb=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);pb.setIndeterminate(true);pb.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        body.addView(pb,lp(-1,dp(6),dp(16)));
        fadeIn();
        handler.removeCallbacks(dotsTick);handler.postDelayed(dotsTick,400);
    }

    private void setStep(final String s){runOnUiThread(()->{if(stepView!=null)stepView.setText(s);});}

    // ───────── video: resolusi + ukuran ─────────
    private void showReady(){
        loading=false;body.removeAllViews();
        LinearLayout top=new LinearLayout(this);top.setOrientation(LinearLayout.HORIZONTAL);
        ImageView iv=new ImageView(this);iv.setScaleType(ImageView.ScaleType.CENTER_CROP);iv.setBackground(framed(INPUT,14,STROKE));
        if(thumb!=null)iv.setImageBitmap(thumb);
        iv.setOutlineProvider(new ViewOutlineProvider(){@Override public void getOutline(View v,android.graphics.Outline o){o.setRoundRect(0,0,v.getWidth(),v.getHeight(),dp(14));}});iv.setClipToOutline(true);
        top.addView(iv,new LinearLayout.LayoutParams(dp(84),dp(112)));
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);col.setPadding(dp(14),0,0,0);
        col.addView(tv(plat,10,ACCENT,true));
        TextView title=tv(info.title,15,WHITE,true);title.setMaxLines(3);title.setEllipsize(android.text.TextUtils.TruncateAt.END);col.addView(title,lp(-1,-2,dp(4)));
        col.addView(tv("@"+info.uploader.replace("@","")+"  ·  "+Util.fmtDur((long)(info.duration*1000)),12,MUTED,false),lp(-1,-2,dp(6)));
        top.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(top);

        LinearLayout chips=new LinearLayout(this);chips.setOrientation(LinearLayout.HORIZONTAL);
        String size=info.size>0?(info.estSize?"≈ ":"")+Util.formatBytes(info.size):"—";
        LinearLayout.LayoutParams c1=new LinearLayout.LayoutParams(0,-2,1.4f),c2=new LinearLayout.LayoutParams(0,-2,1f);c1.rightMargin=dp(5);c2.leftMargin=dp(5);
        chips.addView(chip("RESOLUSI",Util.resLabel(info.w,info.h)),c1);chips.addView(chip("UKURAN",size),c2);
        body.addView(chips,lp(-1,-2,dp(16)));

        LinearLayout btns=new LinearLayout(this);btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView mp4=button("Unduh Video MP4",true),mp3=button("Unduh Musik MP3",false);
        LinearLayout.LayoutParams b1=new LinearLayout.LayoutParams(0,-2,1),b2=new LinearLayout.LayoutParams(0,-2,1);b1.rightMargin=dp(5);b2.leftMargin=dp(5);
        btns.addView(mp4,b1);btns.addView(mp3,b2);body.addView(btns,lp(-1,-2,dp(16)));
        mp4.setOnClickListener(v->startDownload(false));
        mp3.setOnClickListener(v->startDownload(true));
        addOpenLink();
        fadeIn();
    }

    private void addOpenLink(){
        TextView open=tv("Buka di aplikasi Jar Tools (metadata lengkap)",12,ACCENT,true);open.setGravity(Gravity.CENTER);open.setPadding(0,dp(14),0,dp(2));
        open.setOnClickListener(v->openApp());body.addView(open,lp(-1,-2,dp(4)));
    }

    private void startDownload(boolean audio){
        if(info!=null&&!info.directVideo.isEmpty())DownloadService.startDirect(getApplicationContext(),plat,info.title,info.directVideo,audio);
        else DownloadService.start(getApplicationContext(),url,audio?"mp3":"mp4",info==null?"":info.title);
        Toast.makeText(this,"Unduhan dimulai di latar belakang. Lihat notifikasi untuk progres.",Toast.LENGTH_LONG).show();
        close();
    }

    // ───────── foto slide / carousel: geser & pilih ─────────
    private void showPhotos(){
        loading=false;body.removeAllViews();
        final int n=info.photos.size();
        sel=new boolean[n];java.util.Arrays.fill(sel,true);badges=new TextView[n];cards=new View[n];
        body.addView(tv(plat+(info.anyVid()?" · Carousel":" · Foto slide"),10,ACCENT,true));
        TextView title=tv(info.title,15,WHITE,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);body.addView(title,lp(-1,-2,dp(4)));
        body.addView(tv(n+(info.anyVid()?" item":" foto")+" · geser untuk melihat, ketuk untuk memilih",12,MUTED,false),lp(-1,-2,dp(4)));

        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        for(int i=0;i<n;i++){
            final int idx=i;
            FrameLayout card=new FrameLayout(this);card.setBackground(framed(INPUT,16,STROKE));
            ImageView iv=new ImageView(this);iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if(i<thumbs.size()&&thumbs.get(i)!=null)iv.setImageBitmap(thumbs.get(i));
            iv.setOutlineProvider(new ViewOutlineProvider(){@Override public void getOutline(View v,android.graphics.Outline o){o.setRoundRect(0,0,v.getWidth(),v.getHeight(),dp(16));}});iv.setClipToOutline(true);
            card.addView(iv,new FrameLayout.LayoutParams(-1,-1));
            TextView badge=tv("✓",14,WHITE,true);badge.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.TOP|Gravity.END);bp.setMargins(0,dp(8),dp(8),0);card.addView(badge,bp);
            TextView lbl=tv((i+1)+"/"+n,11,WHITE,true);lbl.setPadding(dp(8),dp(3),dp(8),dp(3));lbl.setBackground(rounded(0x99000000,10));
            FrameLayout.LayoutParams ip=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);ip.setMargins(dp(8),0,0,dp(8));card.addView(lbl,ip);
            if(info.vid(i)){TextView pv=tv("▶",18,WHITE,true);pv.setGravity(Gravity.CENTER);pv.setBackground(rounded(0x99000000,22));card.addView(pv,new FrameLayout.LayoutParams(dp(44),dp(44),Gravity.CENTER));}
            badges[i]=badge;cards[i]=iv;
            card.setOnClickListener(v->{sel[idx]=!sel[idx];refreshSelection();});
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(150),dp(210));cp.rightMargin=dp(10);row.addView(card,cp);
        }
        hs.addView(row);body.addView(hs,lp(-1,-2,dp(14)));

        LinearLayout ctl=new LinearLayout(this);ctl.setGravity(Gravity.CENTER_VERTICAL);
        countView=tv("",12,MUTED,false);ctl.addView(countView,new LinearLayout.LayoutParams(0,-2,1));
        TextView all=tv("Semua",12,ACCENT,true);all.setPadding(dp(10),dp(6),dp(10),dp(6));
        TextView none=tv("Kosongkan",12,ACCENT,true);none.setPadding(dp(10),dp(6),0,dp(6));
        all.setOnClickListener(v->{java.util.Arrays.fill(sel,true);refreshSelection();});
        none.setOnClickListener(v->{java.util.Arrays.fill(sel,false);refreshSelection();});
        ctl.addView(all);ctl.addView(none);body.addView(ctl,lp(-1,-2,dp(8)));

        dlBtn=button("Unduh",true);body.addView(dlBtn,lp(-1,-2,dp(10)));
        dlBtn.setOnClickListener(v->startPhotoDownload());
        addOpenLink();
        refreshSelection();
        fadeIn();
    }

    private int selectedCount(){int c=0;if(sel!=null)for(boolean b:sel)if(b)c++;return c;}

    private void refreshSelection(){
        if(sel==null)return;
        for(int i=0;i<sel.length;i++){
            cards[i].setAlpha(sel[i]?1f:0.4f);
            GradientDrawable g=new GradientDrawable();g.setShape(GradientDrawable.OVAL);
            if(sel[i]){g.setColor(ACCENT);badges[i].setText("✓");}
            else{g.setColor(0x99000000);g.setStroke(dp(2),WHITE);badges[i].setText("");}
            badges[i].setBackground(g);
        }
        int c=selectedCount();String unit=info.anyVid()?"item":"foto";
        countView.setText(c+" dari "+sel.length+" dipilih");
        dlBtn.setText(c>0?"Unduh "+c+" "+unit:"Pilih minimal satu "+unit);
        dlBtn.setAlpha(c>0?1f:0.45f);
    }

    private void startPhotoDownload(){
        int c=selectedCount();
        if(c==0){Toast.makeText(this,"Pilih minimal satu foto.",Toast.LENGTH_SHORT).show();return;}
        String[] urls=new String[c];boolean[] vid=new boolean[c];int k=0;
        for(int i=0;i<sel.length;i++)if(sel[i]){urls[k]=info.media(i);vid[k]=info.vid(i);k++;}
        DownloadService.startPhotos(getApplicationContext(),plat,info.title,urls,vid);
        Toast.makeText(this,"Unduhan dimulai di latar belakang. Lihat notifikasi untuk progres.",Toast.LENGTH_LONG).show();
        close();
    }

    private void showError(String msg){
        loading=false;body.removeAllViews();
        body.addView(tv("Tidak bisa dianalisis",18,WARN,true));
        body.addView(tv(msg,13,MUTED,false),lp(-1,-2,dp(8)));
        TextView open=button("Buka di aplikasi Jar Tools",true);body.addView(open,lp(-1,-2,dp(18)));open.setOnClickListener(v->openApp());
        TextView cl=button("Tutup",false);body.addView(cl,lp(-1,-2,dp(10)));cl.setOnClickListener(v->close());
        fadeIn();
    }

    private void openApp(){
        runOnUiThread(()->{
            Intent i=new Intent(this,MainActivity.class).putExtra("jt_link",url).putExtra("jt_auto",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);finish();overridePendingTransition(0,0);
        });
    }

    // ───────── analisis ─────────
    private void analyze(){
        new Thread(()->{
            try{
                Util.Info r;
                if(plat.equals("Instagram")){
                    setStep("Mengambil data Instagram…");
                    r=null;
                    if(Util.igLoggedIn(this)){try{r=Util.fetchInstagramSession(this,url);}catch(Exception se){android.util.Log.w("JarTools","IG sesi gagal: "+se);}}
                    if(r==null)r=Util.fetchInstagramPublic(url);
                }else{
                    setStep("Membaca link…");
                    String fin=Util.resolveTikUrl(url);
                    if(fin.contains("/photo/")){setStep("Mengambil foto slide…");r=Util.fetchTikTokPhotos(fin);}
                    else{
                        try{r=analyzeYtdlp();}
                        catch(Throwable ye){
                            if(!plat.equals("Pinterest")||!GalleryDl.isPinUrl(url))throw ye;
                            android.util.Log.w("JarTools","yt-dlp Pinterest gagal, coba gallery-dl: "+ye);
                            setStep("Mencoba gallery-dl…");
                            r=Util.pinterestInfo(getApplicationContext(),url);
                        }
                    }
                }
                if(r.isPhoto){
                    final ArrayList<Bitmap> tl=new ArrayList<>();
                    int n=Math.min(r.photos.size(),40);
                    for(int i=0;i<n;i++){setStep("Memuat pratinjau foto "+(i+1)+" dari "+r.photos.size()+"…");tl.add(Util.downloadThumb(r.photos.get(i),dp(150)*2,dp(210)*2));}
                    final Util.Info fr=r;
                    runOnUiThread(()->{if(closed)return;info=fr;thumbs.clear();thumbs.addAll(tl);showPhotos();});
                }else{
                    setStep("Memuat pratinjau…");
                    final Bitmap tb=Util.downloadBitmap(r.thumb);
                    final Util.Info fr=r;
                    runOnUiThread(()->{if(closed)return;info=fr;thumb=tb;showReady();});
                }
            }catch(Throwable ex){
                String m=Util.safeMessage(ex);
                if(plat.equals("Instagram")&&!m.startsWith("Instagram"))m="Instagram: "+m;
                final String fm=m;
                runOnUiThread(()->{if(!closed)showError(fm);});
            }
        }).start();
    }

    private Util.Info analyzeYtdlp()throws Exception{
        setStep("Menyiapkan engine…");
        YoutubeDL.getInstance().init(getApplicationContext());
        setStep("Mengambil metadata…");
        YoutubeDLRequest req=new YoutubeDLRequest(url);
        req.addOption("--dump-single-json");req.addOption("--no-playlist");req.addOption("--no-warnings");req.addOption("-f",Util.FORMAT);
        var resp=YoutubeDL.getInstance().execute(req,"JarToolsShareInfo",(progress,eta,line)->{return kotlin.Unit.INSTANCE;});
        String out=resp.getOut();int s=out.indexOf('{'),en=out.lastIndexOf('}');
        if(s<0||en<s)throw new java.io.IOException("Respons metadata kosong");
        JSONObject jo=new JSONObject(out.substring(s,en+1));
        Util.Info ti=Util.parseInfo(jo);
        if(ti.size<=0){setStep("Menghitung ukuran…");Util.fillSize(getApplicationContext(),ti,jo,url);}
        return ti;
    }
}
