package com.jartools.app;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.ffmpeg.FFmpeg;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    // Palet (dari h.html): latar #0B1120, kartu #0F172A, garis #1E293B, teks #FFFFFF / #94A3B8, pink #FF4D94.
    // Kotak ikon & panah mengikuti tangkapan layar: kotak pink #FF4D94 dengan ikon putih (h.html: ungu #2E1065 / ikon #D8B4FE / panah #64748B).
    private static final int BG=0xFF0B1120, NAV=0xFF0B1120, SURFACE=0xFF0F172A, INPUT=0xFF0B1120, SURFACE2=INPUT, STROKE=0xFF1E293B, TRACK=0xFF1E293B, TILE=0xFFFF4D94, TILE_ICON=0xFFFFFFFF, CHEV=0xFFFFFFFF;
    private static final int PINK=0xFFFF4D94, RED=PINK, ACCENT=PINK, WHITE=0xFFFFFFFF, MUTED=0xFF94A3B8, OK=0xFF4ADE80;
    private static final String PREF="jartools_settings";
    private static final String TIK_UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    private static final String TIK_UA_MOBILE="Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
    private static final String TIK_FORMAT="bv*[ext=mp4]+ba[ext=m4a]/b[ext=mp4]/b";

    private static class VideoMeta{long size,durationMs,bitrate;int w,h;float fps;String codec="-";}
    private static class TikInfo{String title="-",uploader="-",thumb="",vcodec="",date="";int w,h;double fps,tbr,duration;long size,views=-1,likes=-1;boolean isPhoto,partial,estSize,estBr;String platform="",kind="",directVideo="";ArrayList<String> photos=new ArrayList<>();ArrayList<String> mediaUrls=new ArrayList<>();ArrayList<Boolean> isVid=new ArrayList<>();String media(int i){return i<mediaUrls.size()?mediaUrls.get(i):photos.get(i);}boolean vid(int i){return i<isVid.size()&&isVid.get(i);}boolean anyVid(){for(Boolean b:isVid)if(b)return true;return false;}}

    private LinearLayout content;
    private ScrollView pageScroll;
    private FrameLayout contentFrame;
    private FloatingActionButton fab;
    private LinearLayout banner;
    private FrameLayout[] navPill;
    private ImageView[] navIcon;
    private TextView[] navLabel;
    private String currentTab="";

    private Uri selectedVideo;
    private String selectedName="";
    private VideoMeta selectedMeta, outputMeta;
    private Bitmap previewBitmap;
    private Spinner codecSpinner, bitrateSpinner, resolutionSpinner, ratioSpinner, modeSpinner;
    private LinearLayout runButton, progressBox, compareHolder;
    private TextView percentLabel, statusLabel, cancelButton;
    private LinearProgressIndicator progressInd;
    private int selectedHdr=0,recommendedMbps=0;
    private TextView recView;
    private int compressPct=0;
    private boolean compressIndeterminate=false;
    private String compressStatus="";
    private java.lang.Process ffmpegProcess;
    private volatile String ffmpegError="";
    private File ffmpegInput, ffmpegOutput;

    private EditText tiktokUrl;
    private String tikUrlText="";
    private LinearLayout tikHolder, tikAnalyzeBtn, tikMp4Btn, tikMp3Btn, tikProgBox;
    private TextView tikPct, tikStatus, tikCancel;
    private LinearProgressIndicator tikInd;
    private Spinner tikQuality;
    private TikInfo tikInfo;
    private Bitmap tikThumb;
    private ArrayList<Bitmap> tikThumbs=new ArrayList<>();
    private boolean[] tikSel;
    private FrameLayout[] tikBadges;
    private View[] tikCellImgs;
    private String tikError;
    private boolean tikAnalyzing=false, dlCancelled=false, dlIndeterminate=false;
    private int dlPct=0;
    private String dlStatus="";

    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile boolean exporting=false, downloading=false, audioDownloading=false, ytdlpReady=false, ffmpegReady=false, updatingYtdlp=false;
    private final String downloadProcessId="JarToolsTikTokDownload", audioProcessId="JarToolsTikTokAudio";
    private final Runnable hideBanner=new Runnable(){@Override public void run(){
        if(banner==null)return;
        banner.animate().alpha(0f).translationY(-dp(40)).setDuration(220).withEndAction(new Runnable(){@Override public void run(){if(banner!=null)banner.setVisibility(View.GONE);}}).start();
    }};

    private final ActivityResultLauncher<String[]> videoPicker=registerForActivityResult(
        new ActivityResultContracts.OpenDocument(), uri->{
            if(uri!=null){
                try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
                loadSelectedVideo(uri);
            }
        });

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(!SecurityGuard.ok(this)){SecurityGuard.deny(this);return;}
        new File(getCacheDir(),"ig_run_cookies.txt").delete();   // sisa cookie sementara dari sesi sebelumnya
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        if(Build.VERSION.SDK_INT>=29){getWindow().setNavigationBarDividerColor(STROKE);}
        try{java.net.CookieHandler.setDefault(new java.net.CookieManager());}catch(Exception ignored){}
        try{YoutubeDL.getInstance().init(this);ytdlpReady=true;}catch(Exception e){ytdlpReady=false;}
        try{FFmpeg.getInstance().init(this);File ffBin=findFfmpegBinary();if(ffBin==null)ffmpegError="Binary FFmpeg tidak ditemukan";ffmpegReady=probeFfmpeg(ffBin);android.util.Log.i("JarTools","FFmpeg bin="+ffBin+" ready="+ffmpegReady+" err="+ffmpegError);}catch(Exception e){ffmpegReady=false;ffmpegError=safeMessage(e);android.util.Log.e("JarTools", "FFmpeg initialization failed", e);}
        buildShell();showTab("home");handleShareIntent(getIntent());
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){
                if(!currentTab.equals("home")){goBack();}
                else{setEnabled(false);getOnBackPressedDispatcher().onBackPressed();}
            }
        });
    }

    // ───────────────────────── Shell, navigation, transitions ─────────────────────────
    private void buildShell(){
        LinearLayout shell=column();shell.setBackgroundColor(BG);
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(20),dp(14),dp(20),dp(8));
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.app_logo);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        headBack=new ImageView(this);headBack.setImageResource(R.drawable.ic_chevron);headBack.setRotation(180f);headBack.setColorFilter(WHITE);headBack.setPadding(dp(11),dp(11),dp(11),dp(11));headBack.setBackground(rounded(SURFACE,14));headBack.setContentDescription("Kembali");headBack.setOnClickListener(v->goBack());headBack.setVisibility(View.GONE);
        head.addView(headBack,new LinearLayout.LayoutParams(dp(44),dp(44)));
        headLogo=logo;head.addView(logo,new LinearLayout.LayoutParams(dp(44),dp(44)));
        TextView name=text("Jar Tools",22,WHITE,true);name.setPadding(dp(14),0,0,0);head.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        ImageView gear=new ImageView(this);gear.setImageResource(R.drawable.ic_gear);gear.setColorFilter(WHITE);gear.setPadding(dp(10),dp(10),dp(10),dp(10));gear.setContentDescription("Pengaturan");
        gear.setOnClickListener(v->showTab(currentTab.equals("settings")?"home":"settings"));
        head.addView(gear,new LinearLayout.LayoutParams(dp(44),dp(44)));
        shell.addView(head);
        contentFrame=new FrameLayout(this);
        pageScroll=new ScrollView(this);pageScroll.setFillViewport(true);pageScroll.setVerticalScrollBarEnabled(false);pageScroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        content=column();content.setPadding(dp(20),dp(8),dp(20),dp(110));
        pageScroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        contentFrame.addView(pageScroll,new FrameLayout.LayoutParams(-1,-1));
        fab=new FloatingActionButton(this);fab.setImageResource(R.drawable.ic_plus);fab.setImageTintList(ColorStateList.valueOf(WHITE));
        fab.setBackgroundTintList(ColorStateList.valueOf(PINK));fab.setContentDescription("Pilih Video");
        fab.setOnClickListener(v->{if(exporting){toast("Tunggu kompresi selesai.");return;}videoPicker.launch(new String[]{"video/*"});});
        FrameLayout.LayoutParams fp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.END);fp.setMargins(0,0,dp(20),dp(20));
        contentFrame.addView(fab,fp);fab.setVisibility(View.GONE);
        banner=new LinearLayout(this);banner.setGravity(Gravity.CENTER_VERTICAL);banner.setPadding(dp(16),dp(12),dp(18),dp(12));
        GradientDrawable bb=rounded(SURFACE,16);bb.setStroke(dp(1),PINK);banner.setBackground(bb);banner.setElevation(dp(8));
        ImageView bi=new ImageView(this);bi.setImageResource(R.drawable.ic_check);bi.setColorFilter(OK);banner.addView(bi,new LinearLayout.LayoutParams(dp(22),dp(22)));
        TextView bt=text("",14,WHITE,true);bt.setPadding(dp(10),0,0,0);banner.addView(bt);
        FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);bp.setMargins(dp(20),dp(8),dp(20),0);
        contentFrame.addView(banner,bp);banner.setVisibility(View.GONE);
        shell.addView(contentFrame,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(shell);
    }

    private View buildNav(){
        LinearLayout bar=new LinearLayout(this);bar.setOrientation(LinearLayout.HORIZONTAL);bar.setBackgroundColor(NAV);bar.setPadding(dp(8),dp(10),dp(8),dp(10));
        final String[] tabs={"home","compress","tiktok"};String[] names={"Home","Kompres","Unduh"};int[] icons={R.drawable.ic_home,R.drawable.ic_archive,R.drawable.ic_download};
        navPill=new FrameLayout[3];navIcon=new ImageView[3];navLabel=new TextView[3];
        for(int i=0;i<3;i++){
            final String tab=tabs[i];
            LinearLayout item=column();item.setGravity(Gravity.CENTER_HORIZONTAL);item.setClickable(true);item.setFocusable(true);
            FrameLayout pill=new FrameLayout(this);ImageView ic=new ImageView(this);ic.setImageResource(icons[i]);ic.setColorFilter(MUTED);
            pill.addView(ic,new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.CENTER));
            item.addView(pill,new LinearLayout.LayoutParams(dp(64),dp(32)));
            TextView lb=text(names[i],12,MUTED,true);item.addView(lb,lp(-2,-2,dp(4)));
            item.setOnClickListener(v->showTab(tab));
            navPill[i]=pill;navIcon[i]=ic;navLabel[i]=lb;
            bar.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        }
        LinearLayout wrap=column();View sep=new View(this);sep.setBackgroundColor(STROKE);
        wrap.addView(sep,new LinearLayout.LayoutParams(-1,dp(1)));wrap.addView(bar);
        return wrap;
    }

    private void setNavSelected(String tab){
        if(navIcon==null||navPill==null||navLabel==null)return;
        String[] tabs={"home","compress","tiktok"};
        for(int i=0;i<3;i++){
            boolean on=tabs[i].equals(tab);
            navIcon[i].setColorFilter(on?PINK:MUTED);navLabel[i].setTextColor(on?PINK:MUTED);
            if(on){navPill[i].setBackground(rounded(0x40FF4D94,16));navPill[i].setScaleX(.6f);navPill[i].animate().scaleX(1f).setDuration(220).start();}
            else navPill[i].setBackground(null);
        }
    }

    private void showTab(String tab){
        if(tab.equals(currentTab)&&content.getChildCount()>0)return;
        renderTab(tab);
    }

    private void renderTab(String tab){
        if(tiktokUrl!=null)tikUrlText=tiktokUrl.getText().toString();
        currentTab=tab;content.removeAllViews();
        compSaveBtn=null;estCard=null;estOrig=null;estNew=null;estPct=null;estBar=null;estNote=null;
        upModelHolder=null;upOptHolder=null;upCompareHolder=null;upRunBtn=null;upProgBox=null;upSaveBtn=null;upPctLabel=null;upStatusLabel=null;upCancelLabel=null;upInd=null;
        recView=null;runButton=null;progressBox=null;compareHolder=null;percentLabel=null;statusLabel=null;cancelButton=null;progressInd=null;
        tikHolder=null;tikAnalyzeBtn=null;tikMp4Btn=null;tikMp3Btn=null;tikProgBox=null;tikPct=null;tikStatus=null;tikCancel=null;tikInd=null;tikQuality=null;tiktokUrl=null;
        if(tab.equals("home"))home();else if(tab.equals("compress"))compress();else if(tab.equals("settings"))settings();else if(tab.equals("upscale"))upscale();else if(tab.equals("upscale_result"))upscaleResult();else if(tab.equals("compress_result"))compressResult();else tiktok();
        setNavSelected(tab);
        if(tab.equals("compress"))fab.show();else fab.hide();
        content.setPadding(dp(20),dp(8),dp(20),tab.equals("compress")?dp(110):dp(32));
        headBack.setVisibility(tab.equals("home")?View.GONE:View.VISIBLE);headLogo.setVisibility(tab.equals("home")?View.VISIBLE:View.GONE);
        content.setAlpha(0f);content.setTranslationY(dp(14));
        content.animate().alpha(1f).translationY(0f).setDuration(240).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        pageScroll.post(()->pageScroll.scrollTo(0,0));
    }

    private void showBanner(String msg){
        if(banner==null)return;
        ((TextView)banner.getChildAt(1)).setText(msg);
        handler.removeCallbacks(hideBanner);
        banner.setVisibility(View.VISIBLE);banner.setAlpha(0f);banner.setTranslationY(-dp(40));
        banner.animate().alpha(1f).translationY(0f).setDuration(260).start();
        handler.postDelayed(hideBanner,3800);
    }

    // ───────────────────────── Home ─────────────────────────
    private void home(){
        add(space(14));
        add(text("Alat Media",36,WHITE,true),0,0);
        TextView accent=text("KebutuhanMu",36,PINK,true);gradientText(accent);add(accent,0,0);
        add(text("Cepat, aman, dan praktis untuk tugas harianmu.",14,MUTED,false),0,dp(12));
        add(space(22));add(section("QUICK TOOLS"));
        toolCard("Kompres Video","Hemat ruang penyimpanan",R.drawable.ic_archive,PINK,TILE,()->showTab("compress"));
        toolCard("Media Downloader","TikTok, YouTube, foto & audio",R.drawable.ic_download,RED,TILE,()->showTab("tiktok"));
        toolCard("Upscale & Restorasi Foto","Perjelas foto dengan AI, offline",R.drawable.ic_cpu,PINK,TILE,()->showTab("upscale"));

        helpPanel();

        add(space(24));
        LinearLayout hh=new LinearLayout(this);hh.setGravity(Gravity.CENTER_VERTICAL);
        hh.addView(section("RIWAYAT"),new LinearLayout.LayoutParams(0,-2,1));
        List<String[]> hist=loadHistory();
        if(!hist.isEmpty()){
            TextView clear=text("Hapus",12,PINK,true);clear.setPadding(dp(10),dp(4),0,dp(4));
            clear.setOnClickListener(v->{getSharedPreferences(PREF,MODE_PRIVATE).edit().remove("history").apply();renderTab("home");});
            hh.addView(clear);
        }
        add(hh,0,0);
        MaterialCardView hc=panel(SURFACE,STROKE,22);LinearLayout hb=column();hb.setPadding(dp(16),dp(10),dp(16),dp(10));
        if(hist.isEmpty()){
            LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(8),0,dp(8));
            r.addView(iconTile(R.drawable.ic_clock,MUTED,SURFACE2,44),new LinearLayout.LayoutParams(dp(44),dp(44)));
            LinearLayout t=column();t.setPadding(dp(14),0,0,0);t.addView(text("Belum ada riwayat",15,WHITE,true));t.addView(text("Hasil kompresi dan unduhan akan muncul di sini.",12,MUTED,false),lp(-1,-2,dp(2)));
            r.addView(t,new LinearLayout.LayoutParams(0,-2,1));hb.addView(r);
        }else{
            java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("dd MMM · HH:mm",new Locale("id","ID"));
            for(int i=0;i<Math.min(5,hist.size());i++){
                String[] h=hist.get(i);boolean comp=h[0].equals("compress");
                LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(8),0,dp(8));
                r.addView(iconTile(comp?R.drawable.ic_archive:h[0].equals("upscale")?R.drawable.ic_cpu:R.drawable.ic_download,comp?PINK:RED,comp?TILE:TILE,44),new LinearLayout.LayoutParams(dp(44),dp(44)));
                LinearLayout t=column();t.setPadding(dp(14),0,0,0);
                TextView title=text(h[2],14,WHITE,true);title.setSingleLine(true);title.setEllipsize(android.text.TextUtils.TruncateAt.END);t.addView(title);
                String when="";try{when=fmt.format(new Date(Long.parseLong(h[1])));}catch(Exception ignored){}
                TextView sub=text(h[3]+(when.isEmpty()?"":"  ·  "+when),12,MUTED,false);sub.setSingleLine(true);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);t.addView(sub,lp(-1,-2,dp(2)));
                r.addView(t,new LinearLayout.LayoutParams(0,-2,1));hb.addView(r);
            }
        }
        hc.addView(hb);add(hc,0,dp(10));

        add(space(8));
    }


    // ───────────────────────── Pengaturan ─────────────────────────
    private void settings(){
        add(space(10));add(text("Pengaturan",28,WHITE,true),0,0);
        add(text("Engine, akun, dan informasi aplikasi.",14,MUTED,false),0,dp(6));
        add(section("ENGINE"),0,dp(22));
        MaterialCardView ec=panel(SURFACE,STROKE,22);LinearLayout eb=column();eb.setPadding(dp(16),dp(14),dp(16),dp(16));
        eb.addView(text("Status FFmpeg, yt-dlp, dan gallery-dl disembunyikan. Ketuk tombol di bawah untuk memeriksanya.",12,MUTED,false));
        final LinearLayout chk=pill("Cek Engine",R.drawable.ic_cpu,false);eb.addView(chk,lp(-1,-2,dp(12)));
        final LinearLayout box=column();box.setVisibility(View.GONE);
        engineRow(box,"FFmpeg",ffmpegReady?"Siap":"Belum siap",ffmpegReady);
        if(!ffmpegReady&&!ffmpegError.isEmpty())box.addView(text(ffmpegError,11,MUTED,false),lp(-1,-2,dp(2)));
        engineRow(box,"yt-dlp",ytdlpReady?"Siap":"Belum siap",ytdlpReady);
        boolean gdOk=GalleryDl.hasBundle(this);
        engineRow(box,"gallery-dl",gdOk?"Terpasang":"Tidak terpasang",gdOk);
        if(gdOk){LinearLayout gt=pill("Uji gallery-dl",R.drawable.ic_cpu,false);box.addView(gt,lp(-1,-2,dp(10)));gt.setOnClickListener(v->testGalleryDl(gt));}
        else box.addView(text("Bahan gallery-dl belum dibundel. Jalankan ~/jt.sh dengan Python dan pip di Termux (pkg install python).",11,MUTED,false),lp(-1,-2,dp(2)));
        LinearLayout upd=pill("Perbarui yt-dlp",R.drawable.ic_refresh,false);box.addView(upd,lp(-1,-2,dp(14)));
        upd.setOnClickListener(v->updateYtDlpNightly(upd));
        eb.addView(box,lp(-1,-2,dp(8)));
        chk.setOnClickListener(v->{boolean show=box.getVisibility()!=View.VISIBLE;box.setVisibility(show?View.VISIBLE:View.GONE);setPillText(chk,show?"Sembunyikan Engine":"Cek Engine");});
        ec.addView(eb);add(ec,0,dp(10));

        add(section("INSTAGRAM"),0,dp(24));
        MaterialCardView ic=panel(SURFACE,STROKE,22);LinearLayout ib=column();ib.setPadding(dp(16),dp(14),dp(16),dp(16));
        boolean igIn=igLoggedIn();
        engineRow(ib,"Akun Instagram",igIn?"Terhubung":"Belum masuk",igIn);
        ib.addView(text("Cara masuk: ketuk Masuk ke Instagram, login dengan akunmu (kode 2FA jika diminta). Jendela menutup otomatis setelah berhasil, lalu tempel link Instagram di halaman Unduh.",12,MUTED,false),lp(-1,-2,dp(6)));
        ib.addView(text("Cara keluar: ketuk Keluar dari Instagram. Sesi dihapus dari aplikasi. Untuk menutup sesi di server Instagram, keluar juga dari akunmu di aplikasi atau situs Instagram.",12,MUTED,false),lp(-1,-2,dp(8)));
        ib.addView(text("Saran: pakai akun cadangan. Instagram bisa membatasi akun yang dipakai untuk mengunduh otomatis.",12,0xFFFFB45C,false),lp(-1,-2,dp(8)));
        if(!igIn){
            LinearLayout inBtn=pill("Masuk ke Instagram",R.drawable.ic_check,true);ib.addView(inBtn,lp(-1,-2,dp(14)));
            inBtn.setOnClickListener(v->showIgLogin());
        }else{
            LinearLayout outBtn=pill("Keluar dari Instagram",R.drawable.ic_cancel,false);ib.addView(outBtn,lp(-1,-2,dp(14)));
            outBtn.setOnClickListener(v->{igLogout();toast("Keluar dari Instagram. Sesi dihapus dari aplikasi.");renderTab("settings");});
        }
        ic.addView(ib);add(ic,0,dp(10));

        add(section("TENTANG APLIKASI"),0,dp(24));
        MaterialCardView ac=panel(SURFACE,STROKE,22);LinearLayout ab=column();ab.setPadding(dp(16),dp(16),dp(16),dp(16));
        String ver="-";try{ver=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}
        LinearLayout ah=new LinearLayout(this);ah.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);ah.addView(logo,new LinearLayout.LayoutParams(dp(64),dp(64)));
        LinearLayout at=column();at.setPadding(dp(16),0,0,0);
        at.addView(text("Jar Tools",22,WHITE,true));
        at.addView(text("Versi "+ver,13,MUTED,false),lp(-1,-2,dp(2)));
        TextView by=text("by JAR ENGINE",12,PINK,true);by.setLetterSpacing(.25f);at.addView(by,lp(-1,-2,dp(6)));
        ah.addView(at,new LinearLayout.LayoutParams(0,-2,1));ab.addView(ah);
        infoRow(ab,"Developer","JAR ENGINE");
        infoRow(ab,"Versi aplikasi",ver);
        infoRow(ab,"Fungsi","Alat media: kompres video, unduh media, dan upscale foto. Pemrosesan berjalan di perangkatmu.");
        infoRow(ab,"Lisensi aplikasi",LicenseData.APP_LICENSE);
        LinearLayout licBtn=pill("Lisensi",R.drawable.ic_doc,false);ab.addView(licBtn,lp(-1,-2,dp(16)));
        licBtn.setOnClickListener(v->showLicenses());
        ac.addView(ab);add(ac,0,dp(10));
        add(space(8));
    }

    private void infoRow(LinearLayout parent,String label,String value){
        LinearLayout r=new LinearLayout(this);r.setPadding(0,dp(12),0,0);
        r.addView(text(label,13,MUTED,false),new LinearLayout.LayoutParams(dp(112),-2));
        TextView v=text(value,14,WHITE,false);v.setLineSpacing(dp(2),1f);r.addView(v,new LinearLayout.LayoutParams(0,-2,1));
        parent.addView(r,lp(-1,-2,0));
    }

    private TextView linkText(String s,int size,int color){
        TextView t=text(s,size,color,false);t.setLineSpacing(dp(2),1f);
        android.text.util.Linkify.addLinks(t,android.text.util.Linkify.WEB_URLS);t.setLinkTextColor(ACCENT);
        return t;
    }

    // Layar penuh: daftar lisensi engine dan pustaka yang dipakai.
    private void showLicenses(){
        final android.app.Dialog dlg=new android.app.Dialog(this,android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root=column();root.setBackgroundColor(BG);
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(18),dp(12),dp(8),dp(12));bar.setBackgroundColor(SURFACE);
        bar.addView(text("Lisensi",17,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView close=text("Tutup",14,ACCENT,true);close.setPadding(dp(14),dp(8),dp(14),dp(8));bar.addView(close);
        root.addView(bar);
        View sep=new View(this);sep.setBackgroundColor(STROKE);root.addView(sep,new LinearLayout.LayoutParams(-1,dp(1)));
        ScrollView sv=new ScrollView(this);LinearLayout body=column();body.setPadding(dp(18),dp(14),dp(18),dp(28));
        body.addView(linkText("Jar Tools dibangun dengan engine dan pustaka sumber terbuka berikut. Hak cipta tetap milik pembuat masing-masing.",13,MUTED));
        for(String[] it:LicenseData.ITEMS){
            MaterialCardView c=panel(SURFACE,STROKE,18);LinearLayout b=column();b.setPadding(dp(14),dp(12),dp(14),dp(14));
            b.addView(text(it[0],15,WHITE,true));
            b.addView(text("Lisensi: "+it[1],13,ACCENT,true),lp(-1,-2,dp(4)));
            b.addView(text(it[2],12,MUTED,false),lp(-1,-2,dp(6)));
            if(!it[3].isEmpty())b.addView(linkText("Sumber: "+it[3],12,MUTED),lp(-1,-2,dp(6)));
            if(!it[4].isEmpty())b.addView(linkText(it[4],12,MUTED),lp(-1,-2,dp(6)));
            c.addView(b);body.addView(c,lp(-1,-2,dp(10)));
        }
        body.addView(text("Tentang lisensi aplikasi",14,WHITE,true),lp(-1,-2,dp(22)));
        body.addView(linkText(LicenseData.gplNotice(),12,MUTED),lp(-1,-2,dp(6)));
        body.addView(text("Penafian",14,WHITE,true),lp(-1,-2,dp(18)));
        body.addView(text(LicenseData.DISCLAIMER,12,MUTED,false),lp(-1,-2,dp(6)));
        sv.addView(body);root.addView(sv,new LinearLayout.LayoutParams(-1,0,1));
        dlg.setContentView(root);
        close.setOnClickListener(v->dlg.dismiss());
        dlg.show();
    }

    // ═════════════════════════ Upscale & Restorasi Foto (RealSR-NCNN / Real-ESRGAN) ═════════════════════════
    private interface IntCb{void on(int i);}

    // index model: 0 x4plus, 1 General v3, 2 Anime v3, 3 Nomos8kSC
    private static final String[][] UP_MODELS={
        {"models-Real-ESRGAN","Real-ESRGAN x4plus","Foto umum: manusia, hewan, pemandangan",
         "Model serbaguna paling populer. Memulihkan tekstur foto nyata, mengurangi noise, blur, dan artefak kompresi. Kualitas tinggi, proses lebih lambat."},
        {"models-RealeSR-general-v3","Real-ESRGAN General v3","Foto umum cepat & ringan, screenshot",
         "Model kecil dan cepat untuk foto sehari-hari, hasil kompresi, dan gambar dengan tepi bersih. Hasil natural, tidak menambah tekstur berlebihan."},
        {"models-Real-ESRGANv3-anime","Real-ESRGAN Anime v3","Anime, donghua, kartun, ilustrasi",
         "Dioptimalkan untuk anime dan donghua: garis tegas, warna bersih, tanpa tekstur palsu. Mendukung skala asli 2×, 3×, dan 4×."},
        {"models-ESRGAN-Nomos8kSC","ESRGAN Nomos8kSC","Foto detail tinggi, tekstur halus",
         "Model ESRGAN yang dilatih pada foto (dataset Nomos8k) untuk detail tajam dan tekstur halus. Berat: proses paling lambat dan memakai memori terbesar."}
    };
    private static final int[][] UP_NATIVE={{4},{4},{2,3,4},{4}};
    private static final String[] UP_KINDS={"Otomatis / foto umum","Manusia / potret","Anime / donghua","Pemandangan / alam","Hewan","Ilustrasi / kartun / digital art","Foto lama / buram / kompresi","Screenshot / teks / dokumen"};
    private static final int[] UP_REC={0,0,2,3,0,2,0,1};
    private static final int[] UP_ALT={1,3,0,0,3,0,1,0};
    private static final String[] UP_WHY={
        "Foto umum: Real-ESRGAN x4plus paling serbaguna untuk foto nyata. General v3 jika ingin lebih cepat.",
        "Manusia: x4plus menjaga tekstur kulit dan wajah tetap natural. Nomos8kSC sebagai alternatif untuk detail lebih tajam.",
        "Anime/donghua: Anime v3 menjaga garis tegas dan warna bersih. x4plus hanya jika gambarnya berupa foto.",
        "Pemandangan: Nomos8kSC menonjolkan detail daun, batu, dan langit. x4plus memberi hasil yang lebih lembut.",
        "Hewan: x4plus memulihkan bulu dan tekstur secara natural. Nomos8kSC jika ingin hasil lebih tajam.",
        "Ilustrasi/kartun: Anime v3 cocok untuk gambar dengan warna datar dan garis jelas. x4plus untuk ilustrasi realistis.",
        "Foto lama/buram: x4plus menangani noise, blur, dan artefak kompresi. General v3 lebih cepat untuk kerusakan ringan.",
        "Screenshot/teks: General v3 menjaga tepi bersih dan cepat. Hindari model detail tinggi yang bisa menambah tekstur palsu."};
    private static final long UP_MAX_NATIVE_PIX=64000000L;

    private Uri upUri;private String upName="";private Bitmap upPreview;private int upW,upH;private long upSize;
    private int upModel=0,upKind=0,upMode=0,upScale=2;
    private volatile boolean upProcessing=false,upCancel=false,upSaving=false,upSaved=false,upSrcJpeg=true;
    private int upPct=0;private boolean upIndet=false;private String upStatus="";private long upStart=0;
    private File upResult;private Bitmap upBeforeBmp,upAfterBmp;private int upResW,upResH;private int upUsedScale=2,upUsedModel=0;
    private volatile java.lang.Process upProc;
    private LinearLayout upModelHolder,upOptHolder,upCompareHolder,upRunBtn,upProgBox,upSaveBtn;
    private TextView upPctLabel,upStatusLabel,upCancelLabel;private LinearProgressIndicator upInd;
    private final Runnable upTick=new Runnable(){@Override public void run(){if(!upProcessing)return;updateUpUi();handler.postDelayed(this,1000);}};

    private final ActivityResultLauncher<String[]> photoPicker=registerForActivityResult(
        new ActivityResultContracts.OpenDocument(), uri->{
            if(uri!=null){
                try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
                loadUpscalePhoto(uri);
            }
        });

    private File upEngineFile(){File f=new File(getApplicationInfo().nativeLibraryDir,"librealsr-ncnn.so");return f.isFile()?f:null;}
    private int nativeFor(int model,int t){int[] n=UP_NATIVE[model];for(int v:n)if(v>=t)return v;return n[n.length-1];}
    private String mpText(long pix){return String.format(Locale.US,"%.1f MP",pix/1000000.0);}

    private Bitmap applyExif(Bitmap b,int o){
        android.graphics.Matrix m=new android.graphics.Matrix();
        switch(o){
            case 2:m.postScale(-1,1);break;case 3:m.postRotate(180);break;case 4:m.postScale(1,-1);break;
            case 5:m.postRotate(90);m.postScale(-1,1);break;case 6:m.postRotate(90);break;
            case 7:m.postRotate(-90);m.postScale(-1,1);break;case 8:m.postRotate(-90);break;
            default:return b;
        }
        Bitmap r=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);if(r!=b)b.recycle();return r;
    }
    private int exifOrientation(Uri uri){
        try(InputStream is=getContentResolver().openInputStream(uri)){if(is!=null)return new android.media.ExifInterface(is).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);}catch(Exception ignored){}
        return 1;
    }
    private Bitmap decodeSampled(File f,int maxDim){
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getAbsolutePath(),o);
        int s=1;while(o.outWidth/s>maxDim||o.outHeight/s>maxDim)s*=2;
        BitmapFactory.Options o2=new BitmapFactory.Options();o2.inSampleSize=s;return BitmapFactory.decodeFile(f.getAbsolutePath(),o2);
    }

    private void loadUpscalePhoto(Uri uri){
        if(upProcessing){toast("Tunggu proses selesai.");return;}
        new Thread(()->{
            try{
                String name="foto";long size=0;Cursor c=null;
                try{c=getContentResolver().query(uri,null,null,null,null);if(c!=null&&c.moveToFirst()){int ni=c.getColumnIndex(OpenableColumns.DISPLAY_NAME),si=c.getColumnIndex(OpenableColumns.SIZE);if(ni>=0)name=c.getString(ni);if(si>=0)size=c.getLong(si);}}catch(Exception ignored){}finally{if(c!=null)c.close();}
                BitmapFactory.Options bo=new BitmapFactory.Options();bo.inJustDecodeBounds=true;
                try(InputStream is=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(is,null,bo);}
                if(bo.outWidth<=0)throw new IOException("Format foto tidak didukung");
                int orient=exifOrientation(uri);
                int s=1;while(bo.outWidth/s>2048||bo.outHeight/s>2048)s*=2;
                BitmapFactory.Options o2=new BitmapFactory.Options();o2.inSampleSize=s;Bitmap b;
                try(InputStream is=getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(is,null,o2);}
                if(b==null)throw new IOException("Foto tidak bisa dibaca");
                b=applyExif(b,orient);
                final int w=(orient>=5&&orient<=8)?bo.outHeight:bo.outWidth,h=(orient>=5&&orient<=8)?bo.outWidth:bo.outHeight;
                final Bitmap fb=b;final String fn=name;final long fs=size;
                runOnUiThread(()->{
                    upUri=uri;upName=fn;upPreview=fb;upW=w;upH=h;upSize=fs;
                    upResult=null;upBeforeBmp=null;upAfterBmp=null;upStatus="";upPct=0;upSaved=false;
                    if(currentTab.equals("upscale"))renderTab("upscale");
                });
            }catch(Exception e){String m=safeMessage(e);runOnUiThread(()->toast("Foto gagal dibuka: "+m));}
        }).start();
    }

    private void upscale(){
        add(space(10));add(text("Upscale & Restorasi Foto",28,WHITE,true),0,0);
        add(text("Perjelas foto dengan model AI yang berjalan offline di perangkat. Hasil dilihat dulu sebelum disimpan.",14,MUTED,false),0,dp(6));
        if(upEngineFile()==null){
            MaterialCardView w=panel(SURFACE,STROKE,22);LinearLayout wb=column();wb.setPadding(dp(18),dp(18),dp(18),dp(18));
            wb.addView(text("Engine upscale tidak tersedia",15,0xFFFFB45C,true));
            wb.addView(text("Engine hanya dibundel untuk perangkat ARM64 (arm64-v8a). Perangkat atau emulator ini tidak didukung.",12,MUTED,false),lp(-1,-2,dp(6)));
            w.addView(wb);add(w,0,dp(18));return;
        }
        add(section("FOTO"),0,dp(22));
        MaterialCardView pc=panel(SURFACE,STROKE,22);LinearLayout pb=column();
        if(upPreview==null){
            pb.setGravity(Gravity.CENTER_HORIZONTAL);pb.setPadding(dp(24),dp(32),dp(24),dp(24));
            pb.addView(iconTile(R.drawable.ic_plus,ACCENT,TILE,64),new LinearLayout.LayoutParams(dp(64),dp(64)));
            TextView d=text("Belum ada foto. Pilih foto dari penyimpanan untuk melihat preview.",13,MUTED,false);d.setGravity(Gravity.CENTER);pb.addView(d,lp(-2,-2,dp(14)));
            LinearLayout pick=pill("Pilih Foto",R.drawable.ic_plus,true);pb.addView(pick,lp(-1,-2,dp(16)));pick.setOnClickListener(v->{if(upProcessing)toast("Tunggu proses selesai.");else photoPicker.launch(new String[]{"image/*"});});
        }else{
            ImageView iv=new ImageView(this);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);iv.setBackgroundColor(0xFF000000);iv.setImageBitmap(upPreview);
            pb.addView(iv,lp(-1,dp(240),0));
            LinearLayout info=column();info.setPadding(dp(16),dp(12),dp(16),dp(16));
            TextView nm=text(upName,15,WHITE,true);nm.setSingleLine(true);nm.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);info.addView(nm);
            info.addView(text(upW+" × "+upH+"  ·  "+mpText((long)upW*upH)+(upSize>0?"  ·  "+formatBytes(upSize):""),12,MUTED,false),lp(-1,-2,dp(3)));
            LinearLayout pick=pill("Ganti Foto",R.drawable.ic_refresh,false);info.addView(pick,lp(-1,-2,dp(12)));pick.setOnClickListener(v->{if(upProcessing)toast("Tunggu proses selesai.");else photoPicker.launch(new String[]{"image/*"});});
            pb.addView(info);
        }
        pc.addView(pb);add(pc,0,dp(10));

        TextView[] s1=new TextView[1],s2=new TextView[1];ImageView[] c1=new ImageView[1],c2=new ImageView[1];
        upModelBtn=toggleBtn("MODEL AI",upOpenModel,s1,c1);upModelSum=s1[0];upModelChev=c1[0];
        upOptBtn=toggleBtn("MODE & SKALA",upOpenOpts,s2,c2);upOptSum=s2[0];upOptChev=c2[0];
        LinearLayout trow=new LinearLayout(this);trow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tp1=new LinearLayout.LayoutParams(0,-2,1),tp2=new LinearLayout.LayoutParams(0,-2,1);tp1.rightMargin=dp(5);tp2.leftMargin=dp(5);
        trow.addView(upModelBtn,tp1);trow.addView(upOptBtn,tp2);add(trow,0,dp(22));
        upEstHolder=column();
        upModelHolder=column();upModelHolder.setVisibility(upOpenModel?View.VISIBLE:View.GONE);add(upModelHolder,0,dp(12));renderUpModels();
        upOptHolder=column();upOptHolder.setVisibility(upOpenOpts?View.VISIBLE:View.GONE);add(upOptHolder,0,dp(12));renderUpOptions();
        add(upEstHolder,0,dp(12));
        upModelBtn.setOnClickListener(v->{upOpenModel=!upOpenModel;upModelHolder.setVisibility(upOpenModel?View.VISIBLE:View.GONE);styleToggle(upModelBtn,upModelChev,upOpenModel);});
        upOptBtn.setOnClickListener(v->{upOpenOpts=!upOpenOpts;upOptHolder.setVisibility(upOpenOpts?View.VISIBLE:View.GONE);styleToggle(upOptBtn,upOptChev,upOpenOpts);});
        refreshUpToggles();

        upRunBtn=pill("Proses Foto",R.drawable.ic_cpu,true);add(upRunBtn,0,dp(18));upRunBtn.setOnClickListener(v->startUpscale());
        updateUpUi();
        add(space(8));
    }

    private boolean upOpenModel=false,upOpenOpts=false;
    private LinearLayout upModelBtn,upOptBtn,upEstHolder;private TextView upModelSum,upOptSum;private ImageView upModelChev,upOptChev;
    private LinearLayout toggleBtn(String title,boolean open,TextView[] sumOut,ImageView[] chevOut){
        LinearLayout b=column();b.setPadding(dp(14),dp(12),dp(12),dp(12));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
        TextView t=text(title,11,ACCENT,true);t.setLetterSpacing(.1f);top.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        ImageView ch=new ImageView(this);ch.setImageResource(R.drawable.ic_chevron);ch.setColorFilter(WHITE);top.addView(ch,new LinearLayout.LayoutParams(dp(16),dp(16)));
        b.addView(top);
        TextView sm=text("",13,WHITE,true);sm.setSingleLine(true);sm.setEllipsize(android.text.TextUtils.TruncateAt.END);b.addView(sm,lp(-1,-2,dp(4)));
        sumOut[0]=sm;chevOut[0]=ch;styleToggle(b,ch,open);return b;
    }
    private void styleToggle(LinearLayout b,ImageView ch,boolean open){
        GradientDrawable g=rounded(open?SURFACE:INPUT,16);g.setStroke(dp(open?2:1),open?ACCENT:STROKE);b.setBackground(g);
        ch.setRotation(open?270f:90f);b.setClickable(true);b.setFocusable(true);
    }
    private void refreshUpToggles(){
        if(upModelSum!=null)upModelSum.setText(UP_MODELS[upModel][1]);
        if(upOptSum!=null)upOptSum.setText((upMode==0?"Upscale":"Restorasi")+" · "+upScale+"×");
    }

    private void renderUpModels(){
        if(upModelHolder==null)return;upModelHolder.removeAllViews();
        for(int i=0;i<UP_MODELS.length;i++){
            final int idx=i;boolean sel=i==upModel;
            MaterialCardView c=panel(SURFACE,sel?ACCENT:STROKE,18);c.setStrokeColor(sel?ACCENT:STROKE);c.setStrokeWidth(dp(sel?2:1));
            LinearLayout r=column();r.setPadding(dp(14),dp(14),dp(14),dp(14));
            LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
            View dot=new View(this);GradientDrawable dg=new GradientDrawable();dg.setShape(GradientDrawable.OVAL);
            if(sel)dg.setColor(ACCENT);else{dg.setColor(0x00000000);dg.setStroke(dp(2),MUTED);}
            dot.setBackground(dg);top.addView(dot,new LinearLayout.LayoutParams(dp(16),dp(16)));
            TextView nm=text(UP_MODELS[i][1],15,WHITE,true);nm.setPadding(dp(10),0,dp(8),0);top.addView(nm,new LinearLayout.LayoutParams(0,-2,1));
            r.addView(top);
            TextView fn=text(UP_MODELS[i][2],12,ACCENT,true);fn.setPadding(dp(26),dp(4),0,0);r.addView(fn);
            TextView ds=text(UP_MODELS[i][3],12,MUTED,false);ds.setPadding(dp(26),dp(4),0,0);r.addView(ds);
            StringBuilder sc=new StringBuilder();for(int n:UP_NATIVE[i]){if(sc.length()>0)sc.append(", ");sc.append(n).append("×");}
            TextView meta=text("Skala asli: "+sc+"  ·  Berkas model: "+UP_MODELS[i][0],11,MUTED,false);meta.setPadding(dp(26),dp(6),0,0);r.addView(meta);
            c.addView(r);c.setClickable(true);c.setOnClickListener(v->{upModel=idx;renderUpModels();renderUpOptions();});
            upModelHolder.addView(c,lp(-1,-2,i==0?0:dp(10)));
        }
        refreshUpToggles();
    }
    private TextView badge(String label,boolean strong){
        TextView t=text(label,10,strong?WHITE:ACCENT,true);t.setPadding(dp(8),dp(3),dp(8),dp(3));
        GradientDrawable g=rounded(strong?ACCENT:INPUT,10);if(!strong)g.setStroke(dp(1),ACCENT);t.setBackground(g);return t;
    }
    private LinearLayout chips(String[] labels,int sel,final IntCb cb){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        for(int i=0;i<labels.length;i++){
            final int idx=i;boolean on=i==sel;
            TextView t=text(labels[i],14,WHITE,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(6),dp(12),dp(6),dp(12));
            GradientDrawable g=rounded(on?ACCENT:INPUT,14);if(!on)g.setStroke(dp(1),STROKE);t.setBackground(g);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(i==0?0:dp(6),0,0,0);row.addView(t,p);
            t.setOnClickListener(v->cb.on(idx));
        }
        return row;
    }
    private void renderUpOptions(){
        if(upOptHolder==null)return;upOptHolder.removeAllViews();
        upOptHolder.addView(chips(new String[]{"Upscale","Restorasi"},upMode,i->{upMode=i;if(upMode==1&&upScale>2)upScale=1;renderUpOptions();}));
        upOptHolder.addView(text(upMode==0?"Perbesar foto 1×, 2×, 3×, atau 4×. Skala di luar skala asli model dibuat dengan menyesuaikan hasil.":"Restorasi memproses foto di resolusi lebih tinggi lalu mengecilkannya kembali ke ukuran target. Noise, blur, dan artefak kompresi berkurang. Default 1× (ukuran sama) atau 2×.",12,MUTED,false),lp(-1,-2,dp(8)));
        final int[] vals=upMode==0?new int[]{1,2,3,4}:new int[]{1,2};
        String[] labels=upMode==0?new String[]{"1×","2×","3×","4×"}:new String[]{"1× (ukuran sama)","2×"};
        int sel=0;for(int i=0;i<vals.length;i++)if(vals[i]==upScale)sel=i;upScale=vals[sel];
        upOptHolder.addView(chips(labels,sel,i->{upScale=vals[i];renderUpOptions();}),lp(-1,-2,dp(12)));
        String est;
        if(upPreview==null)est="Pilih foto untuk melihat perkiraan ukuran hasil.";
        else{
            int n=nativeFor(upModel,upScale);long outW=(long)upW*upScale,outH=(long)upH*upScale;
            est="Hasil: "+outW+" × "+outH+" ("+mpText(outW*outH)+"). Model berjalan di skala "+n+"×"+(n!=upScale?" lalu disesuaikan ke "+upScale+"×.":".");
            long np=(long)upW*upH*n*n;
            if(np>UP_MAX_NATIVE_PIX){double f=Math.sqrt((double)UP_MAX_NATIVE_PIX/np);est+="\nFoto besar: akan dikecilkan otomatis ke ±"+(int)(upW*f)+" × "+(int)(upH*f)+" sebelum diproses agar muat di memori.";}
        }
        TextView e=text(est,12,np_warn(est)?0xFFFFB45C:MUTED,false);e.setPadding(dp(14),dp(12),dp(14),dp(12));e.setBackground(rounded(SURFACE,14));
        if(upEstHolder!=null){upEstHolder.removeAllViews();upEstHolder.addView(e,lp(-1,-2,0));}
        refreshUpToggles();
    }
    private boolean np_warn(String s){return s.contains("Foto besar");}

    private void updateUpUi(){
        if(upProcessing){
            String st=upStatus;if(upIndet&&upStart>0)st+="  ·  "+((System.currentTimeMillis()-upStart)/1000)+" dtk";else if(!upIndet)st+=" ("+upPct+"%)";
            upDialog.show("Memproses foto…",()->cancelUpscale());upDialog.update(upIndet,upPct,st);
        }else upDialog.dismiss();
        if(upRunBtn==null||!currentTab.equals("upscale"))return;
        setPillEnabled(upRunBtn,!upProcessing);
        setPillText(upRunBtn,upProcessing?(upIndet?"Memproses…":"Memproses "+upPct+"%"):"Proses Foto");
    }
    private void upUi(final int pct,final boolean indet,final String status){runOnUiThread(()->{upPct=pct;upIndet=indet;upStatus=status;updateUpUi();});}

    private void cancelUpscale(){
        if(!upProcessing)return;upCancel=true;java.lang.Process p=upProc;if(p!=null)p.destroy();
        upStatus="Menghentikan proses…";updateUpUi();
    }

    private void clearDir(File d){File[] fs=d.listFiles();if(fs!=null)for(File f:fs){if(f.isDirectory())clearDir(f);f.delete();}}

    private File prepareModel(String model)throws IOException{
        File dir=new File(getFilesDir(),"upscale/"+model);dir.mkdirs();
        String[] files=getAssets().list("upscale/"+model);
        if(files==null||files.length==0)throw new IOException("Model "+model+" tidak ditemukan di aplikasi");
        for(String fn:files){
            File out=new File(dir,fn);
            try(InputStream in=getAssets().open("upscale/"+model+"/"+fn)){
                long len=in.available();
                if(out.isFile()&&out.length()==len)continue;
                try(OutputStream os=new FileOutputStream(out)){copy(in,os);}
            }
        }
        return dir;
    }

    private File prepareUpInput(Uri uri,File work,int[] dims)throws IOException{
        BitmapFactory.Options bo=new BitmapFactory.Options();bo.inJustDecodeBounds=true;
        try(InputStream is=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(is,null,bo);}
        if(bo.outWidth<=0)throw new IOException("Format foto tidak didukung");
        int orient=exifOrientation(uri);String mime=bo.outMimeType==null?"":bo.outMimeType;
        boolean jpeg=mime.equals("image/jpeg"),png=mime.equals("image/png"),webp=mime.equals("image/webp");
        if(orient==1&&(jpeg||png||webp)){
            File f=new File(work,"in"+(jpeg?".jpg":png?".png":".webp"));
            try(InputStream is=getContentResolver().openInputStream(uri);OutputStream os=new FileOutputStream(f)){if(is==null)throw new IOException("Foto tidak bisa dibaca");copy(is,os);}
            dims[0]=bo.outWidth;dims[1]=bo.outHeight;upSrcJpeg=jpeg;return f;
        }
        int s=1;while((long)(bo.outWidth/s)*(bo.outHeight/s)>36000000L)s*=2;
        BitmapFactory.Options o2=new BitmapFactory.Options();o2.inSampleSize=s;Bitmap b;
        try(InputStream is=getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(is,null,o2);}
        if(b==null)throw new IOException("Foto tidak bisa didekode");
        b=applyExif(b,orient);
        File f=new File(work,png?"in.png":"in.jpg");
        try(OutputStream os=new FileOutputStream(f)){b.compress(png?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG,png?100:98,os);}
        dims[0]=b.getWidth();dims[1]=b.getHeight();b.recycle();upSrcJpeg=!png;return f;
    }

    private int runFfmpegCmd(java.util.List<String> args)throws Exception{
        File bin=findFfmpegBinary();if(bin==null)throw new IOException("FFmpeg belum siap: "+ffmpegError);
        ArrayList<String> cmd=new ArrayList<>();cmd.add(bin.getAbsolutePath());cmd.add("-y");cmd.add("-hide_banner");cmd.add("-nostdin");cmd.addAll(args);
        ProcessBuilder pb=new ProcessBuilder(cmd);pb.redirectErrorStream(true);applyFfmpegEnv(pb,bin);
        java.lang.Process p=pb.start();upProc=p;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){while(r.readLine()!=null){}}
        int ec=p.waitFor();upProc=null;return ec;
    }

    private boolean runRealsr(File bin,File in,File out,String modelPath,int n,String[] extra,StringBuilder log)throws Exception{
        ArrayList<String> cmd=new ArrayList<>();
        cmd.add(bin.getAbsolutePath());cmd.add("-i");cmd.add(in.getAbsolutePath());cmd.add("-o");cmd.add(out.getAbsolutePath());
        cmd.add("-m");cmd.add(modelPath);cmd.add("-s");cmd.add(String.valueOf(n));cmd.add("-f");cmd.add("png");
        for(String e:extra)cmd.add(e);
        ProcessBuilder pb=new ProcessBuilder(cmd);pb.redirectErrorStream(true);pb.directory(getCacheDir());
        String nl=getApplicationInfo().nativeLibraryDir,old=pb.environment().get("LD_LIBRARY_PATH");
        pb.environment().put("LD_LIBRARY_PATH",nl+(old!=null&&!old.isEmpty()?":"+old:""));
        java.lang.Process p=pb.start();upProc=p;
        java.util.regex.Pattern pat=java.util.regex.Pattern.compile("(\\d{1,3}(?:\\.\\d+)?)%");
        try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
            String line;
            while((line=r.readLine())!=null){
                if(log.length()>3000)log.delete(0,1500);log.append(line).append('\n');
                java.util.regex.Matcher m=pat.matcher(line);
                if(m.find()){try{float v=Float.parseFloat(m.group(1));upUi(5+(int)(Math.max(0f,Math.min(100f,v))*0.85f),false,"Model AI memproses foto…");}catch(Exception ignored){}}
            }
        }
        int ec=p.waitFor();upProc=null;
        android.util.Log.i("JarTools","realsr exit="+ec+"\n"+log);
        return ec==0&&out.isFile()&&out.length()>0;
    }

    private void startUpscale(){
        if(upProcessing){toast("Proses sedang berjalan.");return;}
        if(upUri==null){toast("Pilih foto terlebih dahulu.");return;}
        final File bin=upEngineFile();if(bin==null){toast("Engine upscale tidak tersedia di perangkat ini.");return;}
        final int mi=upModel,scale=upScale;final int nat=nativeFor(mi,scale);
        final String modelDir=UP_MODELS[mi][0],modelName=UP_MODELS[mi][1];final Uri src=upUri;final String srcName=upName;
        upProcessing=true;upCancel=false;upSaved=false;upResult=null;upBeforeBmp=null;upAfterBmp=null;upStart=System.currentTimeMillis();
        upPct=0;upIndet=true;upStatus="Menyiapkan foto dan model…";renderUpCompare();updateUpUi();handler.postDelayed(upTick,1000);
        worker.execute(()->{
            File work=new File(getCacheDir(),"upscale");
            try{
                clearDir(work);work.mkdirs();
                int[] dims=new int[2];File in=prepareUpInput(src,work,dims);int w=dims[0],h=dims[1];
                if(upCancel)throw new InterruptedException("Dibatalkan");
                upUi(2,true,"Menyiapkan model "+modelName+"…");
                File model=prepareModel(modelDir);
                long np=(long)w*h*nat*nat;String shrunkNote="";
                if(np>UP_MAX_NATIVE_PIX){
                    double f=Math.sqrt((double)UP_MAX_NATIVE_PIX/np);int nw=Math.max(16,(int)(w*f)),nh=Math.max(16,(int)(h*f));
                    upUi(3,true,"Foto besar dikecilkan ke "+nw+" × "+nh+"…");
                    File small=new File(work,"in_small.png");
                    int ec=runFfmpegCmd(java.util.Arrays.asList("-i",in.getAbsolutePath(),"-vf","scale="+nw+":"+nh+":flags=lanczos",small.getAbsolutePath()));
                    if(ec!=0||!small.isFile())throw new IOException("Gagal mengecilkan foto besar");
                    in=small;w=nw;h=nh;shrunkNote=" (dikecilkan dulu)";
                }
                final int tw=w*scale,th=h*scale;
                File nativeOut=new File(work,"native.png");
                String[][] attempts={{},{"-t","128"},{"-g","-1","-t","128"}};
                String[] labels={"Model AI memproses foto…","Mencoba ulang dengan tile kecil…","Mencoba ulang dengan CPU (lebih lambat)…"};
                boolean ok=false;StringBuilder log=new StringBuilder();
                for(int a=0;a<attempts.length&&!ok;a++){
                    if(upCancel)throw new InterruptedException("Dibatalkan");
                    upUi(5,true,labels[a]);
                    if(nativeOut.exists())nativeOut.delete();
                    ok=runRealsr(bin,in,nativeOut,model.getAbsolutePath(),nat,attempts[a],log);
                }
                if(upCancel)throw new InterruptedException("Dibatalkan");
                if(!ok){String d=log.toString().trim();if(d.length()>300)d=d.substring(d.length()-300);throw new IOException("Engine upscale gagal. "+d);}
                File result=nativeOut;
                if(nat!=scale){
                    upUi(92,true,"Menyesuaikan ke skala "+scale+"×…");
                    File fin=new File(work,"result.png");
                    int ec=runFfmpegCmd(java.util.Arrays.asList("-i",nativeOut.getAbsolutePath(),"-vf","scale="+tw+":"+th+":flags=lanczos",fin.getAbsolutePath()));
                    if(ec!=0||!fin.isFile())throw new IOException("Gagal menyesuaikan ukuran hasil (FFmpeg exit "+ec+")");
                    nativeOut.delete();result=fin;
                }
                upUi(97,true,"Menyiapkan preview…");
                final Bitmap after=decodeSampled(result,4096);final Bitmap before=decodeSampled(in,2048);
                if(after==null||before==null)throw new IOException("Preview hasil tidak bisa dibuat");
                final File fr=result;final int rw=tw,rh=th;final String note=shrunkNote;
                runOnUiThread(()->{
                    upProcessing=false;upResult=fr;upBeforeBmp=before;upAfterBmp=after;upResW=rw;upResH=rh;upUsedScale=scale;upUsedModel=mi;
                    upPct=100;upIndet=false;upStatus="Selesai"+note+" · "+modelName+" · "+scale+"× · periksa hasil lalu tekan Simpan";
                    updateUpUi();showTab("upscale_result");showBanner("Selesai – periksa hasil, lalu tekan Simpan");
                });
            }catch(InterruptedException e){runOnUiThread(()->{upProcessing=false;upIndet=false;upPct=0;upStatus="Proses dibatalkan.";updateUpUi();});}
            catch(Throwable e){String m=safeMessage(e instanceof Exception?(Exception)e:new Exception(e));runOnUiThread(()->{upProcessing=false;upIndet=false;upStatus="Gagal: "+m;updateUpUi();toast("Upscale: "+m);});}
            finally{upProc=null;}
        });
    }

    private void renderUpCompare(){
        if(upCompareHolder==null)return;upCompareHolder.removeAllViews();upSaveBtn=null;
        if(upAfterBmp==null||upBeforeBmp==null||upResult==null)return;
        upCompareHolder.addView(section("PERBANDINGAN SEBELUM & SESUDAH"),lp(-1,-2,dp(14)));
        TextView info=text("Sebelum "+upW+" × "+upH+"  →  Sesudah "+upResW+" × "+upResH+"  ·  "+UP_MODELS[upUsedModel][1]+" · "+upUsedScale+"×",12,MUTED,false);
        upCompareHolder.addView(info,lp(-1,-2,dp(8)));
        MaterialCardView cc=panel(0xFF000000,STROKE,18);
        CompareView cv=new CompareView(this);cv.set(upBeforeBmp,upAfterBmp);
        cc.addView(cv,new FrameLayout.LayoutParams(-1,dp(440)));
        upCompareHolder.addView(cc,lp(-1,-2,dp(10)));
        upCompareHolder.addView(text("Geser garis untuk membandingkan · cubit untuk zoom · ketuk dua kali untuk memperbesar",11,MUTED,false),lp(-1,-2,dp(8)));
        TextView full=text("Buka layar penuh",12,ACCENT,true);full.setPadding(0,dp(8),0,dp(4));upCompareHolder.addView(full,lp(-1,-2,dp(2)));full.setOnClickListener(v->showUpFullscreen());
    }

    private void showUpFullscreen(){
        if(upBeforeBmp==null||upAfterBmp==null)return;
        final android.app.Dialog d=new android.app.Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xFF000000);
        CompareView cv=new CompareView(this);cv.set(upBeforeBmp,upAfterBmp);root.addView(cv,new FrameLayout.LayoutParams(-1,-1));
        TextView close=text("Tutup",14,WHITE,true);close.setBackground(rounded(ACCENT,22));close.setPadding(dp(22),dp(11),dp(22),dp(11));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);cp.bottomMargin=dp(32);root.addView(close,cp);
        close.setOnClickListener(v->d.dismiss());d.setContentView(root);d.show();
    }

    private void saveUpscaleResult(){
        if(upResult==null||!upResult.isFile()){toast("Belum ada hasil untuk disimpan.");return;}
        if(upSaving||upSaved)return;
        final File res=upResult;final boolean jpeg=upSrcJpeg;final int sc=upUsedScale;final String model=UP_MODELS[upUsedModel][1];
        String base=upName;int dot=base.lastIndexOf('.');if(dot>0)base=base.substring(0,dot);base=base.replaceAll("[^A-Za-z0-9._-]","_");
        final String fbase="JarTools_"+(upMode==0?"Upscale":"Restorasi")+"_"+stampNow()+"_"+sc+"x";
        upSaving=true;setPillEnabled(upSaveBtn,false);setPillText(upSaveBtn,"Menyimpan…");
        worker.execute(()->{
            File tmp=null;
            try{
                File toSave=res;
                if(jpeg&&ffmpegReady){
                    tmp=new File(getCacheDir(),"upscale/save_"+System.currentTimeMillis()+".jpg");
                    int ec=runFfmpegCmd(java.util.Arrays.asList("-i",res.getAbsolutePath(),"-q:v","2",tmp.getAbsolutePath()));
                    if(ec==0&&tmp.isFile()&&tmp.length()>0)toSave=tmp;
                }
                String name=fbase+(toSave.getName().endsWith(".jpg")?".jpg":".png");
                saveImageToGallery(toSave,name,"Pictures/JarTools/Upscale");
                final long sz=toSave.length();
                runOnUiThread(()->{
                    upSaving=false;upSaved=true;setPillText(upSaveBtn,"Tersimpan di Galeri");setPillEnabled(upSaveBtn,false);
                    addHistory("upscale","Upscale: "+upName,model+" · "+sc+"× · "+formatBytes(sz));
                    showBanner("Selesai – Tersimpan di Galeri");
                });
            }catch(Exception e){String m=safeMessage(e);runOnUiThread(()->{upSaving=false;setPillEnabled(upSaveBtn,true);setPillText(upSaveBtn,"Simpan ke Galeri");toast("Gagal menyimpan: "+m);});}
            finally{if(tmp!=null)tmp.delete();}
        });
    }

    // Tampilan sebelum/sesudah: garis pembagi + gagang, label "Sebelum"/"Sesudah", zoom cubit & geser.
    private class CompareView extends View{
        private Bitmap before,after;private float split=0.5f,z=1f,tx=0f,ty=0f,base=1f;
        private final android.graphics.Paint bp=new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        private final android.graphics.Paint lp2=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint hp=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Paint tp=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path tri=new android.graphics.Path();
        private boolean dragSplit=false;private float lastX,lastY;
        private final ScaleGestureDetector sd;private final GestureDetector gd;
        CompareView(Context c){
            super(c);
            lp2.setColor(0xFFFFFFFF);lp2.setStrokeWidth(dp(2));
            tp.setColor(0xFFFFFFFF);tp.setTextSize(dp(15));tp.setShadowLayer(dp(3),0,0,0xFF000000);
            sd=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                @Override public boolean onScale(ScaleGestureDetector d){zoomAt(z*d.getScaleFactor(),d.getFocusX(),d.getFocusY());return true;}
            });
            gd=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){
                @Override public boolean onDown(MotionEvent e){return true;}
                @Override public boolean onDoubleTap(MotionEvent e){if(z>1.5f){z=1f;fit();}else zoomAt(4f,e.getX(),e.getY());invalidate();return true;}
            });
        }
        void set(Bitmap b,Bitmap a){before=b;after=a;fit();invalidate();}
        private void fit(){
            if(after==null||getWidth()==0||getHeight()==0)return;
            base=Math.min((float)getWidth()/after.getWidth(),(float)getHeight()/after.getHeight());z=1f;tx=0f;ty=0f;clampPan();
        }
        private void zoomAt(float nz,float fx,float fy){
            nz=Math.max(1f,Math.min(12f,nz));float ratio=nz/z;tx=fx-(fx-tx)*ratio;ty=fy-(fy-ty)*ratio;z=nz;clampPan();invalidate();
        }
        private void clampPan(){
            if(after==null)return;float s=base*z,iw=after.getWidth()*s,ih=after.getHeight()*s;
            tx=iw<=getWidth()?(getWidth()-iw)/2f:Math.max(getWidth()-iw,Math.min(0f,tx));
            ty=ih<=getHeight()?(getHeight()-ih)/2f:Math.max(getHeight()-ih,Math.min(0f,ty));
        }
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);fit();}
        @Override protected void onDraw(android.graphics.Canvas c){
            c.drawColor(0xFF000000);
            if(after==null||before==null)return;
            float s=base*z;
            c.save();c.translate(tx,ty);c.scale(s,s);c.drawBitmap(after,0,0,bp);c.restore();
            float sx=split*getWidth();
            c.save();c.clipRect(0,0,sx,getHeight());c.translate(tx,ty);c.scale(s,s);
            c.scale((float)after.getWidth()/before.getWidth(),(float)after.getHeight()/before.getHeight());
            c.drawBitmap(before,0,0,bp);c.restore();
            c.drawLine(sx,0,sx,getHeight(),lp2);
            float cy=getHeight()/2f,r=dp(22);
            hp.setStyle(android.graphics.Paint.Style.FILL);hp.setColor(0xCC4A5568);c.drawCircle(sx,cy,r,hp);
            hp.setStyle(android.graphics.Paint.Style.STROKE);hp.setStrokeWidth(dp(2));hp.setColor(0xFFFFFFFF);c.drawCircle(sx,cy,r,hp);
            hp.setStyle(android.graphics.Paint.Style.FILL);
            tri.reset();tri.moveTo(sx-dp(5),cy-dp(7));tri.lineTo(sx-dp(5),cy+dp(7));tri.lineTo(sx-dp(13),cy);tri.close();c.drawPath(tri,hp);
            tri.reset();tri.moveTo(sx+dp(5),cy-dp(7));tri.lineTo(sx+dp(5),cy+dp(7));tri.lineTo(sx+dp(13),cy);tri.close();c.drawPath(tri,hp);
            tp.setTextAlign(android.graphics.Paint.Align.LEFT);c.drawText("Sebelum",dp(16),dp(30),tp);
            tp.setTextAlign(android.graphics.Paint.Align.RIGHT);c.drawText("Sesudah",getWidth()-dp(16),dp(30),tp);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
            sd.onTouchEvent(e);gd.onTouchEvent(e);
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    lastX=e.getX();lastY=e.getY();dragSplit=z<=1.01f||Math.abs(e.getX()-split*getWidth())<dp(36);
                    if(dragSplit){split=Math.max(0f,Math.min(1f,e.getX()/getWidth()));invalidate();}
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:dragSplit=false;break;
                case MotionEvent.ACTION_MOVE:
                    if(e.getPointerCount()==1&&!sd.isInProgress()){
                        float x=e.getX(),y=e.getY();
                        if(dragSplit)split=Math.max(0f,Math.min(1f,x/getWidth()));
                        else{tx+=x-lastX;ty+=y-lastY;clampPan();}
                        lastX=x;lastY=y;invalidate();
                    }
                    break;
                case MotionEvent.ACTION_POINTER_UP:{int i=e.getActionIndex()==0?1:0;lastX=e.getX(i);lastY=e.getY(i);break;}
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:dragSplit=false;break;
                default:break;
            }
            return true;
        }
    }

    // ═════════════════════════ Alur UI baru: popup proses, estimasi, halaman hasil ═════════════════════════
    private ImageView headBack,headLogo;
    private MaterialCardView estCard;private LinearLayout compSaveBtn;private TextView estOrig,estNew,estPct,estNote;private GapBar estBar;
    private File compResult;private VideoMeta compSrcMeta,compOutMeta;private Bitmap compBefore,compAfter;private String compSrcName="";
    private volatile boolean compSaved=false,compSaving=false;
    private final ProcDialog compDialog=new ProcDialog(),upDialog=new ProcDialog();

    // Bar progres bergaya segmen + celah + titik akhir (mengikuti referensi popup).
    private class GapBar extends View{
        private float frac=0f;private boolean indet=false;
        private final android.graphics.Paint pa=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG),pt=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rf=new android.graphics.RectF();
        GapBar(Context c){super(c);pa.setColor(ACCENT);pt.setColor(TRACK);}
        void setFrac(float f){frac=Math.max(0f,Math.min(1f,f));invalidate();}
        void setIndet(boolean b){if(indet==b)return;indet=b;invalidate();}
        @Override protected void onDraw(android.graphics.Canvas c){
            float w=getWidth(),h=getHeight(),r=h/2f,gap=dp(4);
            if(indet){
                rf.set(0,0,w,h);c.drawRoundRect(rf,r,r,pt);
                float segW=w*0.3f,ph=(SystemClock.uptimeMillis()%1400L)/1400f,st=(w+segW)*ph-segW,a=Math.max(0f,st),b=Math.min(w,st+segW);
                if(b>a){rf.set(a,0,b,h);c.drawRoundRect(rf,r,r,pa);}
                postInvalidateOnAnimation();return;
            }
            float pw=w*frac;
            if(frac>0f){pw=Math.max(pw,h);rf.set(0,0,pw,h);c.drawRoundRect(rf,r,r,pa);}
            float ts=frac>0f?Math.min(w,pw+gap):0f;
            if(frac<1f&&w-ts>h){rf.set(ts,0,w,h);c.drawRoundRect(rf,r,r,pt);c.drawCircle(w-r,r,h*0.2f,pa);}
        }
    }

    // Popup proses (Compress & Upscale): judul, bar progres, persen, peringatan, tombol Batal di tengah.
    private class ProcDialog{
        private android.app.Dialog dlg;private TextView title,status;private GapBar bar;
        void show(String t,final Runnable onCancel){
            if(dlg!=null&&dlg.isShowing()){title.setText(t);return;}
            dlg=new android.app.Dialog(MainActivity.this);dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dlg.setCancelable(false);dlg.setCanceledOnTouchOutside(false);
            LinearLayout box=column();box.setPadding(dp(26),dp(28),dp(26),dp(18));box.setBackground(rounded(SURFACE,28));
            title=text(t,24,WHITE,true);box.addView(title);
            bar=new GapBar(MainActivity.this);box.addView(bar,lp(-1,dp(8),dp(24)));
            status=text("",15,MUTED,false);status.setGravity(Gravity.CENTER);box.addView(status,lp(-1,-2,dp(20)));
            TextView warn=text("Jangan tinggalkan aplikasi sampai pemrosesan selesai, atau prosesnya bisa terhenti. Layar akan tetap menyala.",13,0xFFF2B8B5,false);
            warn.setGravity(Gravity.CENTER);box.addView(warn,lp(-1,-2,dp(18)));
            TextView cancel=text("Batal",15,ACCENT,true);cancel.setGravity(Gravity.CENTER);cancel.setPadding(dp(36),dp(14),dp(36),dp(14));
            cancel.setOnClickListener(v->{if(onCancel!=null)onCancel.run();});
            LinearLayout.LayoutParams cp=lp(-2,-2,dp(12));cp.gravity=Gravity.CENTER_HORIZONTAL;box.addView(cancel,cp);
            dlg.setContentView(box);
            Window w=dlg.getWindow();
            if(w!=null){
                w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
                w.setLayout((int)(getResources().getDisplayMetrics().widthPixels*0.9f),ViewGroup.LayoutParams.WRAP_CONTENT);
                w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
            dlg.show();
        }
        void update(boolean indet,int pct,String text){
            if(dlg==null||!dlg.isShowing())return;
            bar.setIndet(indet);bar.setFrac(pct/100f);status.setText(text);
        }
        void dismiss(){if(dlg!=null){try{if(dlg.isShowing())dlg.dismiss();}catch(Exception ignored){}dlg=null;}}
    }

    private void goBack(){
        if(currentTab.equals("upscale_result"))showTab("upscale");
        else if(currentTab.equals("compress_result"))showTab("compress");
        else if(!currentTab.equals("home"))showTab("home");
    }

    // ───── Estimasi ukuran hasil kompres ─────
    private long outPixels(){
        int sw=selectedMeta.w,sh=selectedMeta.h;if(sw<=0||sh<=0)return 1920L*1080L;
        int[] heights={0,2160,1440,1080,720,480,360};int res=heights[resolutionSpinner.getSelectedItemPosition()];
        String[] ratios={"original","16:9","9:16","1:1","4:5","4:3","3:4"};String ratio=ratios[ratioSpinner.getSelectedItemPosition()];
        double shortS=Math.min(sw,sh),longS=Math.max(sw,sh);
        if(res>0){double ar=longS/shortS;shortS=res;longS=Math.round(res*ar);if(Math.abs(ar-16.0/9)/(16.0/9)<=0.02)longS=Math.round(res*16.0/9);}
        if(!"original".equals(ratio)){String[] p=ratio.split(":");double a=Double.parseDouble(p[0]),b=Double.parseDouble(p[1]);longS=Math.round(shortS*Math.max(a,b)/Math.min(a,b));}
        return (long)(shortS*longS);
    }

    private void updateEstimate(){
        if(estCard==null)return;
        if(selectedMeta==null||selectedMeta.size<=0||selectedMeta.durationMs<=0||codecSpinner==null||bitrateSpinner==null||resolutionSpinner==null||ratioSpinner==null){estCard.setVisibility(View.GONE);return;}
        estCard.setVisibility(View.VISIBLE);
        int mode=1;boolean hevc=codecSpinner.getSelectedItemPosition()==1;
        double sec=selectedMeta.durationMs/1000.0;long est;String note;
        if(mode==1){
            long vbps=(bitrateSpinner.getSelectedItemPosition()+2)*1000000L;
            est=(long)((vbps+192000L)*sec/8.0);note="Perkiraan dari bitrate target ditambah audio 192 kbps. Ukuran akhir bisa berbeda beberapa persen.";
        }else{
            float fps=selectedMeta.fps>0?selectedMeta.fps:30f;
            double vb=outPixels()*fps*(hevc?0.07:0.12)*(selectedHdr!=0?1.2:1.0);
            if(selectedMeta.bitrate>0)vb=Math.min(vb,(double)Math.max(selectedMeta.bitrate-192000L,500000L));
            est=(long)((vb+192000.0)*sec/8.0);note="Mode kualitas tinggi: ukuran mengikuti detail video, jadi ini perkiraan kasar.";
        }
        est=Math.max(est,1L);
        int pct=(int)Math.round((1.0-(double)est/selectedMeta.size)*100.0);
        estOrig.setText(formatBytes(selectedMeta.size));estNew.setText("≈ "+formatBytes(est));
        estPct.setText(pct>=0?"−"+pct+"%":"+"+(-pct)+"%");estPct.setTextColor(pct>=0?ACCENT:0xFFFFB45C);
        estBar.setFrac((float)Math.min(1.0,(double)est/selectedMeta.size));estNote.setText(note);
    }

    // ───── Halaman hasil: tombol Simpan / Home / Kembali ─────
    private LinearLayout addResultActions(String backTab,String saveLabel,int saveIcon,boolean saved,final Runnable onSave){
        LinearLayout save=pill(saved?"Tersimpan di Galeri":saveLabel,saved?R.drawable.ic_check:saveIcon,true);
        add(save,0,dp(22));setPillEnabled(save,!saved);save.setOnClickListener(v->onSave.run());
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout home=pill("Home",R.drawable.ic_home,false),back=pill("Kembali",R.drawable.ic_chevron,false);
        View bi=back.getChildAt(0);if(bi instanceof ImageView)bi.setRotation(180f);
        LinearLayout.LayoutParams p1=new LinearLayout.LayoutParams(0,-2,1),p2=new LinearLayout.LayoutParams(0,-2,1);p1.rightMargin=dp(5);p2.leftMargin=dp(5);
        row.addView(home,p1);row.addView(back,p2);
        final String bt=backTab;home.setOnClickListener(v->showTab("home"));back.setOnClickListener(v->showTab(bt));
        add(row,0,dp(10));
        return save;
    }

    private void showCompareFullscreen(Bitmap before,Bitmap after){
        if(before==null||after==null)return;
        final android.app.Dialog d=new android.app.Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xFF000000);
        CompareView cv=new CompareView(this);cv.set(before,after);root.addView(cv,new FrameLayout.LayoutParams(-1,-1));
        TextView close=text("Tutup",14,WHITE,true);close.setBackground(rounded(ACCENT,22));close.setPadding(dp(22),dp(11),dp(22),dp(11));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);cp.bottomMargin=dp(32);root.addView(close,cp);
        close.setOnClickListener(v->d.dismiss());d.setContentView(root);d.show();
    }

    private Bitmap frameAt(Uri uri,File file,long tUs){
        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
        try{
            if(uri!=null)r.setDataSource(this,uri);else r.setDataSource(file.getAbsolutePath());
            Bitmap b=r.getFrameAtTime(tUs,android.media.MediaMetadataRetriever.OPTION_CLOSEST);
            if(b==null)b=r.getFrameAtTime(tUs,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if(b!=null&&(b.getWidth()>4096||b.getHeight()>4096)){float f=4096f/Math.max(b.getWidth(),b.getHeight());b=Bitmap.createScaledBitmap(b,Math.round(b.getWidth()*f),Math.round(b.getHeight()*f),true);}
            return b;
        }catch(Throwable e){android.util.Log.w("JarTools","frameAt gagal: "+e);return null;}
        finally{try{r.release();}catch(Throwable ignored){}}
    }

    private void compressResult(){
        add(space(10));add(text("Hasil Kompresi",28,WHITE,true),0,0);
        add(text(compSrcName+" · hasil siap diperiksa dan disimpan",13,MUTED,false),0,dp(6));
        final VideoMeta a=compSrcMeta,b=compOutMeta;
        if(compResult==null||!compResult.isFile()||a==null||b==null){
            add(text("Hasil tidak ditemukan. Kembali lalu ulangi kompresi.",13,0xFFFFB45C,false),0,dp(18));
            compSaveBtn=addResultActions("compress","Simpan ke Galeri",R.drawable.ic_download,true,()->{});return;
        }
        // ringkasan ukuran
        MaterialCardView sc=panel(SURFACE,STROKE,18);LinearLayout sb=column();sb.setPadding(dp(18),dp(16),dp(18),dp(16));
        sb.addView(text("UKURAN FILE",10,MUTED,true));
        LinearLayout sr=new LinearLayout(this);sr.setGravity(Gravity.CENTER_VERTICAL);
        sr.addView(text(formatBytes(a.size),15,MUTED,false));
        TextView arr=text("→",16,MUTED,false);arr.setPadding(dp(10),0,dp(10),0);sr.addView(arr);
        sr.addView(text(formatBytes(b.size),26,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        int pct=a.size>0?(int)Math.round((1.0-(double)b.size/a.size)*100.0):0;
        sr.addView(text(pct>=0?"−"+pct+"%":"+"+(-pct)+"%",16,pct>=0?ACCENT:0xFFFFB45C,true));
        sb.addView(sr,lp(-1,-2,dp(8)));
        GapBar sbar=new GapBar(this);sbar.setFrac(a.size>0?(float)Math.min(1.0,(double)b.size/a.size):1f);sb.addView(sbar,lp(-1,dp(8),dp(12)));
        sc.addView(sb);add(sc,0,dp(18));
        // metadata sebelum & sesudah
        add(section("SEBELUM & SESUDAH"),0,dp(22));
        MaterialCardView c=panel(SURFACE,STROKE,22);LinearLayout box=column();box.setPadding(dp(16),dp(14),dp(16),dp(14));
        LinearLayout head=new LinearLayout(this);
        head.addView(text("",11,MUTED,true),new LinearLayout.LayoutParams(0,-2,1f));
        head.addView(text("SEBELUM",11,MUTED,true),new LinearLayout.LayoutParams(0,-2,1.3f));
        head.addView(text("SESUDAH",11,PINK,true),new LinearLayout.LayoutParams(0,-2,1.3f));
        box.addView(head);
        compareRow(box,"Ukuran",formatBytes(a.size),formatBytes(b.size));
        compareRow(box,"Resolusi",fmtRes(a.w,a.h),fmtRes(b.w,b.h));
        compareRow(box,"Bitrate",fmtBitrate(a.bitrate),fmtBitrate(b.bitrate));
        compareRow(box,"FPS",fmtFps(a.fps),fmtFps(b.fps));
        compareRow(box,"Codec",a.codec,b.codec);
        compareRow(box,"Rasio",ratioLabel(a.w,a.h),ratioLabel(b.w,b.h));
        compareRow(box,"Durasi",fmtDur(a.durationMs),fmtDur(b.durationMs));
        c.addView(box);add(c,0,dp(10));
        LinearLayout play=pill("Putar Hasil",R.drawable.ic_play,false);add(play,0,dp(16));play.setOnClickListener(v->playCompressed());
        compSaveBtn=addResultActions("compress","Simpan ke Galeri",R.drawable.ic_download,compSaved,()->saveCompressResult());
        add(space(8));
    }

    private void playCompressed(){
        if(compResult==null||!compResult.isFile())return;
        final android.app.Dialog d=new android.app.Dialog(this,android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(0xFF000000);
        final VideoView vv=new VideoView(this);root.addView(vv,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        MediaController mc=new MediaController(this);mc.setAnchorView(vv);vv.setMediaController(mc);
        vv.setVideoPath(compResult.getAbsolutePath());vv.setOnPreparedListener(mp->vv.start());
        TextView close=text("Tutup",14,WHITE,true);close.setBackground(rounded(ACCENT,22));close.setPadding(dp(22),dp(11),dp(22),dp(11));
        FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.END);cp.setMargins(0,dp(24),dp(20),0);root.addView(close,cp);
        close.setOnClickListener(v->d.dismiss());
        d.setOnDismissListener(x->{try{vv.stopPlayback();}catch(Exception ignored){}});
        d.setContentView(root);d.show();
    }

    private void saveCompressResult(){
        if(compResult==null||!compResult.isFile()){toast("Belum ada hasil untuk disimpan.");return;}
        if(compSaving||compSaved)return;
        final File res=compResult;final VideoMeta a=compSrcMeta,b=compOutMeta;final String nm=compSrcName;
        compSaving=true;setPillEnabled(compSaveBtn,false);setPillText(compSaveBtn,"Menyimpan…");
        worker.execute(()->{
            try{
                saveVideoToGallery(res,outName("Video","mp4"),"Movies/JarTools");
                runOnUiThread(()->{
                    compSaving=false;compSaved=true;setPillText(compSaveBtn,"Tersimpan di Galeri");setPillEnabled(compSaveBtn,false);
                    addHistory("compress","Kompres: "+nm,formatBytes(a.size)+" → "+formatBytes(b.size));showBanner("Selesai – Tersimpan di Galeri");
                });
            }catch(Exception e){String m=safeMessage(e);runOnUiThread(()->{compSaving=false;setPillEnabled(compSaveBtn,true);setPillText(compSaveBtn,"Simpan ke Galeri");toast("Gagal menyimpan: "+m);});}
        });
    }

    private void upscaleResult(){
        add(space(10));add(text(upMode==0?"Hasil Upscale":"Hasil Restorasi",28,WHITE,true),0,0);
        if(upResult==null||upAfterBmp==null||upBeforeBmp==null)add(text("Hasil tidak ditemukan. Kembali lalu ulangi proses.",13,0xFFFFB45C,false),0,dp(18));
        upCompareHolder=column();add(upCompareHolder,0,dp(4));renderUpCompare();
        upSaveBtn=addResultActions("upscale","Simpan ke Galeri",R.drawable.ic_download,upSaved,()->saveUpscaleResult());
        add(space(8));
    }

    private String stampNow(){return new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date());}
    private String outName(String kind,String ext){return "JarTools_"+kind+"_"+stampNow()+"."+ext;}

    private void guideCard(String title,int icon,String[] items){
        MaterialCardView c=panel(SURFACE,STROKE,22);LinearLayout b=column();b.setPadding(dp(16),dp(16),dp(16),dp(16));
        LinearLayout h=new LinearLayout(this);h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(iconTile(icon,ACCENT,TILE,40),new LinearLayout.LayoutParams(dp(40),dp(40)));
        TextView t=text(title,16,WHITE,true);t.setPadding(dp(12),0,0,0);h.addView(t);
        b.addView(h);
        for(String it:items){
            LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);
            TextView dot=text("•",13,ACCENT,true);dot.setPadding(dp(4),0,dp(8),0);r.addView(dot,new LinearLayout.LayoutParams(-2,-2));
            boolean strong=it.startsWith("KHUSUS");
            TextView tx=text(it,13,strong?ACCENT:WHITE,strong);tx.setLineSpacing(dp(2),1f);r.addView(tx,new LinearLayout.LayoutParams(0,-2,1));
            b.addView(r,lp(-1,-2,dp(8)));
        }
        c.addView(b);add(c,0,dp(10));
    }

    // ───────────────────────── Bantuan & Panduan (ketuk untuk buka/tutup) ─────────────────────────
    private void helpPanel(){
        add(space(24));add(section("BANTUAN & PANDUAN"));
        MaterialCardView c=panel(0x00000000,STROKE,16);LinearLayout b=column();b.setPadding(dp(16),dp(16),dp(16),dp(6));
        LinearLayout h=new LinearLayout(this);h.setGravity(Gravity.CENTER_VERTICAL);
        ImageView hi=new ImageView(this);hi.setImageResource(R.drawable.ic_help);hi.setColorFilter(ACCENT);h.addView(hi,new LinearLayout.LayoutParams(dp(24),dp(24)));
        TextView ht=text("Ketuk fitur untuk membuka atau menutup panduannya",13,MUTED,false);ht.setPadding(dp(12),0,0,0);h.addView(ht,new LinearLayout.LayoutParams(0,-2,1));
        b.addView(h);
        helpItem(b,"Fitur Kompres Video",R.drawable.ic_archive,new String[]{
            "Pilih fitur Kompres Video, lalu klik ikon +",
            "Pilih video yang akan dikompres",
            "Untuk mengecilkan ukuran, pilih bitrate di bawah bitrate asli (input)",
            "Agar kualitas tetap bagus (HD), jangan terlalu jauh di bawah bitrate asli",
            "Tips video TikTok: rekomendasi bitrate 10–16 Mbps",
            "Kecepatan tergantung pada perangkat yang kamu gunakan"});
        helpItem(b,"Fitur Media Downloader",R.drawable.ic_download,new String[]{
            "Salin link lalu tempel",
            "Cara cepat: di TikTok atau YouTube tekan Bagikan lalu pilih Jar Tools. Panel kecil muncul untuk unduh video atau musik di latar belakang (foto slide dan Instagram dibuka di aplikasi)",
            "Platform yang didukung: TikTok, Instagram, YouTube, dan situs lain yang didukung yt-dlp (mis. SoundCloud, Facebook, X, Pinterest)",
            "Klik Analisis, sistem akan menganalisis lalu menampilkan media dan metadata",
            "Klik UNDUH VIDEO MP4 untuk mengunduh video",
            "Klik UNDUH MUSIK MP3 untuk mengunduh musik",
            "Kecepatan tergantung pada internet dan perangkat yang digunakan",
            "KHUSUS INSTAGRAM: harus login dulu di Pengaturan",
            "Untuk foto slide, tinggal pilih foto mana yang akan disimpan"});
        helpItem(b,"Fitur Upscale Foto",R.drawable.ic_cpu,new String[]{
            "Fitur ini hanya untuk foto",
            "Klik pilih foto yang akan di-upscale",
            "Pilih model AI dan mode skala",
            "Kecepatan tergantung pada perangkat yang kamu gunakan, karena proses berjalan lokal di perangkat"});
        c.addView(b);add(c,0,dp(10));
    }

    private void helpItem(LinearLayout parent,String title,int icon,String[] items){
        final LinearLayout item=column();item.setBackground(framed(0x00000000,16,STROKE));
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);head.setPadding(dp(12),dp(12),dp(14),dp(12));
        head.addView(iconTile(icon,ACCENT,TILE,44),new LinearLayout.LayoutParams(dp(44),dp(44)));
        TextView t=text(title,15,WHITE,true);t.setPadding(dp(12),0,dp(8),0);head.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        final ImageView arrow=new ImageView(this);arrow.setImageResource(R.drawable.ic_chevron);arrow.setColorFilter(CHEV);head.addView(arrow,new LinearLayout.LayoutParams(dp(20),dp(20)));
        item.addView(head);
        final LinearLayout body=column();body.setPadding(dp(16),0,dp(16),dp(12));body.setVisibility(View.GONE);
        for(String it:items){
            LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);
            TextView dot=text("•",13,ACCENT,true);dot.setPadding(dp(4),0,dp(8),0);r.addView(dot,new LinearLayout.LayoutParams(-2,-2));
            boolean strong=it.startsWith("KHUSUS");
            TextView tx=text(it,13,strong?ACCENT:WHITE,strong);tx.setLineSpacing(dp(2),1f);r.addView(tx,new LinearLayout.LayoutParams(0,-2,1));
            body.addView(r,lp(-1,-2,dp(8)));
        }
        item.addView(body);
        head.setOnClickListener(v->{
            boolean open=body.getVisibility()==View.VISIBLE;
            body.setVisibility(open?View.GONE:View.VISIBLE);
            arrow.animate().rotation(open?0f:90f).setDuration(160).start();
            item.setBackground(framed(0x00000000,16,open?STROKE:ACCENT));
        });
        parent.addView(item,lp(-1,-2,dp(10)));
    }

    // Dibuka dari panel Bagikan (foto slide / Instagram): isi link lalu analisis otomatis.
    private void handleShareIntent(Intent it){
        if(it==null||!it.getBooleanExtra("jt_auto",false))return;
        final String link=it.getStringExtra("jt_link");
        it.removeExtra("jt_auto");it.removeExtra("jt_link");
        if(link==null||link.isEmpty())return;
        tikUrlText=link;
        if(currentTab.equals("tiktok")&&tiktokUrl!=null)tiktokUrl.setText(link);else renderTab("tiktok");
        handler.postDelayed(()->{if(!tikAnalyzing)analyzeTikTok();},300);
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);handleShareIntent(intent);}

    private void testGalleryDl(final LinearLayout btn){
        setPillEnabled(btn,false);setPillText(btn,"Menguji…");
        worker.execute(()->{
            String msg;
            try{String out=GalleryDl.run(getApplicationContext(),java.util.Arrays.asList("--version"),25);msg="gallery-dl "+out.trim()+" siap digunakan.";}
            catch(Throwable e){msg="gallery-dl belum bisa dijalankan: "+safeMessage(e instanceof Exception?(Exception)e:new Exception(e));}
            final String fm=msg;
            runOnUiThread(()->{setPillEnabled(btn,true);setPillText(btn,"Uji gallery-dl");toast(fm);});
        });
    }

    private void toolCard(String title,String desc,int icon,int tint,int tileBg,Runnable click){
        MaterialCardView c=panel(SURFACE,STROKE,22);
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(16),dp(16),dp(16),dp(16));
        r.addView(iconTile(icon,tint,tileBg,48),new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout t=column();t.setPadding(dp(16),0,dp(8),0);t.addView(text(title,16,WHITE,true));t.addView(text(desc,13,MUTED,false),lp(-1,-2,dp(4)));
        r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        ImageView ch=new ImageView(this);ch.setImageResource(R.drawable.ic_chevron);ch.setColorFilter(CHEV);r.addView(ch,new LinearLayout.LayoutParams(dp(20),dp(20)));
        c.addView(r);c.setClickable(true);c.setOnClickListener(v->click.run());add(c,0,dp(12));
    }

    private void engineRow(LinearLayout parent,String title,String status,boolean ready){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(8),0,dp(8));
        View dot=new View(this);GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(ready?OK:0xFFFFB45C);dot.setBackground(d);
        r.addView(dot,new LinearLayout.LayoutParams(dp(10),dp(10)));
        TextView t=text(title,15,WHITE,true);t.setPadding(dp(12),0,0,0);r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        r.addView(text(status,13,ready?OK:0xFFFFB45C,true));parent.addView(r);
    }

    // ───────────────────────── History ─────────────────────────
    private String clean(String s){return s==null?"":s.replace('\n',' ').replace('\t',' ');}
    private void addHistory(String kind,String title,String detail){
        SharedPreferences p=getSharedPreferences(PREF,MODE_PRIVATE);String old=p.getString("history","");
        StringBuilder sb=new StringBuilder(kind+"\t"+System.currentTimeMillis()+"\t"+clean(title)+"\t"+clean(detail));
        String[] lines=old.isEmpty()?new String[0]:old.split("\n");
        for(int i=0;i<Math.min(lines.length,29);i++)sb.append('\n').append(lines[i]);
        p.edit().putString("history",sb.toString()).apply();
    }
    private List<String[]> loadHistory(){
        List<String[]> out=new ArrayList<>();String raw=getSharedPreferences(PREF,MODE_PRIVATE).getString("history","");
        if(raw.isEmpty())return out;
        for(String line:raw.split("\n")){String[] f=line.split("\t",4);if(f.length==4)out.add(f);}
        return out;
    }

    // ───────────────────────── Kompres Video ─────────────────────────
    private void compress(){
        add(space(10));add(text("Kompres Video",28,WHITE,true),0,0);
        add(text("Pilih video, atur output, lalu proses langsung di perangkat.",14,MUTED,false),0,dp(6));
        if(selectedVideo==null||selectedMeta==null){
            MaterialCardView e=panel(SURFACE,STROKE,22);LinearLayout b=column();b.setGravity(Gravity.CENTER_HORIZONTAL);b.setPadding(dp(24),dp(40),dp(24),dp(40));
            b.addView(iconTile(R.drawable.ic_archive,PINK,TILE,72),new LinearLayout.LayoutParams(dp(72),dp(72)));
            TextView t=text("Belum ada video dipilih",17,WHITE,true);t.setGravity(Gravity.CENTER);b.addView(t,lp(-2,-2,dp(18)));
            TextView d=text("Ketuk tombol + di kanan bawah untuk memilih video dari perangkat.",13,MUTED,false);d.setGravity(Gravity.CENTER);b.addView(d,lp(-2,-2,dp(6)));
            e.addView(b);add(e,0,dp(18));
            if(!ffmpegReady)add(text("FFmpeg belum siap: "+ffmpegError,12,MUTED,false),0,dp(14));
            return;
        }
        MaterialCardView pc=panel(SURFACE,STROKE,22);LinearLayout pb=column();
        FrameLayout stage=new FrameLayout(this);stage.setBackgroundColor(0xFF000000);
        final ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);if(previewBitmap!=null)thumb.setImageBitmap(previewBitmap);
        stage.addView(thumb,new FrameLayout.LayoutParams(-1,-1));
        final VideoView vv=new VideoView(this);vv.setVisibility(View.GONE);stage.addView(vv,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        final FrameLayout playBtn=new FrameLayout(this);GradientDrawable pd=new GradientDrawable();pd.setShape(GradientDrawable.OVAL);pd.setColor(0xB3000000);playBtn.setBackground(pd);
        ImageView pi=new ImageView(this);pi.setImageResource(R.drawable.ic_play);pi.setColorFilter(WHITE);playBtn.addView(pi,new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.CENTER));
        stage.addView(playBtn,new FrameLayout.LayoutParams(dp(60),dp(60),Gravity.CENTER));
        stage.setOnClickListener(v->{
            if(vv.getVisibility()==View.VISIBLE&&vv.isPlaying()){vv.pause();playBtn.setVisibility(View.VISIBLE);return;}
            if(vv.getVisibility()!=View.VISIBLE){
                vv.setVisibility(View.VISIBLE);vv.setVideoURI(selectedVideo);
                vv.setOnCompletionListener(mp->{vv.setVisibility(View.GONE);thumb.setVisibility(View.VISIBLE);playBtn.setVisibility(View.VISIBLE);});
            }
            thumb.setVisibility(View.GONE);playBtn.setVisibility(View.GONE);vv.start();
        });
        LinearLayout info=column();info.setPadding(dp(16),dp(12),dp(16),dp(14));
        TextView nm=text(selectedName,15,WHITE,true);nm.setSingleLine(true);nm.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);info.addView(nm);
        info.addView(text("Durasi "+fmtDur(selectedMeta.durationMs),12,MUTED,false),lp(-1,-2,dp(2)));
        pb.addView(stage,lp(-1,dp(210),0));pb.addView(info);pc.addView(pb);add(pc,0,dp(18));

        VideoMeta m=selectedMeta;
        add(section("METADATA VIDEO"),0,dp(24));
        add(metaGrid(new String[][]{{"UKURAN FILE",formatBytes(m.size)},{"RESOLUSI",fmtRes(m.w,m.h)},{"BITRATE",fmtBitrate(m.bitrate)},{"FPS",fmtFps(m.fps)},{"CODEC",m.codec+(selectedHdr==7?" · HLG":selectedHdr==6?" · HDR10":"")},{"RASIO ASPEK",ratioLabel(m.w,m.h)}},2),0,dp(10));

        add(section("OUTPUT SETTING"),0,dp(24));
        codecSpinner=spinner(new String[]{"H.264 (AVC) · kompatibel","H.265 (HEVC) · ukuran lebih kecil"});
        resolutionSpinner=spinner(new String[]{"Original","2160p · 4K","1440p · 2K","1080p · Full HD","720p · HD","480p · SD","360p"});
        ratioSpinner=spinner(new String[]{"Original · pertahankan rasio","16:9","9:16","1:1","4:5","4:3","3:4"});
        String[] rates=new String[34];for(int i=0;i<34;i++)rates[i]=(i+2)+" Mbps";bitrateSpinner=spinner(rates);
        fieldTo(content,"VIDEO CODEC",codecSpinner);fieldTo(content,"OUTPUT RESOLUTION",resolutionSpinner);fieldTo(content,"ASPECT RATIO",ratioSpinner);fieldTo(content,"BITRATE (TARGET)",bitrateSpinner);
        applySavedCompressorSettings();
        add(text("Audio AAC 192 kbps · MP4 · proses berjalan lokal di perangkat.",12,MUTED,false),0,dp(10));
        recView=text("",12,MUTED,false);recView.setPadding(dp(14),dp(12),dp(14),dp(12));recView.setBackground(rounded(SURFACE,14));
        recView.setOnClickListener(v->{if(recommendedMbps>=2){bitrateSpinner.setSelection(recommendedMbps-2);updateRecommendation();}});
        add(recView,0,dp(10));
        estCard=panel(SURFACE,STROKE,18);LinearLayout eb=column();eb.setPadding(dp(18),dp(16),dp(18),dp(16));
        eb.addView(text("PERKIRAAN UKURAN HASIL",10,MUTED,true));
        LinearLayout er=new LinearLayout(this);er.setGravity(Gravity.CENTER_VERTICAL);
        estOrig=text("",15,MUTED,false);er.addView(estOrig);
        TextView ear=text("→",16,MUTED,false);ear.setPadding(dp(10),0,dp(10),0);er.addView(ear);
        estNew=text("",26,WHITE,true);er.addView(estNew,new LinearLayout.LayoutParams(0,-2,1));
        estPct=text("",16,ACCENT,true);er.addView(estPct);
        eb.addView(er,lp(-1,-2,dp(8)));
        estBar=new GapBar(this);eb.addView(estBar,lp(-1,dp(8),dp(12)));
        estNote=text("",11,MUTED,false);eb.addView(estNote,lp(-1,-2,dp(8)));
        estCard.addView(eb);add(estCard,0,dp(10));
        AdapterView.OnItemSelectedListener recL=new AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){updateRecommendation();}
            @Override public void onNothingSelected(AdapterView<?> parent){}
        };
        codecSpinner.setOnItemSelectedListener(recL);resolutionSpinner.setOnItemSelectedListener(recL);bitrateSpinner.setOnItemSelectedListener(recL);
        updateRecommendation();

        runButton=pill("Kompres Video",R.drawable.ic_archive,true);add(runButton,0,dp(20));runButton.setOnClickListener(v->startCompression());
        add(section("SEBELUM & SESUDAH"),0,dp(24));
        compareHolder=column();add(compareHolder,0,dp(10));
        refreshCompare();updateCompressUi();
    }

    private int resClass(int shortSide){return shortSide>=2000?2160:shortSide>=1300?1440:shortSide>=1000?1080:shortSide>=700?720:shortSide>=450?480:360;}

    private void updateRecommendation(){
        if(recView==null||selectedMeta==null||codecSpinner==null||resolutionSpinner==null||bitrateSpinner==null)return;
        updateEstimate();
        boolean hevc=codecSpinner.getSelectedItemPosition()==1;
        int[] heights={0,2160,1440,1080,720,480,360};int res=heights[resolutionSpinner.getSelectedItemPosition()];
        int cls=res>0?res:resClass(Math.min(selectedMeta.w,selectedMeta.h));
        double base=cls>=2160?40:cls>=1440?22:cls>=1080?10:cls>=720?6:cls>=480?3.5:2;
        float fps=selectedMeta.fps>0?selectedMeta.fps:30f;
        double ff=fps>=100?2.0:fps>=48?1.5:fps>=28?1.0:0.9;
        double rec=base*ff*(hevc?0.6:1.0)*(selectedHdr!=0?1.25:1.0);
        long srcMbps=selectedMeta.bitrate>0?Math.round(selectedMeta.bitrate/1000000.0):0;
        if(srcMbps>0)rec=Math.max(rec,srcMbps*0.5);
        int r=(int)Math.round(rec);if(srcMbps>0&&r>srcMbps)r=(int)srcMbps;r=Math.max(2,Math.min(35,r));
        recommendedMbps=r;
        int mode=1;
        bitrateSpinner.setEnabled(mode==1);bitrateSpinner.setAlpha(mode==1?1f:.45f);
        if(mode==0){
            recView.setText("Mode kualitas tinggi: bitrate hasil otomatis mengikuti detail video dan tidak melebihi sumber"+(srcMbps>0?" (±"+srcMbps+" Mbps)":"")+".\nPilihan bitrate hanya dipakai di mode Bitrate target (rekomendasi: "+r+" Mbps).");
            recView.setTextColor(MUTED);return;
        }
        int cur=bitrateSpinner.getSelectedItemPosition()+2;
        String d="Rekomendasi HD: "+r+" Mbps ("+(hevc?"H.265":"H.264")+" · "+cls+"p · "+Math.round(fps)+" fps"+(selectedHdr!=0?" · HDR":"")+")";
        boolean low=cur<r;
        if(low)d+="\nBitrate "+cur+" Mbps di bawah rekomendasi, detail bisa berkurang. Ketuk di sini untuk memakai "+r+" Mbps.";
        else if(srcMbps>0&&cur>srcMbps)d+="\nBitrate melebihi sumber ("+srcMbps+" Mbps), tidak menambah kualitas.";
        else d+="  ✓ sesuai";
        recView.setText(d);recView.setTextColor(low?0xFFFFB45C:MUTED);
    }

    private void applySavedCompressorSettings(){
        SharedPreferences p=getSharedPreferences(PREF,MODE_PRIVATE);
        if(codecSpinner!=null)codecSpinner.setSelection(p.getInt("codec",0));
        if(resolutionSpinner!=null)resolutionSpinner.setSelection(p.getInt("resolution",0));
        if(ratioSpinner!=null)ratioSpinner.setSelection(p.getInt("ratio",0));
        if(bitrateSpinner!=null)bitrateSpinner.setSelection(Math.max(0,Math.min(33,p.getInt("bitrate",12)-2)));
    }

    private void updateCompressUi(){
        if(exporting){compDialog.show("Memproses video…",()->cancelCompression());compDialog.update(compressIndeterminate,compressPct,compressIndeterminate?compressStatus:"Mengompres… ("+compressPct+"%)");}
        else compDialog.dismiss();
        if(runButton==null||!currentTab.equals("compress"))return;
        setPillEnabled(runButton,!exporting);
        setPillText(runButton,exporting?(compressIndeterminate?"Menyiapkan…":"Memproses "+compressPct+"%"):"Kompres Video");
    }

    private void refreshCompare(){
        if(compareHolder==null||selectedMeta==null)return;
        compareHolder.removeAllViews();
        VideoMeta a=selectedMeta,b=outputMeta;
        MaterialCardView c=panel(SURFACE,STROKE,22);LinearLayout box=column();box.setPadding(dp(16),dp(14),dp(16),dp(14));
        LinearLayout head=new LinearLayout(this);
        head.addView(text("",11,MUTED,true),new LinearLayout.LayoutParams(0,-2,1f));
        head.addView(text("SEBELUM",11,MUTED,true),new LinearLayout.LayoutParams(0,-2,1.3f));
        head.addView(text("SESUDAH",11,PINK,true),new LinearLayout.LayoutParams(0,-2,1.3f));
        box.addView(head);
        compareRow(box,"Ukuran",formatBytes(a.size),b==null?"—":formatBytes(b.size));
        compareRow(box,"Resolusi",fmtRes(a.w,a.h),b==null?"—":fmtRes(b.w,b.h));
        compareRow(box,"Bitrate",fmtBitrate(a.bitrate),b==null?"—":fmtBitrate(b.bitrate));
        compareRow(box,"FPS",fmtFps(a.fps),b==null?"—":fmtFps(b.fps));
        compareRow(box,"Codec",a.codec,b==null?"—":b.codec);
        compareRow(box,"Rasio",ratioLabel(a.w,a.h),b==null?"—":ratioLabel(b.w,b.h));
        compareRow(box,"Durasi",fmtDur(a.durationMs),b==null?"—":fmtDur(b.durationMs));
        if(b!=null&&a.size>0&&b.size>0){
            long diff=a.size-b.size;int pct=(int)Math.round(Math.abs(diff)*100.0/a.size);
            TextView s=text(diff>=0?"Hemat "+pct+"% · "+formatBytes(a.size)+" → "+formatBytes(b.size):"Ukuran naik "+pct+"% · "+formatBytes(a.size)+" → "+formatBytes(b.size),13,diff>=0?OK:0xFFFFB45C,true);
            box.addView(s,lp(-1,-2,dp(14)));
        }
        c.addView(box);compareHolder.addView(c);
    }

    private void compareRow(LinearLayout parent,String label,String before,String after){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(0,dp(9),0,dp(9));
        r.addView(text(label,13,MUTED,false),new LinearLayout.LayoutParams(0,-2,1f));
        r.addView(text(before,13,WHITE,false),new LinearLayout.LayoutParams(0,-2,1.3f));
        r.addView(text(after,13,WHITE,true),new LinearLayout.LayoutParams(0,-2,1.3f));
        parent.addView(r);
    }

    private void loadSelectedVideo(Uri uri){
        if(exporting){toast("Tunggu kompresi selesai.");return;}
        new Thread(()->{
            VideoMeta m=probeMeta(uri,null);long size=0;String name="video";
            Cursor c=null;
            try{c=getContentResolver().query(uri,null,null,null,null);if(c!=null&&c.moveToFirst()){int ix=c.getColumnIndex(OpenableColumns.SIZE),ni=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(ix>=0)size=c.getLong(ix);if(ni>=0)name=c.getString(ni);}}catch(Exception ignored){}finally{if(c!=null)c.close();}
            m.size=size;if(m.bitrate<=0&&m.durationMs>0&&size>0)m.bitrate=size*8000L/m.durationMs;
            Bitmap bmp=null;android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
            try{r.setDataSource(this,uri);bmp=r.getFrameAtTime(m.durationMs>0?Math.min(1000000L,m.durationMs*100L):0L,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC);}catch(Exception ignored2){}finally{try{r.release();}catch(Exception ignored3){}}
            final VideoMeta fm=m;final String fn=name;final Bitmap fb=bmp;final int fh=hdrTransfer(uri);
            runOnUiThread(()->{
                selectedVideo=uri;selectedHdr=fh;selectedMeta=fm;selectedName=fn;previewBitmap=fb;outputMeta=null;compressStatus="";compressPct=0;compressIndeterminate=false;
                renderTab("compress");
            });
        }).start();
    }

    private void startCompression(){
        if(exporting){toast("Kompresi sedang berjalan.");return;}
        if(selectedVideo==null){toast("Pilih video terlebih dahulu.");return;}
        if(!ffmpegReady){toast("FFmpeg belum siap: "+ffmpegError);return;}
        final int mode=1;
        final String codec=codecSpinner.getSelectedItemPosition()==1?"libx265":"libx264";
        final int bitrate=(bitrateSpinner.getSelectedItemPosition()+2)*1000000;
        final int[] heights={0,2160,1440,1080,720,480,360};final int targetHeight=heights[resolutionSpinner.getSelectedItemPosition()];
        final String ratio=new String[]{"original","16:9","9:16","1:1","4:5","4:3","3:4"}[ratioSpinner.getSelectedItemPosition()];
        getSharedPreferences(PREF,MODE_PRIVATE).edit().putInt("codec",codecSpinner.getSelectedItemPosition()).putInt("resolution",resolutionSpinner.getSelectedItemPosition()).putInt("ratio",ratioSpinner.getSelectedItemPosition()).putInt("bitrate",bitrateSpinner.getSelectedItemPosition()+2).apply();
        final Uri srcUri=selectedVideo;final VideoMeta srcMeta=selectedMeta;final String srcName=selectedName;
        exporting=true;outputMeta=null;compressPct=0;compressIndeterminate=true;compressStatus="Menyalin video sumber…";refreshCompare();updateCompressUi();
        worker.execute(()->{
            try{
                ffmpegInput=new File(getCacheDir(),"jartools_input_"+System.currentTimeMillis()+".video");
                try(InputStream in=getContentResolver().openInputStream(srcUri);OutputStream out=new FileOutputStream(ffmpegInput)){if(in==null)throw new IOException("Video sumber tidak bisa dibaca");copy(in,out);}
                ffmpegOutput=new File(getCacheDir(),"jartools_output_"+System.currentTimeMillis()+".mp4");
                File binary=findFfmpegBinary();if(binary==null)throw new IOException("Executable FFmpeg tidak ditemukan di runtime aplikasi");
                ArrayList<String> cmd=new ArrayList<>();cmd.add(binary.getAbsolutePath());cmd.add("-y");cmd.add("-hide_banner");cmd.add("-nostdin");cmd.add("-i");cmd.add(ffmpegInput.getAbsolutePath());
                String filter=buildVideoFilter(targetHeight,ratio,srcMeta.w,srcMeta.h);if(filter!=null){cmd.add("-vf");cmd.add(filter);}
                final int hdrT=hdrTransfer(srcUri);final boolean hevc=codec.equals("libx265");
                cmd.add("-c:v");cmd.add(codec);
                if(hdrT!=0){
                    cmd.add("-pix_fmt");cmd.add("yuv420p10le");
                    cmd.add("-color_primaries");cmd.add("bt2020");cmd.add("-color_trc");cmd.add(hdrT==7?"arib-std-b67":"smpte2084");cmd.add("-colorspace");cmd.add("bt2020nc");cmd.add("-color_range");cmd.add("tv");
                }else{cmd.add("-pix_fmt");cmd.add("yuv420p");}
                if(hevc){
                    cmd.add("-preset");cmd.add("fast");cmd.add("-tag:v");cmd.add("hvc1");cmd.add("-x265-params");cmd.add("repeat-headers=1:sao=0:aq-mode=3:deblock=-1,-1");
                    if(mode==0){cmd.add("-crf");cmd.add("18");}
                }else{
                    cmd.add("-preset");cmd.add("medium");cmd.add("-tune");cmd.add("film");cmd.add("-profile:v");cmd.add(hdrT!=0?"high10":"high");
                    if(mode==0){cmd.add("-crf");cmd.add("16");}
                }
                if(mode==0){
                    long cap=srcMeta.bitrate>0?Math.max(srcMeta.bitrate,4000000L):50000000L;cap=Math.min(cap,80000000L);
                    cmd.add("-maxrate");cmd.add(String.valueOf(cap));cmd.add("-bufsize");cmd.add(String.valueOf(cap*2L));
                }else{
                    cmd.add("-b:v");cmd.add(String.valueOf(bitrate));cmd.add("-maxrate");cmd.add(String.valueOf(bitrate*3L/2));cmd.add("-bufsize");cmd.add(String.valueOf(bitrate*2L));
                }
                if(hdrT!=0&&!hevc)runOnUiThread(()->toast("HDR dengan H.264 memakai 10-bit; sebagian perangkat tidak bisa memutarnya. H.265 lebih disarankan."));cmd.add("-c:a");cmd.add("aac");cmd.add("-b:a");cmd.add("192k");cmd.add("-movflags");cmd.add("+faststart");cmd.add("-progress");cmd.add("pipe:1");cmd.add("-nostats");cmd.add(ffmpegOutput.getAbsolutePath());
                ProcessBuilder pb=new ProcessBuilder(cmd);pb.redirectErrorStream(false);
                applyFfmpegEnv(pb,binary);
                ffmpegProcess=pb.start();
                runOnUiThread(()->{compressStatus="FFmpeg memproses video…";updateCompressUi();});
                final long duration=Math.max(1,srcMeta.durationMs);String line;BufferedReader reader=new BufferedReader(new InputStreamReader(ffmpegProcess.getInputStream()));
                StringBuilder ffmpegErrors=new StringBuilder();
                Thread errThread=new Thread(()->{try(BufferedReader er=new BufferedReader(new InputStreamReader(ffmpegProcess.getErrorStream()))){String el;while((el=er.readLine())!=null){synchronized(ffmpegErrors){if(ffmpegErrors.length()>5000)ffmpegErrors.delete(0,2000);ffmpegErrors.append(el).append('\n');}}}catch(Exception ignored){}});errThread.start();
                while((line=reader.readLine())!=null){if(line.startsWith("out_time_ms=")){try{long micros=Long.parseLong(line.substring(12).trim());int pct=(int)Math.max(0,Math.min(99,(micros/1000L)*100L/duration));runOnUiThread(()->{compressIndeterminate=false;compressPct=pct;compressStatus="Memproses video · hasil sementara "+formatBytes(ffmpegOutput==null?0:ffmpegOutput.length());updateCompressUi();});}catch(Exception ignored){}}}
                int exit=ffmpegProcess.waitFor();errThread.join(1000);
                if(!exporting)throw new InterruptedException("Proses dibatalkan");if(exit!=0||!ffmpegOutput.exists()||ffmpegOutput.length()==0){String detail; synchronized(ffmpegErrors){detail=ffmpegErrors.toString();}if(detail.length()>650)detail=detail.substring(detail.length()-650);android.util.Log.e("JarTools", "FFmpeg exit="+exit+"\n"+detail);throw new IOException("FFmpeg gagal (exit "+exit+"). "+(hdrT!=0&&!hevc?"Encoder H.264 mungkin tidak mendukung 10-bit untuk HDR; coba H.265. ":"")+detail); }
                runOnUiThread(()->{compressIndeterminate=true;compressStatus="Menyiapkan hasil…";updateCompressUi();});
                File keep=new File(getCacheDir(),"compress_result.mp4");keep.delete();
                if(!ffmpegOutput.renameTo(keep))throw new IOException("Gagal menyiapkan berkas hasil");
                final File keepF=keep;
                final VideoMeta outM=probeMeta(null,keepF);outM.size=keepF.length();
                runOnUiThread(()->{
                    exporting=false;compressIndeterminate=false;compressPct=100;compressStatus="Selesai · hasil siap disimpan";outputMeta=outM;
                    compResult=keepF;compSrcMeta=srcMeta;compOutMeta=outM;compSrcName=srcName;compSaved=false;compSaving=false;
                    updateCompressUi();refreshCompare();showTab("compress_result");
                });
            }catch(InterruptedException e){runOnUiThread(()->{exporting=false;compressIndeterminate=false;compressPct=0;compressStatus="Proses dibatalkan.";updateCompressUi();});}
            catch(Exception e){String msg=safeMessage(e);runOnUiThread(()->{exporting=false;compressIndeterminate=false;compressStatus="Gagal: "+msg;updateCompressUi();toast("FFmpeg: "+msg);});}
            finally{if(ffmpegInput!=null)ffmpegInput.delete();if(ffmpegOutput!=null)ffmpegOutput.delete();ffmpegProcess=null;}
        });
    }

    private void cancelCompression(){if(!exporting)return;exporting=false;java.lang.Process p=ffmpegProcess;if(p!=null){p.destroy();handler.postDelayed(()->{if(p.isAlive())p.destroyForcibly();},1200);}compressStatus="Menghentikan proses…";updateCompressUi();}

    // ───────────────────────── TikTok Downloader ─────────────────────────
    private void tiktok(){
        add(space(10));add(text("Media Downloader",28,WHITE,true),0,0);
        add(text("Tempel link dari TikTok, YouTube, atau situs lain. Platform dan jenis media dikenali otomatis.",14,MUTED,false),0,dp(6));
        MaterialCardView card=panel(SURFACE,STROKE,22);LinearLayout box=column();box.setPadding(dp(16),dp(16),dp(16),dp(16));
        box.addView(text("TEMPEL LINK",11,MUTED,true));
        LinearLayout inputRow=new LinearLayout(this);inputRow.setGravity(Gravity.CENTER_VERTICAL);inputRow.setBackground(framed(SURFACE2,14,STROKE));inputRow.setPadding(dp(14),0,dp(6),0);
        tiktokUrl=new EditText(this);tiktokUrl.setSingleLine(true);tiktokUrl.setHint("https://…");tiktokUrl.setHintTextColor(0xFF64748B);tiktokUrl.setTextColor(WHITE);tiktokUrl.setTextSize(14);tiktokUrl.setBackground(null);tiktokUrl.setPadding(0,dp(14),0,dp(14));tiktokUrl.setText(tikUrlText);
        inputRow.addView(tiktokUrl,new LinearLayout.LayoutParams(0,-2,1));
        ImageView pasteBtn=new ImageView(this);pasteBtn.setImageResource(R.drawable.ic_paste);pasteBtn.setColorFilter(PINK);pasteBtn.setPadding(dp(10),dp(10),dp(10),dp(10));pasteBtn.setContentDescription("Tempel");pasteBtn.setOnClickListener(v->pasteLink());
        inputRow.addView(pasteBtn,new LinearLayout.LayoutParams(dp(44),dp(44)));
        box.addView(inputRow,lp(-1,-2,dp(8)));
        tikAnalyzeBtn=pill(tikAnalyzing?"Menganalisis…":"Analisis",R.drawable.ic_search,true);setPillEnabled(tikAnalyzeBtn,!tikAnalyzing);tikAnalyzeBtn.setOnClickListener(v->analyzeTikTok());
        box.addView(tikAnalyzeBtn,lp(-1,-2,dp(12)));
        card.addView(box);add(card,0,dp(18));
        boolean igIn=igLoggedIn();
        MaterialCardView igc=panel(SURFACE,STROKE,18);LinearLayout igr=new LinearLayout(this);igr.setGravity(Gravity.CENTER_VERTICAL);igr.setPadding(dp(14),dp(12),dp(14),dp(12));
        ImageView igi=new ImageView(this);igi.setImageResource(igIn?R.drawable.ic_check:R.drawable.ic_gear);igi.setColorFilter(igIn?OK:ACCENT);igr.addView(igi,new LinearLayout.LayoutParams(dp(20),dp(20)));
        TextView igt=text(igIn?"Instagram terhubung. Link Instagram otomatis memakai sesimu.":"Khusus instagram = Ingin download media dari Instagram? Login terlebih dahulu melalui Pengaturan.",12,MUTED,false);igt.setPadding(dp(12),0,0,0);igr.addView(igt,new LinearLayout.LayoutParams(0,-2,1));
        igc.addView(igr);if(!igIn){igc.setClickable(true);igc.setOnClickListener(v->showTab("settings"));}add(igc,0,dp(12));
        tikHolder=column();add(tikHolder,0,dp(18));renderTik();
        add(text("Unduh hanya konten yang boleh kamu simpan. Video privat atau yang memerlukan login mungkin tidak tersedia.",11,MUTED,false),0,dp(18));
    }

    private boolean isFatalTikError(String m){return m!=null&&(m.startsWith("Link ")||m.startsWith("Instagram")||m.startsWith("Konten ini dibatasi")||m.startsWith("Video bersifat privat")||m.startsWith("Video tidak tersedia"));}

    private String hostOf(String url){try{return new URL(url).getHost().toLowerCase(Locale.US);}catch(Exception e){return "";}}
    private boolean validLink(String url){if(!(url.startsWith("https://")||url.startsWith("http://")))return false;return hostOf(url).contains(".");}
    private String detectPlatform(String url){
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
    private String readAll(InputStream in)throws IOException{
        StringBuilder sb=new StringBuilder();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,"UTF-8"))){char[] buf=new char[8192];int n;while((n=r.read(buf))>0&&sb.length()<6000000)sb.append(buf,0,n);}
        return sb.toString();
    }
    private String keysOf(JSONObject o){StringBuilder b=new StringBuilder();Iterator<String> it=o.keys();int n=0;while(it.hasNext()&&n++<8){if(b.length()>0)b.append(',');b.append(it.next());}return b.toString();}
    private String describeScope(JSONObject root){
        JSONObject sc=root.optJSONObject("__DEFAULT_SCOPE__");if(sc==null)return "kunci: "+keysOf(root);
        JSONObject vd=sc.optJSONObject("webapp.video-detail");String r="scope: "+keysOf(sc);
        if(vd!=null)r+=" | detail status="+vd.opt("statusCode")+" "+vd.optString("statusMsg","");
        return r;
    }
    private int selectedCount(){if(tikInfo==null)return 0;if(tikSel==null)return tikInfo.photos.size();int n=0;for(boolean b:tikSel)if(b)n++;return n;}

    private Bitmap downloadThumb(String u,int target){
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(12000);c.setRequestProperty("User-Agent",TIK_UA);c.setRequestProperty("Referer",refererFor(u));
            try(InputStream in=c.getInputStream()){
                Bitmap b=BitmapFactory.decodeStream(in);if(b==null)return null;
                int w=b.getWidth(),h=b.getHeight(),sz=Math.min(w,h);
                Bitmap sq=Bitmap.createBitmap(b,(w-sz)/2,(h-sz)/2,sz,sz);
                return Bitmap.createScaledBitmap(sq,target,target,true);
            }
        }catch(Throwable e){return null;}
    }

    private View detectChip(TikInfo t){
        LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setPadding(dp(14),dp(10),dp(14),dp(10));r.setBackground(rounded(SURFACE,14));
        View dot=new View(this);GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(PINK);dot.setBackground(d);r.addView(dot,new LinearLayout.LayoutParams(dp(8),dp(8)));
        TextView a=text("Terdeteksi",12,MUTED,false);a.setPadding(dp(8),0,dp(8),0);r.addView(a);
        String k=t.kind.isEmpty()?"Media":t.kind;if(t.isPhoto&&!t.partial)k=k+" · "+t.photos.size()+(t.anyVid()?" item":" foto");
        r.addView(text(t.platform+" · "+k,13,WHITE,true));
        LinearLayout.LayoutParams p=lp(-1,-2,0);p.bottomMargin=dp(12);r.setLayoutParams(p);return r;
    }

    private void applyBadge(FrameLayout badge,boolean on){
        GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);
        if(on){d.setColor(PINK);}else{d.setColor(0x99000000);d.setStroke(dp(2),WHITE);}
        badge.setBackground(d);
        View ck=badge.getChildAt(0);if(ck!=null)ck.setVisibility(on?View.VISIBLE:View.INVISIBLE);
    }

    private View buildPhotoGrid(TikInfo t){
        LinearLayout box=column();
        LinearLayout head=new LinearLayout(this);head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(section(t.anyVid()?"PILIH MEDIA":"PILIH FOTO"),new LinearLayout.LayoutParams(0,-2,1));
        TextView all=text("Semua",12,PINK,true);all.setPadding(dp(10),dp(6),dp(10),dp(6));
        TextView none=text("Kosongkan",12,PINK,true);none.setPadding(dp(10),dp(6),0,dp(6));
        head.addView(all);head.addView(none);box.addView(head);
        final int n=t.photos.size();
        if(tikSel==null||tikSel.length!=n){tikSel=new boolean[n];Arrays.fill(tikSel,true);}
        tikBadges=new FrameLayout[n];tikCellImgs=new View[n];
        final int cols=3,gap=dp(6);int cell=(getResources().getDisplayMetrics().widthPixels-dp(40)-gap*(cols-1))/cols;
        LinearLayout row=null;
        for(int i=0;i<n;i++){
            if(i%cols==0){row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);box.addView(row,lp(-1,-2,i==0?dp(4):gap));}
            final int idx=i;
            FrameLayout f=new FrameLayout(this);f.setBackground(rounded(SURFACE,12));
            ImageView iv=new ImageView(this);iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if(i<tikThumbs.size()&&tikThumbs.get(i)!=null)iv.setImageBitmap(tikThumbs.get(i));
            iv.setOutlineProvider(new ViewOutlineProvider(){@Override public void getOutline(View v,android.graphics.Outline o){o.setRoundRect(0,0,v.getWidth(),v.getHeight(),dp(12));}});iv.setClipToOutline(true);
            iv.setAlpha(tikSel[i]?1f:.45f);
            f.addView(iv,new FrameLayout.LayoutParams(-1,-1));
            FrameLayout badge=new FrameLayout(this);ImageView ck=new ImageView(this);ck.setImageResource(R.drawable.ic_check);ck.setColorFilter(WHITE);
            badge.addView(ck,new FrameLayout.LayoutParams(dp(14),dp(14),Gravity.CENTER));applyBadge(badge,tikSel[i]);
            FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(dp(24),dp(24),Gravity.TOP|Gravity.END);bp.setMargins(0,dp(6),dp(6),0);f.addView(badge,bp);
            if(t.vid(i)){ImageView pv=new ImageView(this);pv.setImageResource(R.drawable.ic_play);pv.setColorFilter(WHITE);FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.BOTTOM|Gravity.START);pp.setMargins(dp(6),0,0,dp(6));f.addView(pv,pp);}
            tikBadges[i]=badge;tikCellImgs[i]=iv;
            f.setOnClickListener(v->{if(idx<tikSel.length){tikSel[idx]=!tikSel[idx];applyBadge(tikBadges[idx],tikSel[idx]);tikCellImgs[idx].setAlpha(tikSel[idx]?1f:.45f);refreshPhotoButton();}});
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(cell,cell);cp.setMargins(i%cols==0?0:gap,0,0,0);row.addView(f,cp);
        }
        all.setOnClickListener(v->{Arrays.fill(tikSel,true);for(int i=0;i<n;i++){applyBadge(tikBadges[i],true);tikCellImgs[i].setAlpha(1f);}refreshPhotoButton();});
        none.setOnClickListener(v->{Arrays.fill(tikSel,false);for(int i=0;i<n;i++){applyBadge(tikBadges[i],false);tikCellImgs[i].setAlpha(.45f);}refreshPhotoButton();});
        return box;
    }
    private void refreshPhotoButton(){if(tikMp4Btn!=null&&!downloading&&!audioDownloading)setPillText(tikMp4Btn,mp4Label());}

    // ───────────────────────── Instagram tanpa login (halaman embed publik) ─────────────────────────
    private String refererFor(String u){String l=u.toLowerCase(Locale.US);return(l.contains("instagram")||l.contains("fbcdn"))?"https://www.instagram.com/":"https://www.tiktok.com/";}
    private String igShortcode(String url){java.util.regex.Matcher m=java.util.regex.Pattern.compile("instagram\\.com/(?:[A-Za-z0-9_.]+/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)").matcher(url);return m.find()?m.group(1):null;}
    private String cleanJsonUrl(String raw){String r=raw;for(int i=0;i<3;i++)r=r.replace("\\\\","\\");return r.replace("\\/","/").replace("\\u0026","&").replace("\\u0025","%").replace("&amp;","&");}
    private long contentLengthOf(String u){
        try{HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setRequestMethod("HEAD");c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestProperty("User-Agent",TIK_UA);c.setRequestProperty("Referer",refererFor(u));long n=c.getContentLengthLong();c.disconnect();return n>0?n:0;}catch(Exception e){return 0;}
    }

    private TikInfo fetchInstagramPublic(String url)throws Exception{
        String code=igShortcode(url);
        if(code==null)throw new IOException("Instagram: gunakan link postingan atau reel (…/p/… atau …/reel/…).");
        String html=null;StringBuilder diag=new StringBuilder();
        for(String path:new String[]{"/p/"+code+"/embed/captioned/","/p/"+code+"/embed/"}){
            try{
                HttpURLConnection c=(HttpURLConnection)new URL("https://www.instagram.com"+path).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent",TIK_UA);c.setRequestProperty("Accept-Language","en-US,en;q=0.9");c.setRequestProperty("Accept","text/html,application/xhtml+xml");
                int rc=c.getResponseCode();if(rc>=400){diag.append("kode ").append(rc).append("; ");continue;}
                String page=readAll(c.getInputStream());
                if(page.contains("video_url")||page.contains("display_url")||page.contains("EmbeddedMediaImage")){html=page;break;}
                diag.append("tanpa media (").append(page.length()).append(" B); ");
            }catch(IOException e){diag.append(e.getClass().getSimpleName()).append("; ");}
        }
        if(html==null)throw new IOException("Instagram: media tidak bisa diambil tanpa login. Hanya sebagian postingan publik yang bisa diambil. ("+diag.toString().trim()+")");
        String h=html.replace("\\\"","\"");
        TikInfo t=new TikInfo();t.platform="Instagram";t.title="Postingan Instagram";
        java.util.regex.Matcher um=java.util.regex.Pattern.compile("\"username\":\"([A-Za-z0-9_.]+)\"").matcher(h);if(um.find())t.uploader=um.group(1);
        java.util.regex.Matcher vm=java.util.regex.Pattern.compile("\"video_url\":\"([^\"]+)\"").matcher(h);
        String video=vm.find()?cleanJsonUrl(vm.group(1)):"";
        LinkedHashSet<String> imgs=new LinkedHashSet<>();Set<String> seen=new HashSet<>();
        java.util.regex.Matcher dm=java.util.regex.Pattern.compile("\"display_url\":\"([^\"]+)\"").matcher(h);
        while(dm.find()){String u=cleanJsonUrl(dm.group(1));String key=u.contains("?")?u.substring(0,u.indexOf('?')):u;if(seen.add(key))imgs.add(u);}
        if(imgs.isEmpty()){java.util.regex.Matcher im=java.util.regex.Pattern.compile("class=\"EmbeddedMediaImage\"[^>]*src=\"([^\"]+)\"").matcher(html);if(im.find())imgs.add(cleanJsonUrl(im.group(1)));}
        java.util.regex.Matcher dim=java.util.regex.Pattern.compile("\"dimensions\":\\{\"height\":(\\d+),\"width\":(\\d+)\\}").matcher(h);
        if(dim.find()){t.h=Integer.parseInt(dim.group(1));t.w=Integer.parseInt(dim.group(2));}
        java.util.regex.Matcher dur=java.util.regex.Pattern.compile("\"video_duration\":([0-9.]+)").matcher(h);
        if(dur.find()){try{t.duration=Double.parseDouble(dur.group(1));}catch(Exception ignored){}}
        if(!video.isEmpty()){
            t.directVideo=video;t.kind="Video";t.thumb=imgs.isEmpty()?"":imgs.iterator().next();t.size=contentLengthOf(video);
            if(t.size>0&&t.duration>0)t.tbr=t.size*8/t.duration/1000.0;
        }else if(!imgs.isEmpty()){
            t.isPhoto=true;t.photos.addAll(imgs);t.thumb=t.photos.get(0);t.kind=t.photos.size()>1?"Carousel foto":"Foto";
        }else throw new IOException("Instagram: media tidak ditemukan di halaman embed.");
        return t;
    }

    private void startDirectMedia(boolean audio,int qualityIndex){
        if(downloading||audioDownloading){toast("Download sedang berjalan.");return;}
        final TikInfo info=tikInfo;if(info==null||info.directVideo.isEmpty()){toast("Analisis link terlebih dahulu.");return;}
        if(audio&&!ffmpegReady){toast("FFmpeg diperlukan untuk konversi MP3: "+ffmpegError);return;}
        final String plat=info.platform.isEmpty()?"Web":info.platform;
        final String[] rates={"128k","192k","256k","320k"};final String rate=rates[Math.max(0,Math.min(3,qualityIndex))];
        if(audio)audioDownloading=true;else downloading=true;
        dlCancelled=false;dlPct=0;dlIndeterminate=true;dlStatus="Menyiapkan unduhan…";updateTikUi();
        worker.execute(()->{
            File dir=new File(getCacheDir(),"directdl");dir.mkdirs();
            File src=new File(dir,"media_"+System.currentTimeMillis()+".mp4");File mp3=null;
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(info.directVideo).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(20000);
                c.setRequestProperty("User-Agent",TIK_UA);c.setRequestProperty("Referer",refererFor(info.directVideo));
                int rc=c.getResponseCode();if(rc>=400)throw new IOException("Server menolak unduhan (kode "+rc+")");
                final long total=c.getContentLengthLong();long done=0;int lastPct=-1;
                try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(src)){
                    byte[] buf=new byte[32768];int n;
                    while((n=in.read(buf))>0){
                        if(dlCancelled)throw new IOException("Dibatalkan");
                        out.write(buf,0,n);done+=n;
                        if(total>0){
                            int pct=(int)Math.min(99,done*100/total);
                            if(pct!=lastPct){lastPct=pct;final int fp=pct;final long fd=done;runOnUiThread(()->{dlIndeterminate=false;dlPct=fp;dlStatus="Mengunduh · "+fp+"% · "+formatBytes(fd);updateTikUi();});}
                        }
                    }
                }
                if(!audio){
                    runOnUiThread(()->{dlIndeterminate=true;dlStatus="Menyimpan ke Galeri…";updateTikUi();});
                    saveVideoToGallery(src,outName("Video","mp4"),"Movies/JarTools/"+plat);
                    final long sz=src.length();
                    runOnUiThread(()->{downloading=false;dlIndeterminate=false;dlPct=100;dlStatus="Selesai · "+formatBytes(sz)+" · tersimpan di Galeri";updateTikUi();addHistory("tiktok",plat+": "+info.title,formatBytes(sz)+" · MP4");showBanner("Selesai – Tersimpan di Galeri");});
                }else{
                    runOnUiThread(()->{dlIndeterminate=true;dlStatus="Mengonversi ke MP3…";updateTikUi();});
                    mp3=new File(dir,outName("Musik","mp3"));
                    File bin=findFfmpegBinary();if(bin==null)throw new IOException("Executable FFmpeg tidak ditemukan");
                    ProcessBuilder pb=new ProcessBuilder(bin.getAbsolutePath(),"-y","-hide_banner","-nostdin","-i",src.getAbsolutePath(),"-vn","-c:a","libmp3lame","-b:a",rate,mp3.getAbsolutePath());
                    pb.redirectErrorStream(true);applyFfmpegEnv(pb,bin);
                    java.lang.Process p=pb.start();
                    try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){while(r.readLine()!=null){}}
                    int ec=p.waitFor();
                    if(ec!=0||!mp3.exists()||mp3.length()==0)throw new IOException("Konversi MP3 gagal (exit "+ec+"). Video mungkin tanpa audio.");
                    saveAudioToMusic(mp3,mp3.getName(),"Music/JarTools/"+plat);
                    final long sz=mp3.length();final String nm=mp3.getName();
                    runOnUiThread(()->{audioDownloading=false;dlIndeterminate=false;dlPct=100;dlStatus="Selesai · "+formatBytes(sz)+" · tersimpan di Music/JarTools/"+plat;updateTikUi();addHistory("tiktok","Audio: "+nm,formatBytes(sz)+" · MP3");showBanner("Selesai – Audio tersimpan di Musik");});
                }
            }catch(Exception e){
                String m=safeMessage(e);
                runOnUiThread(()->{downloading=false;audioDownloading=false;dlIndeterminate=false;dlStatus=dlCancelled?"Download dibatalkan.":"Gagal: "+m;updateTikUi();if(!dlCancelled)toast(m);});
            }finally{src.delete();if(mp3!=null)mp3.delete();}
        });
    }

    private float snapFps(float v){
        float[] std={23.976f,24f,25f,29.97f,30f,48f,50f,59.94f,60f,120f};
        for(float f:std)if(Math.abs(v-f)/f<0.02f)return f;
        return v;
    }

    // FPS tidak selalu dilaporkan yt-dlp (mis. TikTok): unduh potongan 3 detik lewat yt-dlp lalu hitung dari sampelnya.
    private float probeFpsViaYtDlp(String url){
        File dir=new File(getCacheDir(),"fpsprobe");dir.mkdirs();
        File[] old=dir.listFiles();if(old!=null)for(File f:old)f.delete();
        try{
            YoutubeDLRequest req=new YoutubeDLRequest(url);
            req.addOption("--no-playlist");req.addOption("--no-mtime");req.addOption("--no-warnings");
            req.addOption("-f",TIK_FORMAT);req.addOption("--download-sections","*0-3");
            req.addOption("-o",new File(dir,"probe.%(ext)s").getAbsolutePath());
            YoutubeDL.getInstance().execute(req,"JarToolsFpsProbe",(progress,eta,line)->{return kotlin.Unit.INSTANCE;});
            File[] fs=dir.listFiles();
            if(fs!=null)for(File f:fs){if(f.getName().startsWith("probe")&&f.length()>0){float v=probeMeta(null,f).fps;android.util.Log.i("JarTools","FPS probe "+f.getName()+" -> "+v);if(v>0)return v;}}
        }catch(Throwable e){android.util.Log.w("JarTools","FPS probe gagal: "+e);}
        finally{File[] left=dir.listFiles();if(left!=null)for(File f:left)f.delete();}
        return 0f;
    }

    // ───────────────────────── Instagram: masuk lewat WebView (sesi akun sendiri) ─────────────────────────
    private File igSessionFile(){return new File(getFilesDir(),"ig_session.txt");}
    private boolean igLoggedIn(){
        File f=igSessionFile();if(!f.isFile()||f.length()==0)return false;
        return !igCookieValue("sessionid").isEmpty();
    }
    private String igCookieValue(String name){
        File f=igSessionFile();if(!f.isFile())return "";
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
    private String igCookieHeader(){
        File f=igSessionFile();if(!f.isFile())return "";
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
    private boolean saveIgSessionFromWebView(){
        String c=android.webkit.CookieManager.getInstance().getCookie("https://www.instagram.com");
        if(c==null||!c.contains("sessionid=")||!c.contains("ds_user_id="))return false;
        long exp=System.currentTimeMillis()/1000L+180L*24L*3600L;
        StringBuilder sb=new StringBuilder("# Netscape HTTP Cookie File\n");
        for(String part:c.split(";\\s*")){
            int eq=part.indexOf('=');if(eq<=0)continue;
            sb.append(".instagram.com\tTRUE\t/\tTRUE\t").append(exp).append('\t').append(part.substring(0,eq).trim()).append('\t').append(part.substring(eq+1).trim()).append('\n');
        }
        return Vault.writeText(igSessionFile(),sb.toString());
    }
    private void igLogout(){
        igSessionFile().delete();new File(getCacheDir(),"ig_run_cookies.txt").delete();
        try{
            android.webkit.CookieManager cm=android.webkit.CookieManager.getInstance();cm.removeAllCookies(null);cm.flush();
            android.webkit.WebStorage.getInstance().deleteAllData();
        }catch(Exception ignored){}
    }
    private void applyIgCookies(YoutubeDLRequest req,String url){
        if(!hostOf(url).endsWith("instagram.com")||!igLoggedIn())return;
        try{
            String ck=Vault.readText(igSessionFile());if(ck.isEmpty())return;
            File tmp=new File(getCacheDir(),"ig_run_cookies.txt");
            try(OutputStream out=new FileOutputStream(tmp)){out.write(ck.getBytes("UTF-8"));}
            req.addOption("--cookies",tmp.getAbsolutePath());
        }catch(Exception ignored){}
    }

    private void showIgLogin(){
        final android.app.Dialog dlg=new android.app.Dialog(this,android.R.style.Theme_Black_NoTitleBar);
        LinearLayout root=column();root.setBackgroundColor(BG);
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(18),dp(12),dp(8),dp(12));bar.setBackgroundColor(SURFACE);
        bar.addView(text("Masuk Instagram",17,WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView cancel=text("Batal",14,ACCENT,true);cancel.setPadding(dp(14),dp(8),dp(14),dp(8));bar.addView(cancel);
        root.addView(bar);
        TextView hint=text("Masuk dengan akunmu sendiri. Jendela ini menutup otomatis setelah berhasil.",12,MUTED,false);hint.setPadding(dp(18),dp(10),dp(18),dp(10));root.addView(hint);
        final android.webkit.WebView wv=new android.webkit.WebView(this);
        android.webkit.WebSettings ws=wv.getSettings();ws.setJavaScriptEnabled(true);ws.setDomStorageEnabled(true);ws.setUserAgentString(TIK_UA_MOBILE);
        android.webkit.CookieManager cm=android.webkit.CookieManager.getInstance();cm.setAcceptCookie(true);cm.setAcceptThirdPartyCookies(wv,true);
        wv.setWebViewClient(new android.webkit.WebViewClient(){
            @Override public void onPageFinished(android.webkit.WebView view,String u){
                if(saveIgSessionFromWebView()){
                    dlg.dismiss();toast("Berhasil masuk. Link Instagram sekarang memakai sesimu.");
                    if(currentTab.equals("settings"))renderTab("settings");
                }
            }
        });
        root.addView(wv,new LinearLayout.LayoutParams(-1,0,1));
        dlg.setContentView(root);
        cancel.setOnClickListener(v->dlg.dismiss());
        dlg.setOnDismissListener(d->{try{wv.stopLoading();wv.destroy();}catch(Exception ignored){}});
        dlg.setOnKeyListener((d,key,ev)->{
            if(key==KeyEvent.KEYCODE_BACK&&ev.getAction()==KeyEvent.ACTION_UP){if(wv.canGoBack())wv.goBack();else dlg.dismiss();return true;}
            return false;
        });
        dlg.show();
        wv.loadUrl("https://www.instagram.com/accounts/login/");
    }

    private void addIgItem(TikInfo t,JSONObject m){
        String img="";
        JSONObject iv2=m.optJSONObject("image_versions2");JSONArray cand=iv2==null?null:iv2.optJSONArray("candidates");
        if(cand!=null&&cand.length()>0){JSONObject c0=cand.optJSONObject(0);if(c0!=null){img=c0.optString("url","");if(t.w<=0){t.w=c0.optInt("width",0);t.h=c0.optInt("height",0);}}}
        boolean vid=m.optInt("media_type",1)==2;String media=img;
        if(vid){JSONArray vv=m.optJSONArray("video_versions");if(vv!=null&&vv.length()>0){JSONObject v0=vv.optJSONObject(0);if(v0!=null)media=v0.optString("url",img);}}
        if(img.isEmpty()&&!media.isEmpty())img=media;
        if(media.isEmpty())return;
        t.photos.add(img);t.mediaUrls.add(media);t.isVid.add(vid);
    }

    private TikInfo fetchInstagramSession(String url)throws Exception{
        String code=igShortcode(url);
        if(code==null)throw new IOException("Instagram: gunakan link postingan atau reel (…/p/… atau …/reel/…).");
        String cookie=igCookieHeader();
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
        c.setRequestProperty("User-Agent",TIK_UA);c.setRequestProperty("X-IG-App-ID","936619743392459");c.setRequestProperty("X-Requested-With","XMLHttpRequest");
        c.setRequestProperty("Referer","https://www.instagram.com/");c.setRequestProperty("Accept","*/*");c.setRequestProperty("Cookie",cookie);
        String csrf=igCookieValue("csrftoken");if(!csrf.isEmpty())c.setRequestProperty("X-CSRFToken",csrf);
        int rc=c.getResponseCode();
        if(rc==401||rc==403)throw new IOException("Instagram: sesi ditolak atau kedaluwarsa. Keluar lalu masuk lagi di Pengaturan.");
        if(rc==404)throw new IOException("Instagram: postingan tidak ditemukan, atau akun ini tidak punya akses.");
        if(rc==429)throw new IOException("Instagram: terlalu banyak permintaan. Tunggu beberapa menit lalu coba lagi.");
        if(rc>=400)throw new IOException("Instagram: server menolak permintaan (kode "+rc+").");
        JSONObject root=new JSONObject(readAll(c.getInputStream()));
        JSONArray items=root.optJSONArray("items");
        if(items==null||items.length()==0)throw new IOException("Instagram: data postingan kosong.");
        JSONObject it=items.getJSONObject(0);
        TikInfo t=new TikInfo();t.platform="Instagram";
        JSONObject user=it.optJSONObject("user");t.uploader=user!=null?user.optString("username","-"):"-";
        JSONObject cap=it.isNull("caption")?null:it.optJSONObject("caption");
        String ct=cap==null?"":cap.optString("text","").trim();t.title=ct.isEmpty()?"Postingan Instagram":ct;
        long ta=it.optLong("taken_at",0);if(ta>0)t.date=new java.text.SimpleDateFormat("yyyyMMdd",Locale.US).format(new Date(ta*1000L));
        t.likes=it.isNull("like_count")?-1:it.optLong("like_count",-1);
        t.views=it.isNull("play_count")?(it.isNull("view_count")?-1:it.optLong("view_count",-1)):it.optLong("play_count",-1);
        int mt=it.optInt("media_type",1);
        if(mt==8){
            JSONArray cm=it.optJSONArray("carousel_media");
            if(cm!=null)for(int i=0;i<cm.length();i++){JSONObject m=cm.optJSONObject(i);if(m!=null)addIgItem(t,m);}
            if(t.photos.isEmpty())throw new IOException("Instagram: carousel tanpa media yang bisa diambil.");
            t.isPhoto=true;t.thumb=t.photos.get(0);t.kind="Carousel";
        }else if(mt==2){
            JSONArray vv=it.optJSONArray("video_versions");
            String video=(vv!=null&&vv.length()>0&&vv.optJSONObject(0)!=null)?vv.optJSONObject(0).optString("url",""):"";
            if(video.isEmpty())throw new IOException("Instagram: URL video tidak ditemukan.");
            JSONObject iv2=it.optJSONObject("image_versions2");JSONArray cand=iv2==null?null:iv2.optJSONArray("candidates");
            if(cand!=null&&cand.length()>0&&cand.optJSONObject(0)!=null)t.thumb=cand.optJSONObject(0).optString("url","");
            t.directVideo=video;t.kind="Video";
            t.w=it.optInt("original_width",0);t.h=it.optInt("original_height",0);
            t.duration=it.isNull("video_duration")?0:it.optDouble("video_duration",0);
            t.size=contentLengthOf(video);if(t.size>0&&t.duration>0)t.tbr=t.size*8/t.duration/1000.0;
        }else{
            addIgItem(t,it);
            if(t.photos.isEmpty())throw new IOException("Instagram: foto tidak ditemukan di data postingan.");
            t.isPhoto=true;t.thumb=t.photos.get(0);t.kind="Foto";
        }
        return t;
    }

    // ───────────────────────── Ukuran & bitrate cadangan (saat yt-dlp tidak memberi datanya) ─────────────────────────
    private long parseLongSafe(Object o){try{return Long.parseLong(String.valueOf(o).trim());}catch(Exception e){return 0L;}}

    private long rangeTotal(String u,JSONObject hdrs){
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);
            c.setRequestProperty("User-Agent",TIK_UA);
            if(hdrs!=null){Iterator<String> it=hdrs.keys();while(it.hasNext()){String k=it.next();if(k.equalsIgnoreCase("Accept-Encoding")||k.equalsIgnoreCase("Range"))continue;c.setRequestProperty(k,hdrs.optString(k));}}
            c.setRequestProperty("Range","bytes=0-0");
            int rc=c.getResponseCode();String cr=c.getHeaderField("Content-Range");long total=0;
            if(cr!=null&&cr.contains("/")){try{total=Long.parseLong(cr.substring(cr.lastIndexOf('/')+1).trim());}catch(Exception ignored){}}
            if(total<=0&&rc==200)total=c.getContentLengthLong();
            c.disconnect();return Math.max(total,0L);
        }catch(Throwable e){return 0L;}
    }

    private void tiktokPageSizeBitrate(TikInfo t,String pageUrl)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(pageUrl).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent",TIK_UA);c.setRequestProperty("Accept-Language","en-US,en;q=0.9");c.setRequestProperty("Accept","text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
        if(c.getResponseCode()>=400)return;
        String html=readAll(c.getInputStream());
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("<script id=\"(?:__UNIVERSAL_DATA_FOR_REHYDRATION__|SIGI_STATE)\"[^>]*>(.*?)</script>",java.util.regex.Pattern.DOTALL).matcher(html);
        if(!m.find())return;
        JSONObject video=findParentWithKey(new JSONObject(m.group(1)),"bitrateInfo",0);
        if(video==null)return;
        JSONArray bi=video.optJSONArray("bitrateInfo");JSONObject best=null;long bestScore=-1;
        String vc=t.vcodec.toLowerCase(Locale.US);
        if(bi!=null)for(int i=0;i<bi.length();i++){
            JSONObject e=bi.optJSONObject(i);if(e==null)continue;
            JSONObject pa=e.optJSONObject("PlayAddr");
            int ph=pa==null?0:pa.optInt("Height",0),pw=pa==null?0:pa.optInt("Width",0);
            boolean res=(t.h>0&&(ph==t.h||pw==t.h))||(t.w>0&&(pw==t.w||ph==t.w));
            String codec=e.optString("CodecType","").toLowerCase(Locale.US);
            boolean codecOk=!vc.isEmpty()&&!codec.isEmpty()&&(vc.contains(codec)||(codec.contains("264")&&(vc.contains("avc")||vc.contains("h264")))||(codec.contains("265")&&(vc.contains("hevc")||vc.contains("265")||vc.contains("bytevc1"))));
            long score=(res?2000000000L:0L)+(codecOk?1000000000L:0L)+e.optLong("Bitrate",0);
            if(score>bestScore){bestScore=score;best=e;}
        }
        if(best!=null){
            JSONObject pa=best.optJSONObject("PlayAddr");long sz=pa==null?0:parseLongSafe(pa.opt("DataSize"));long br=best.optLong("Bitrate",0);
            if(t.size<=0&&sz>0){t.size=sz;t.estSize=true;}
            if(t.tbr<=0&&br>0){t.tbr=br/1000.0;t.estBr=true;}
        }
        if(t.tbr<=0){long vb=video.optLong("bitrate",0);if(vb>0){t.tbr=vb/1000.0;t.estBr=true;}}
    }

    private void fillSizeBitrate(TikInfo t,JSONObject jo,String url){
        try{
            // Engine kedua: gallery-dl (metadata ukuran & bitrate asli, bukan perkiraan) bila yt-dlp tidak memberikannya
            if(t.size<=0||t.tbr<=0){
                long[] g=GalleryDl.sizeBitrate(getApplicationContext(),resolveTikUrl(url),t.duration);
                if(g!=null){
                    if(t.size<=0&&g[0]>0){t.size=g[0];t.estSize=false;}
                    if(t.tbr<=0&&g[1]>0){t.tbr=g[1]/1000.0;t.estBr=false;}
                }
            }
            if(hostOf(url).endsWith("tiktok.com")){
                try{tiktokPageSizeBitrate(t,resolveTikUrl(url));}catch(Throwable pe){android.util.Log.w("JarTools","Ukuran dari halaman TikTok gagal: "+pe);}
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
                if(ok&&sum>0)t.size=sum;
            }
            if(t.size<=0&&t.tbr>0&&t.duration>0){t.size=(long)(t.tbr*1000/8*t.duration);t.estSize=true;}
            if(t.tbr<=0&&t.size>0&&t.duration>0){t.tbr=t.size*8/t.duration/1000.0;t.estBr=true;}
            if(t.size<=0&&ffmpegReady&&t.duration>0){
                long[] ce=Util.clipEstimate(getApplicationContext(),url,t.duration);
                if(ce!=null){
                    if(ce[0]>0){t.size=ce[0];t.estSize=true;}
                    if(t.tbr<=0&&ce[1]>0){t.tbr=ce[1]/1000.0;t.estBr=true;}
                }
            }
        }catch(Throwable e){android.util.Log.w("JarTools","Ukuran/bitrate cadangan gagal: "+e);}
    }

    private String fmtCount(long n){return String.format(new Locale("id","ID"),"%,d",n);}
    private void statItem(LinearLayout row,int icon,String label){
        LinearLayout g=new LinearLayout(this);g.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv=new ImageView(this);iv.setImageResource(icon);iv.setColorFilter(ACCENT);g.addView(iv,new LinearLayout.LayoutParams(dp(16),dp(16)));
        TextView tv=text(label,12,MUTED,false);tv.setPadding(dp(6),0,0,0);g.addView(tv);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.rightMargin=dp(16);row.addView(g,p);
    }
    private LinearLayout statsRow(TikInfo t){
        LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setGravity(Gravity.CENTER_VERTICAL);
        if(t.views>=0)statItem(r,R.drawable.ic_eye,fmtCount(t.views));
        if(t.likes>=0)statItem(r,R.drawable.ic_heart,fmtCount(t.likes));
        String d=fmtDate(t.date);if(!"-".equals(d))statItem(r,R.drawable.ic_calendar,d);
        return r;
    }

    private String resolveTikUrl(String url){
        if(!hostOf(url).endsWith("tiktok.com"))return url;
        try{
            String cur=url;
            for(int i=0;i<6;i++){
                if(cur.contains("/photo/")||cur.contains("/video/"))return cur;
                HttpURLConnection c=(HttpURLConnection)new URL(cur).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestProperty("User-Agent",TIK_UA);
                int code=c.getResponseCode();String loc=c.getHeaderField("Location");c.disconnect();
                if(code>=300&&code<400&&loc!=null&&!loc.isEmpty())cur=new URL(new URL(cur),loc).toString();else return cur;
            }
            return cur;
        }catch(Exception e){return url;}
    }

    private JSONObject findParentWithKey(Object node,String key,int depth){
        if(depth>16)return null;
        if(node instanceof JSONObject){
            JSONObject o=(JSONObject)node;if(o.has(key)&&!o.isNull(key))return o;
            Iterator<String> it=o.keys();while(it.hasNext()){JSONObject r=findParentWithKey(o.opt(it.next()),key,depth+1);if(r!=null)return r;}
        }else if(node instanceof JSONArray){
            JSONArray a=(JSONArray)node;for(int i=0;i<a.length();i++){JSONObject r=findParentWithKey(a.opt(i),key,depth+1);if(r!=null)return r;}
        }
        return null;
    }

    private TikInfo fetchPhotoPost(String url)throws Exception{
        String[] uas={TIK_UA,TIK_UA_MOBILE};StringBuilder diag=new StringBuilder();
        for(String ua:uas){
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent",ua);c.setRequestProperty("Accept-Language","en-US,en;q=0.9");c.setRequestProperty("Accept","text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8");
                int code=c.getResponseCode();
                if(code>=400){diag.append("HTTP ").append(code).append("; ");continue;}
                String html=readAll(c.getInputStream());
                java.util.regex.Matcher m=java.util.regex.Pattern.compile("<script id=\"(?:__UNIVERSAL_DATA_FOR_REHYDRATION__|SIGI_STATE)\"[^>]*>(.*?)</script>",java.util.regex.Pattern.DOTALL).matcher(html);
                if(!m.find()){diag.append("tanpa data halaman (").append(html.length()).append(" B); ");continue;}
                JSONObject root=new JSONObject(m.group(1));
                JSONObject item=findParentWithKey(root,"imagePost",0);
                if(item!=null)return parsePhotoItem(item);
                diag.append(describeScope(root)).append("; ");
            }catch(IOException|org.json.JSONException e){diag.append(e.getClass().getSimpleName()).append(": ").append(String.valueOf(e.getMessage())).append("; ");}
        }
        try{
            HttpURLConnection c=(HttpURLConnection)new URL("https://www.tiktok.com/oembed?url="+URLEncoder.encode(url,"UTF-8")).openConnection();
            c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setRequestProperty("User-Agent",TIK_UA);
            if(c.getResponseCode()<400){
                JSONObject j=new JSONObject(readAll(c.getInputStream()));String th=j.optString("thumbnail_url","");
                if(!th.isEmpty()){TikInfo t=new TikInfo();t.isPhoto=true;t.partial=true;t.photos.add(th);t.thumb=th;t.title=j.optString("title","Slideshow TikTok");t.uploader=j.optString("author_name","-");t.w=j.optInt("thumbnail_width",0);t.h=j.optInt("thumbnail_height",0);return t;}
            }
        }catch(Exception e){diag.append("oEmbed gagal; ");}
        throw new IOException("Data foto tidak ditemukan. Detail: "+diag.toString().trim());
    }

    private TikInfo parsePhotoItem(JSONObject item)throws IOException{
        JSONObject ip=item.optJSONObject("imagePost");JSONArray imgs=ip==null?null:ip.optJSONArray("images");
        if(imgs==null||imgs.length()==0)throw new IOException("Tidak ada foto di postingan ini.");
        TikInfo t=new TikInfo();t.isPhoto=true;
        for(int i=0;i<imgs.length();i++){
            JSONObject im=imgs.optJSONObject(i);if(im==null)continue;
            JSONObject iu=im.optJSONObject("imageURL");JSONArray ul=iu==null?null:iu.optJSONArray("urlList");
            if(ul!=null&&ul.length()>0){t.photos.add(ul.optString(0));if(t.w<=0){t.w=im.optInt("imageWidth",0);t.h=im.optInt("imageHeight",0);}}
        }
        if(t.photos.isEmpty())throw new IOException("URL foto tidak ditemukan di data postingan.");
        t.title=item.isNull("desc")||item.optString("desc","").trim().isEmpty()?"Slideshow TikTok":item.optString("desc","");
        JSONObject au=item.optJSONObject("author");t.uploader=au!=null?au.optString("uniqueId",au.optString("nickname","-")):item.optString("author","-");
        JSONObject st=item.optJSONObject("stats");if(st!=null){t.views=st.optLong("playCount",-1);t.likes=st.optLong("diggCount",-1);}
        long ct=item.optLong("createTime",0);if(ct>0)t.date=new java.text.SimpleDateFormat("yyyyMMdd",Locale.US).format(new Date(ct*1000L));
        t.thumb=t.photos.get(0);
        return t;
    }

    private File downloadImage(String u,File dir,String base)throws IOException{
        if(u.startsWith("ytdl:"))return Util.downloadHls(getApplicationContext(),u.substring(5),dir,base,"JarToolsHls"+System.currentTimeMillis());
        HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(20000);c.setRequestProperty("User-Agent",TIK_UA);c.setRequestProperty("Referer",refererFor(u));
        int code=c.getResponseCode();if(code>=400)throw new IOException("Foto gagal diunduh (HTTP "+code+")");
        String ct=c.getContentType()==null?"":c.getContentType().toLowerCase(Locale.US);
        String ext=(ct.contains("video")||ct.contains("mp4"))?"mp4":ct.contains("png")?"png":ct.contains("webp")?"webp":"jpg";
        File f=new File(dir,base+"."+ext);
        try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(f)){copy(in,out);}
        return f;
    }

    private void startTikTokPhotoDownload(){
        if(downloading||audioDownloading){toast("Download sedang berjalan.");return;}
        final TikInfo info=tikInfo;if(info==null||!info.isPhoto||info.photos.isEmpty()){toast("Analisis link foto terlebih dahulu.");return;}
        final ArrayList<Integer> picks=new ArrayList<>();
        for(int i=0;i<info.photos.size();i++)if(tikSel==null||i>=tikSel.length||tikSel[i])picks.add(i);
        if(picks.isEmpty()){toast("Pilih minimal satu foto.");return;}
        final String plat=info.platform.isEmpty()?"TikTok":info.platform;
        downloading=true;dlCancelled=false;dlPct=0;dlIndeterminate=true;dlStatus="Menyiapkan unduhan foto…";updateTikUi();
        worker.execute(()->{
            File dir=new File(getCacheDir(),"tikphotos");dir.mkdirs();
            final int total=picks.size();int saved=0;String stamp=stampNow();
            try{
                for(int k=0;k<total;k++){
                    if(dlCancelled)throw new IOException("Dibatalkan");
                    final int idx=k+1;final int oi=picks.get(k);
                    runOnUiThread(()->{dlIndeterminate=false;dlPct=(idx-1)*100/total;dlStatus="Mengunduh foto "+idx+" dari "+total;updateTikUi();});
                    File f=downloadImage(info.media(oi),dir,"JarTools_"+(info.vid(oi)?"Video":"Foto")+"_"+stamp+"_"+String.format(Locale.US,"%02d",oi+1));
                    try{if(f.getName().endsWith(".mp4"))saveVideoToGallery(f,f.getName(),"Movies/JarTools/"+plat);else saveImageToGallery(f,f.getName(),"Pictures/JarTools/"+plat);saved++;}finally{f.delete();}
                }
                final int ok=saved;
                runOnUiThread(()->{downloading=false;dlIndeterminate=false;dlPct=100;dlStatus="Selesai · "+ok+" item tersimpan di Galeri (JarTools/"+plat+")";updateTikUi();addHistory("tiktok","Foto: "+info.title,ok+" foto");showBanner("Selesai – "+ok+" foto tersimpan di Galeri");});
            }catch(Exception e){
                final int sv=saved;String m=safeMessage(e);
                runOnUiThread(()->{downloading=false;dlIndeterminate=false;dlStatus=(dlCancelled?"Download dibatalkan":"Foto gagal: "+m)+(sv>0?" ("+sv+" foto sudah tersimpan)":"");updateTikUi();if(!dlCancelled)toast("Foto: "+m);});
            }
        });
    }

    private Uri saveImageToGallery(File file,String name,String folder)throws IOException{
        String mime=name.endsWith(".png")?"image/png":name.endsWith(".webp")?"image/webp":"image/jpeg";
        ContentValues values=new ContentValues();values.put(MediaStore.Images.Media.DISPLAY_NAME,name);values.put(MediaStore.Images.Media.MIME_TYPE,mime);
        if(Build.VERSION.SDK_INT>=29){values.put(MediaStore.Images.Media.RELATIVE_PATH,folder);values.put(MediaStore.Images.Media.IS_PENDING,1);}
        Uri dest=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);if(dest==null)throw new IOException("Tidak bisa membuat file foto");
        try{try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(dest)){if(out==null)throw new IOException("Output foto tidak tersedia");copy(in,out);}
            if(Build.VERSION.SDK_INT>=29){ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(dest,done,null,null);}return dest;
        }catch(Exception e){getContentResolver().delete(dest,null,null);if(e instanceof IOException)throw (IOException)e;throw new IOException(e);}
    }

    private void pasteLink(){
        ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        if(cm!=null&&cm.hasPrimaryClip()&&cm.getPrimaryClip()!=null&&cm.getPrimaryClip().getItemCount()>0){
            CharSequence t=cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            if(t!=null&&tiktokUrl!=null){tiktokUrl.setText(t.toString().trim());tiktokUrl.setSelection(tiktokUrl.getText().length());return;}
        }
        toast("Clipboard kosong.");
    }

    private void renderTik(){
        if(tikHolder==null)return;
        tikHolder.removeAllViews();tikProgBox=null;tikMp4Btn=null;tikMp3Btn=null;tikQuality=null;
        if(tikAnalyzing){
            MaterialCardView c=panel(SURFACE,STROKE,22);LinearLayout b=column();b.setPadding(dp(16),dp(18),dp(16),dp(18));
            b.addView(text("Menganalisis link…",15,WHITE,true));
            LinearProgressIndicator li=newIndicator();li.setIndeterminate(true);b.addView(li,lp(-1,-2,dp(12)));
            c.addView(b);tikHolder.addView(c);return;
        }
        if(tikInfo==null&&tikError==null){
            MaterialCardView c=panel(SURFACE,STROKE,22);LinearLayout b=column();b.setGravity(Gravity.CENTER_HORIZONTAL);b.setPadding(dp(24),dp(30),dp(24),dp(30));
            b.addView(iconTile(R.drawable.ic_download,RED,TILE,64),new LinearLayout.LayoutParams(dp(64),dp(64)));
            TextView d=text("Tempel link lalu ketuk Analisis. Aplikasi mengenali platform dan jenis media (video, foto/slide, audio).",13,MUTED,false);d.setGravity(Gravity.CENTER);b.addView(d,lp(-2,-2,dp(14)));
            c.addView(b);tikHolder.addView(c);return;
        }
        if(tikInfo!=null){
            TikInfo t=tikInfo;
            tikHolder.addView(detectChip(t));
            MaterialCardView pc=panel(SURFACE,STROKE,22);LinearLayout pb=column();
            FrameLayout stage=new FrameLayout(this);stage.setBackgroundColor(0xFF000000);
            ImageView th=new ImageView(this);th.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if(tikThumb!=null)th.setImageBitmap(tikThumb);else{th.setImageResource(R.drawable.ic_download);th.setColorFilter(MUTED);th.setPadding(dp(80),dp(60),dp(80),dp(60));}
            stage.addView(th,new FrameLayout.LayoutParams(-1,-1));
            pb.addView(stage,lp(-1,dp(240),0));
            LinearLayout info=column();info.setPadding(dp(16),dp(12),dp(16),dp(14));
            TextView title=text(t.title,15,WHITE,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(title);
            info.addView(text("@"+t.uploader.replace("@","")+"  ·  "+(t.isPhoto?"Slideshow "+t.photos.size()+" foto":fmtDur((long)(t.duration*1000))),12,MUTED,false),lp(-1,-2,dp(3)));
            LinearLayout stRow=statsRow(t);if(stRow.getChildCount()>0)info.addView(stRow,lp(-1,-2,dp(8)));
            pb.addView(info);pc.addView(pb);tikHolder.addView(pc);
            TextView sec=section("METADATA VIDEO");tikHolder.addView(sec,lp(-1,-2,dp(22)));
            String[][] gridItems=t.isPhoto?new String[][]{
                {t.anyVid()?"JUMLAH ITEM":"JUMLAH FOTO",t.photos.size()+(t.anyVid()?" item":" foto")},{"RESOLUSI",fmtRes(t.w,t.h)},
                {"RASIO ASPEK",ratioLabel(t.w,t.h)}}:new String[][]{
                {"UKURAN",t.size>0?(t.estSize?"≈ ":"")+formatBytes(t.size):"Tidak tersedia"},{"RESOLUSI",fmtRes(t.w,t.h)},
                {"BITRATE",t.tbr>0?(t.estBr?"≈ ":"")+fmtBitrate((long)(t.tbr*1000)):"-"},{"FPS",fmtFps((float)t.fps)},
                {"CODEC",codecLabel(t.vcodec)},{"RASIO ASPEK",ratioLabel(t.w,t.h)}};
            tikHolder.addView(metaGrid(gridItems,2),lp(-1,-2,dp(10)));
        }
        if(tikError!=null){
            MaterialCardView c=panel(SURFACE,STROKE,22);LinearLayout b=column();b.setPadding(dp(16),dp(14),dp(16),dp(14));
            boolean fatal=isFatalTikError(tikError);
            b.addView(text(fatal?"Link tidak bisa diunduh":"Metadata gagal dibaca",14,0xFFFFB45C,true));b.addView(text(tikError,12,MUTED,false),lp(-1,-2,dp(4)));
            if(!fatal)b.addView(text("Kamu masih bisa mencoba mengunduh langsung.",12,MUTED,false),lp(-1,-2,dp(4)));
            c.addView(b);tikHolder.addView(c,lp(-1,-2,dp(12)));
            if(fatal)return;
        }
        if(tikInfo!=null&&tikInfo.isPhoto){
            if(tikInfo.partial)tikHolder.addView(text("Hanya foto sampul yang bisa diambil saat ini.",12,0xFFFFB45C,false),lp(-1,-2,dp(12)));
            tikHolder.addView(buildPhotoGrid(tikInfo),lp(-1,-2,dp(22)));
        }
        tikHolder.addView(section("UNDUH"),lp(-1,-2,dp(22)));
        tikMp4Btn=pill(mp4Label(),R.drawable.ic_download,true);tikHolder.addView(tikMp4Btn,lp(-1,-2,dp(10)));tikMp4Btn.setOnClickListener(v->{if(tikInfo!=null&&tikInfo.isPhoto)startTikTokPhotoDownload();else startTikTokDownload();});
        tikQuality=spinner(new String[]{"MP3 · 128 kbps","MP3 · 192 kbps","MP3 · 256 kbps","MP3 · 320 kbps"});tikQuality.setSelection(1);
        fieldTo(tikHolder,"KUALITAS AUDIO",tikQuality);
        tikMp3Btn=pill("Unduh Musik MP3",R.drawable.ic_music,false);tikHolder.addView(tikMp3Btn,lp(-1,-2,dp(12)));
        tikMp3Btn.setOnClickListener(v->startTikTokAudioDownload(tikQuality==null?1:tikQuality.getSelectedItemPosition()));
        tikProgBox=column();
        LinearLayout ph=new LinearLayout(this);ph.setGravity(Gravity.CENTER_VERTICAL);
        tikPct=text("0%",30,WHITE,true);ph.addView(tikPct,new LinearLayout.LayoutParams(0,-2,1));
        tikCancel=text("Batalkan",14,PINK,true);tikCancel.setPadding(dp(12),dp(8),0,dp(8));tikCancel.setOnClickListener(v->cancelTikTokDownload());ph.addView(tikCancel);
        tikProgBox.addView(ph);
        tikInd=newIndicator();tikProgBox.addView(tikInd,lp(-1,-2,dp(8)));
        tikStatus=text("",12,MUTED,false);tikProgBox.addView(tikStatus,lp(-1,-2,dp(8)));
        tikHolder.addView(tikProgBox,lp(-1,-2,dp(16)));
        updateTikUi();
    }

    private String mp4Label(){return tikInfo!=null&&tikInfo.isPhoto?(tikInfo.anyVid()?"Unduh Media Terpilih (":"Unduh Foto Terpilih (")+selectedCount()+")":"Unduh Video MP4";}

    private void updateTikUi(){
        if(tikProgBox==null||tikMp4Btn==null||!currentTab.equals("tiktok"))return;
        boolean busy=downloading||audioDownloading;
        tikProgBox.setVisibility(busy||!dlStatus.isEmpty()?View.VISIBLE:View.GONE);
        tikPct.setText(dlIndeterminate?"…":dlPct+"%");
        if(tikInd.isIndeterminate()!=dlIndeterminate)tikInd.setIndeterminate(dlIndeterminate);
        if(!dlIndeterminate)tikInd.setProgressCompat(dlPct,true);
        tikStatus.setText(dlStatus);
        tikCancel.setVisibility(busy?View.VISIBLE:View.GONE);
        setPillEnabled(tikMp4Btn,!busy);setPillEnabled(tikMp3Btn,!busy);
        setPillText(tikMp4Btn,downloading?(dlIndeterminate?"Menyiapkan…":"Mengunduh "+dlPct+"%"):mp4Label());
        setPillText(tikMp3Btn,audioDownloading?(dlIndeterminate?"Menyiapkan…":"Mengonversi "+dlPct+"%"):"Unduh Musik MP3");
    }

    private void analyzeTikTok(){
        if(tikAnalyzing)return;
        String url=tiktokUrl==null?"":tiktokUrl.getText().toString().trim();tikUrlText=url;
        if(!validLink(url)){toast("Masukkan tautan http/https yang valid.");return;}
        if(!ytdlpReady){toast("Engine yt-dlp belum siap.");return;}
        if(downloading||audioDownloading){toast("Tunggu unduhan yang sedang berjalan selesai.");return;}
        tikAnalyzing=true;tikInfo=null;tikThumb=null;tikError=null;dlStatus="";dlPct=0;
        if(tikAnalyzeBtn!=null){setPillEnabled(tikAnalyzeBtn,false);setPillText(tikAnalyzeBtn,"Menganalisis…");}
        renderTik();
        worker.execute(()->{
            final String[] igErrBox={null};
            try{
                if(hostOf(url).endsWith("instagram.com")){
                    TikInfo igTmp=null;
                    if(igLoggedIn()){try{igTmp=fetchInstagramSession(url);}catch(Exception se){igErrBox[0]=safeMessage(se);android.util.Log.w("JarTools","IG sesi gagal: "+se);}}
                    else igTmp=fetchInstagramPublic(url);
                    if(igTmp!=null){
                        final TikInfo ig=igTmp;
                        final ArrayList<Bitmap> ith=new ArrayList<>();
                        if(ig.isPhoto)for(int ii=0;ii<ig.photos.size()&&ii<60;ii++)ith.add(downloadThumb(ig.photos.get(ii),360));
                        final Bitmap ifb=ig.thumb.isEmpty()?null:downloadBitmap(ig.thumb);
                        runOnUiThread(()->{tikAnalyzing=false;tikInfo=ig;tikThumb=ifb;tikThumbs=ith;tikSel=null;tikError=null;if(tikAnalyzeBtn!=null){setPillEnabled(tikAnalyzeBtn,true);setPillText(tikAnalyzeBtn,"Analisis");}renderTik();});
                        return;
                    }
                }
                final String finalUrl=resolveTikUrl(url);
                if(finalUrl.contains("/photo/")){
                    final TikInfo pti=fetchPhotoPost(finalUrl);pti.platform="TikTok";pti.kind=pti.partial?"Foto (sampul saja)":"Slideshow foto";
                    final ArrayList<Bitmap> pth=new ArrayList<>();for(int pi=0;pi<pti.photos.size()&&pi<60;pi++)pth.add(downloadThumb(pti.photos.get(pi),360));
                    final Bitmap pfb=downloadBitmap(pti.thumb);
                    runOnUiThread(()->{tikAnalyzing=false;tikInfo=pti;tikThumb=pfb;tikThumbs=pth;tikSel=null;tikError=null;if(tikAnalyzeBtn!=null){setPillEnabled(tikAnalyzeBtn,true);setPillText(tikAnalyzeBtn,"Analisis");}renderTik();});
                    return;
                }
                YoutubeDLRequest req=new YoutubeDLRequest(url);applyIgCookies(req,url);req.addOption("--dump-single-json");req.addOption("--no-playlist");req.addOption("--no-warnings");req.addOption("-f",TIK_FORMAT);
                var resp=YoutubeDL.getInstance().execute(req,"JarToolsTikTokInfo",(progress,eta,line)->{return kotlin.Unit.INSTANCE;});
                String out=resp.getOut();int s=out.indexOf('{'),en=out.lastIndexOf('}');
                if(s<0||en<s)throw new IOException("Respons metadata kosong");
                final JSONObject jo=new JSONObject(out.substring(s,en+1));
                final TikInfo ti=parseTikInfo(jo);
                if(ti.size<=0||ti.tbr<=0)fillSizeBitrate(ti,jo,url);
                if(ti.fps<=0&&ffmpegReady)ti.fps=probeFpsViaYtDlp(url);
                ti.platform=detectPlatform(url);ti.kind=((ti.vcodec.isEmpty()||"none".equals(ti.vcodec))&&ti.w<=0)?"Audio":"Video";
                final Bitmap fb=ti.thumb.isEmpty()?null:downloadBitmap(ti.thumb);
                runOnUiThread(()->{tikAnalyzing=false;tikInfo=ti;tikThumb=fb;tikError=null;if(tikAnalyzeBtn!=null){setPillEnabled(tikAnalyzeBtn,true);setPillText(tikAnalyzeBtn,"Analisis");}renderTik();});
            }catch(Exception ex){
                Throwable shown=ex;
                if(detectPlatform(url).equals("Pinterest")&&GalleryDl.isPinUrl(url)){
                    try{
                        final TikInfo pin=pinterestTikInfo(url);
                        final ArrayList<Bitmap> pth=new ArrayList<>();
                        for(int pi=0;pi<pin.photos.size()&&pi<60;pi++)pth.add(downloadThumb(pin.photos.get(pi),360));
                        final Bitmap pfb=pin.thumb.isEmpty()?null:downloadBitmap(pin.thumb);
                        runOnUiThread(()->{tikAnalyzing=false;tikInfo=pin;tikThumb=pfb;tikThumbs=pth;tikSel=null;tikError=null;if(tikAnalyzeBtn!=null){setPillEnabled(tikAnalyzeBtn,true);setPillText(tikAnalyzeBtn,"Analisis");}renderTik();});
                        return;
                    }catch(Throwable pe){android.util.Log.w("JarTools","Pinterest gallery-dl gagal: "+pe);shown=pe;}
                }
                String m=safeMessage(shown);if(hostOf(url).endsWith("instagram.com")&&!m.startsWith("Instagram"))m="Instagram: "+m;if(igErrBox[0]!=null)m=igErrBox[0].startsWith("Instagram")?igErrBox[0]:"Instagram: "+igErrBox[0];final String fm=m;android.util.Log.e("JarTools","Analyze failed",ex);
                runOnUiThread(()->{tikAnalyzing=false;tikError=fm;if(tikAnalyzeBtn!=null){setPillEnabled(tikAnalyzeBtn,true);setPillText(tikAnalyzeBtn,"Analisis");}renderTik();});
            }
        });
    }

    /** Cadangan Pinterest lewat gallery-dl (pin gambar, carousel, video mp4). */
    private TikInfo pinterestTikInfo(String url)throws Exception{
        GalleryDl.Pin p=GalleryDl.pinterest(getApplicationContext(),url);
        TikInfo t=new TikInfo();t.isPhoto=true;t.platform="Pinterest";t.title=p.title;t.uploader=p.uploader;t.w=p.w;t.h=p.h;
        for(GalleryDl.Media md:p.items){t.photos.add(md.thumb.isEmpty()?md.url:md.thumb);t.mediaUrls.add(md.url);t.isVid.add(md.video);}
        t.thumb=t.photos.get(0);t.kind=t.photos.size()>1?"Carousel foto":(t.anyVid()?"Video":"Foto");
        return t;
    }

    private TikInfo parseTikInfo(JSONObject j){
        TikInfo t=new TikInfo();
        t.title=j.isNull("title")?"-":j.optString("title","-");
        t.uploader=j.isNull("uploader")?(j.isNull("channel")?"-":j.optString("channel","-")):j.optString("uploader","-");
        t.thumb=j.isNull("thumbnail")?"":j.optString("thumbnail","");
        t.w=j.optInt("width",0);t.h=j.optInt("height",0);
        t.fps=j.isNull("fps")?0:j.optDouble("fps",0);t.tbr=j.isNull("tbr")?0:j.optDouble("tbr",0);
        t.vcodec=j.isNull("vcodec")?"":j.optString("vcodec","");
        t.duration=j.isNull("duration")?0:j.optDouble("duration",0);
        t.views=j.isNull("view_count")?-1:j.optLong("view_count",-1);t.likes=j.isNull("like_count")?-1:j.optLong("like_count",-1);
        t.date=j.isNull("upload_date")?"":j.optString("upload_date","");
        long fs=j.optLong("filesize",0);if(fs<=0)fs=j.optLong("filesize_approx",0);
        JSONArray rf=j.optJSONArray("requested_formats");
        if(rf!=null){
            long sum=0;boolean sumEst=false;
            for(int i=0;i<rf.length();i++){
                JSONObject f=rf.optJSONObject(i);if(f==null)continue;
                long z=f.optLong("filesize",0);if(z<=0)z=f.optLong("filesize_approx",0);
                if(z<=0&&!f.isNull("tbr")&&t.duration>0){z=(long)(f.optDouble("tbr",0)*1000/8*t.duration);if(z>0)sumEst=true;}
                sum+=z;
                if(t.w<=0&&f.optInt("width",0)>0){t.w=f.optInt("width",0);t.h=f.optInt("height",0);}
                if(t.fps<=0&&!f.isNull("fps"))t.fps=f.optDouble("fps",0);
                String vc=f.isNull("vcodec")?"":f.optString("vcodec","");
                if((t.vcodec.isEmpty()||"none".equals(t.vcodec))&&!vc.isEmpty()&&!"none".equals(vc))t.vcodec=vc;
            }
            if(sum>0){fs=sum;if(sumEst)t.estSize=true;}
        }
        if(fs<=0&&t.tbr>0&&t.duration>0)fs=(long)(t.tbr*1000/8*t.duration);
        t.size=fs;
        if(t.tbr<=0&&t.size>0&&t.duration>0)t.tbr=t.size*8/t.duration/1000.0;
        return t;
    }

    private Bitmap downloadBitmap(String u){
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestProperty("User-Agent",TIK_UA);c.setRequestProperty("Referer",refererFor(u));
            try(InputStream in=c.getInputStream()){return BitmapFactory.decodeStream(in);}
        }catch(Exception e){return null;}
    }

    private void startTikTokDownload(){
        if(downloading||audioDownloading){toast("Download sedang berjalan.");return;}
        if(tikInfo!=null&&!tikInfo.directVideo.isEmpty()){startDirectMedia(false,1);return;}
        String url=tiktokUrl==null?tikUrlText:tiktokUrl.getText().toString().trim();if(!validLink(url)){toast("Masukkan tautan http/https yang valid.");return;}
        final String plat=detectPlatform(url);
        if(!ytdlpReady){toast("Engine yt-dlp belum siap. Periksa runtime aplikasi.");return;}
        downloading=true;dlCancelled=false;dlPct=0;dlIndeterminate=true;dlStatus="Menyiapkan unduhan…";updateTikUi();
        worker.execute(()->{
            File dir=new File(getExternalFilesDir(Environment.DIRECTORY_MOVIES),plat);if(!dir.exists())dir.mkdirs();File[] before=dir.listFiles();Set<String> old=new HashSet<>();if(before!=null)for(File f:before)old.add(f.getName());
            try{
                String vu=resolveTikUrl(url);if(vu.contains("/photo/"))throw new IOException("Ini postingan foto. Gunakan tombol Unduh Semua Foto.");
                YoutubeDLRequest req=new YoutubeDLRequest(vu);applyIgCookies(req,vu);req.addOption("--no-playlist");req.addOption("--no-mtime");req.addOption("-f",TIK_FORMAT);req.addOption("--merge-output-format","mp4");req.addOption("--newline");req.addOption("-o",new File(dir,"%(title).70s [%(id)s].%(ext)s").getAbsolutePath());
                YoutubeDL.getInstance().execute(req,downloadProcessId,(progress,eta,line)->{runOnUiThread(()->{int pct=progress==null?0:Math.max(0,Math.min(100,progress.intValue()));dlIndeterminate=false;dlPct=pct;dlStatus="Mengunduh video · "+pct+"% · sisa "+eta+" dtk";updateTikUi();});return kotlin.Unit.INSTANCE;});
                File result=findNewestFile(dir,old);if(result==null)throw new IOException("File MP4 hasil unduhan tidak ditemukan");
                runOnUiThread(()->{dlIndeterminate=true;dlStatus="Menyimpan ke Galeri…";updateTikUi();});
                saveVideoToGallery(result,outName("Video","mp4"),"Movies/JarTools/"+plat);
                final long sz=result.length();final String nm=result.getName();result.delete();
                runOnUiThread(()->{downloading=false;dlIndeterminate=false;dlPct=100;dlStatus="Selesai · "+formatBytes(sz)+" · tersimpan di Galeri";updateTikUi();addHistory("tiktok","Video: "+nm,formatBytes(sz)+" · MP4");showBanner("Selesai – Tersimpan di Galeri");});
            }catch(Exception e){String m=safeMessage(e);runOnUiThread(()->{downloading=false;dlIndeterminate=false;dlStatus=dlCancelled?"Download dibatalkan.":"Download gagal: "+m;updateTikUi();if(!dlCancelled)toast("yt-dlp: "+m);});}
        });
    }

    private void startTikTokAudioDownload(int qualityIndex){
        if(audioDownloading||downloading){toast("Tunggu unduhan yang sedang berjalan selesai.");return;}
        if(tikInfo!=null&&!tikInfo.directVideo.isEmpty()){startDirectMedia(true,qualityIndex);return;}
        String url=tiktokUrl==null?tikUrlText:tiktokUrl.getText().toString().trim();if(!validLink(url)){toast("Masukkan tautan http/https yang valid.");return;}
        final String plat=detectPlatform(url);
        if(!ytdlpReady){toast("yt-dlp belum siap.");return;}if(!ffmpegReady){toast("FFmpeg diperlukan untuk konversi MP3: "+ffmpegError);return;}
        final String[] rates={"128K","192K","256K","320K"};final String rate=rates[Math.max(0,Math.min(3,qualityIndex))];
        audioDownloading=true;dlCancelled=false;dlPct=0;dlIndeterminate=true;dlStatus="Menyiapkan ekstraksi MP3…";updateTikUi();
        worker.execute(()->{
            File dir=new File(getExternalFilesDir(Environment.DIRECTORY_MUSIC),plat+"Audio");if(!dir.exists()&&!dir.mkdirs()){runOnUiThread(()->{audioDownloading=false;dlIndeterminate=false;dlStatus="Tidak dapat membuat folder audio.";updateTikUi();});return;}
            File[] before=dir.listFiles();Set<String> old=new HashSet<>();if(before!=null)for(File f:before)old.add(f.getName());
            try{
                String au=resolveTikUrl(url).replace("/photo/","/video/");
                YoutubeDLRequest req=new YoutubeDLRequest(au);applyIgCookies(req,au);req.addOption("--no-playlist");req.addOption("--no-mtime");req.addOption("-x");req.addOption("--audio-format","mp3");req.addOption("--audio-quality",rate);req.addOption("--newline");req.addOption("-o",new File(dir,"%(title).70s [%(id)s].%(ext)s").getAbsolutePath());
                YoutubeDL.getInstance().execute(req,audioProcessId,(progress,eta,line)->{runOnUiThread(()->{int pct=progress==null?0:Math.max(0,Math.min(100,progress.intValue()));dlIndeterminate=false;dlPct=pct;dlStatus="Mengunduh & mengonversi MP3 · "+pct+"%";updateTikUi();});return kotlin.Unit.INSTANCE;});
                File result=findNewestExtension(dir,old,".mp3");if(result==null)throw new IOException("File MP3 hasil konversi tidak ditemukan. Periksa FFmpeg runtime.");
                runOnUiThread(()->{dlIndeterminate=true;dlStatus="Menyimpan ke Musik…";updateTikUi();});
                saveAudioToMusic(result,outName("Musik","mp3"),"Music/JarTools/"+plat);
                final long sz=result.length();final String nm=result.getName();result.delete();
                runOnUiThread(()->{audioDownloading=false;dlIndeterminate=false;dlPct=100;dlStatus="Selesai · "+formatBytes(sz)+" · tersimpan di Music/JarTools/"+plat;updateTikUi();addHistory("tiktok","Audio: "+nm,formatBytes(sz)+" · MP3");showBanner("Selesai – Audio tersimpan di Musik");});
            }catch(Exception e){String m=safeMessage(e);runOnUiThread(()->{audioDownloading=false;dlIndeterminate=false;dlStatus=dlCancelled?"Download dibatalkan.":"MP3 gagal: "+m;updateTikUi();if(!dlCancelled)toast("MP3: "+m);});}
        });
    }

    private void cancelTikTokDownload(){
        if(!downloading&&!audioDownloading)return;
        dlCancelled=true;
        try{if(downloading)YoutubeDL.getInstance().destroyProcessById(downloadProcessId);if(audioDownloading)YoutubeDL.getInstance().destroyProcessById(audioProcessId);}catch(Exception ignored){}
        downloading=false;audioDownloading=false;dlIndeterminate=false;dlStatus="Download dibatalkan.";updateTikUi();
    }

    // ───────────────────────── Metadata helpers ─────────────────────────
    private int pInt(String s){try{return Integer.parseInt(s.trim());}catch(Exception e){return 0;}}
    private long pLong(String s){try{return Long.parseLong(s.trim());}catch(Exception e){return 0L;}}

    private VideoMeta probeMeta(Uri uri,File file){
        VideoMeta m=new VideoMeta();
        android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
        try{
            if(uri!=null)r.setDataSource(this,uri);else r.setDataSource(file.getAbsolutePath());
            int w=pInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h=pInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            int rot=pInt(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
            if(rot==90||rot==270){int tmp=w;w=h;h=tmp;}
            m.w=w;m.h=h;
            m.durationMs=pLong(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION));
            m.bitrate=pLong(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_BITRATE));
            String fr=r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE);
            if(fr!=null){try{m.fps=Float.parseFloat(fr.trim());}catch(Exception ignored){}}
            if(m.fps<=0&&Build.VERSION.SDK_INT>=28){
                long frames=pLong(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT));
                if(frames>0&&m.durationMs>0)m.fps=frames*1000f/m.durationMs;
            }
        }catch(Exception e){android.util.Log.w("JarTools","Metadata retriever gagal: "+e);}
        finally{try{r.release();}catch(Exception ignored){}}
        android.media.MediaExtractor ex=new android.media.MediaExtractor();
        try{
            if(uri!=null)ex.setDataSource(this,uri,null);else ex.setDataSource(file.getAbsolutePath());
            for(int i=0;i<ex.getTrackCount();i++){
                android.media.MediaFormat f=ex.getTrackFormat(i);String mime=f.getString(android.media.MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("video/")){
                    m.codec=codecLabel(mime);
                    if(m.fps<=0&&f.containsKey(android.media.MediaFormat.KEY_FRAME_RATE)){
                        try{m.fps=f.getInteger(android.media.MediaFormat.KEY_FRAME_RATE);}catch(Exception e1){try{m.fps=f.getFloat(android.media.MediaFormat.KEY_FRAME_RATE);}catch(Exception e2){}}
                    }
                    if(m.fps<=0){
                        try{
                            ex.selectTrack(i);long minT=Long.MAX_VALUE,maxT=Long.MIN_VALUE;int cnt=0;
                            while(cnt<1500){long ts=ex.getSampleTime();if(ts<0)break;if(ts<minT)minT=ts;if(ts>maxT)maxT=ts;cnt++;if(!ex.advance())break;}
                            if(cnt>=3&&maxT>minT)m.fps=snapFps((cnt-1)*1000000f/(maxT-minT));
                        }catch(Exception e3){}
                    }
                    break;
                }
            }
        }catch(Exception e){android.util.Log.w("JarTools","MediaExtractor gagal: "+e);}
        finally{try{ex.release();}catch(Exception ignored){}}
        if(file!=null)m.size=file.length();
        if(m.bitrate<=0&&m.durationMs>0&&m.size>0)m.bitrate=m.size*8000L/m.durationMs;
        return m;
    }

    private String codecLabel(String c){
        if(c==null||c.isEmpty()||c.equals("none"))return "-";
        String l=c.toLowerCase(Locale.US);
        if(l.contains("avc")||l.startsWith("h264"))return "H.264 (AVC)";
        if(l.contains("hevc")||l.startsWith("h265")||l.contains("bytevc1")||l.startsWith("hvc1")||l.startsWith("hev1"))return "H.265 (HEVC)";
        if(l.contains("av01")||l.contains("av1"))return "AV1";
        if(l.contains("vp9")||l.contains("vp09"))return "VP9";
        if(l.contains("vp8"))return "VP8";
        if(l.contains("mp4v"))return "MPEG-4";
        return c;
    }
    private String fmtRes(int w,int h){return w>0&&h>0?w+" × "+h:"-";}
    private String fmtFps(float f){if(f<=0)return "-";return Math.abs(f-Math.round(f))<0.05f?Math.round(f)+" fps":String.format(Locale.US,"%.2f fps",f);}
    private String fmtBitrate(long bps){if(bps<=0)return "-";return bps>=1000000?String.format(Locale.US,"%.2f Mbps",bps/1000000.0):(bps/1000)+" kbps";}
    private String fmtDur(long ms){if(ms<=0)return "-";long s=ms/1000;return s>=3600?String.format(Locale.US,"%d:%02d:%02d",s/3600,(s/60)%60,s%60):String.format(Locale.US,"%d:%02d",s/60,s%60);}
    private String fmtDate(String d){return d!=null&&d.length()==8?d.substring(6,8)+"-"+d.substring(4,6)+"-"+d.substring(0,4):"-";}
    private String ratioLabel(int w,int h){
        if(w<=0||h<=0)return "-";
        double r=(double)w/h;double[] vals={16.0/9,9.0/16,4.0/3,3.0/4,1.0,4.0/5,5.0/4,21.0/9,9.0/21,3.0/2,2.0/3};
        String[] names={"16:9","9:16","4:3","3:4","1:1","4:5","5:4","21:9","9:21","3:2","2:3"};
        for(int i=0;i<vals.length;i++)if(Math.abs(r-vals[i])/vals[i]<0.02)return names[i];
        return r>=1?String.format(Locale.US,"%.2f:1",r):String.format(Locale.US,"1:%.2f",1/r);
    }

    // ───────────────────────── UI building blocks ─────────────────────────
    private GradientDrawable rounded(int color,int radiusDp){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radiusDp));return d;}
    private GradientDrawable framed(int color,int radiusDp,int stroke){GradientDrawable d=rounded(color,radiusDp);d.setStroke(dp(1),stroke);return d;}
    private GradientDrawable gradient(int radiusDp){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{PINK,RED});d.setCornerRadius(dp(radiusDp));return d;}
    private void gradientText(TextView t){float w=t.getPaint().measureText(t.getText().toString());t.getPaint().setShader(new android.graphics.LinearGradient(0,0,Math.max(w,1f),0,new int[]{PINK,RED},null,android.graphics.Shader.TileMode.CLAMP));}

    private View iconTile(int icon,int tint,int bgColor,int sizeDp){
        FrameLayout f=new FrameLayout(this);f.setBackground(rounded(bgColor,12));
        ImageView iv=new ImageView(this);iv.setImageResource(icon);iv.setColorFilter(bgColor==TILE?TILE_ICON:tint);
        f.addView(iv,new FrameLayout.LayoutParams(dp(sizeDp/2),dp(sizeDp/2),Gravity.CENTER));return f;
    }

    private LinearLayout pill(String label,int icon,boolean filled){
        LinearLayout b=new LinearLayout(this);b.setOrientation(LinearLayout.HORIZONTAL);b.setGravity(Gravity.CENTER);b.setPadding(dp(16),0,dp(16),0);b.setMinimumHeight(dp(52));
        GradientDrawable bg=filled?gradient(16):rounded(SURFACE2,16);if(!filled)bg.setStroke(dp(1),PINK);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),bg,null));b.setClickable(true);b.setFocusable(true);
        if(icon!=0){ImageView iv=new ImageView(this);iv.setImageResource(icon);iv.setColorFilter(filled?WHITE:ACCENT);b.addView(iv,new LinearLayout.LayoutParams(dp(20),dp(20)));}
        TextView t=text(label,15,WHITE,true);t.setPadding(icon!=0?dp(10):0,0,0,0);b.addView(t);
        return b;
    }
    private void setPillText(LinearLayout b,String s){if(b==null)return;View v=b.getChildAt(b.getChildCount()-1);if(v instanceof TextView)((TextView)v).setText(s);}
    private void setPillEnabled(View b,boolean on){if(b==null)return;b.setEnabled(on);b.setClickable(on);b.setAlpha(on?1f:.5f);}

    private LinearProgressIndicator newIndicator(){
        LinearProgressIndicator p=new LinearProgressIndicator(this);p.setMax(100);p.setIndicatorColor(PINK);p.setTrackColor(TRACK);p.setTrackThickness(dp(8));p.setTrackCornerRadius(dp(4));
        return p;
    }

    private View metaGrid(String[][] items,int cols){
        LinearLayout g=column();LinearLayout row=null;
        for(int i=0;i<items.length;i++){
            if(i%cols==0){row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);g.addView(row,lp(-1,-2,i==0?0:dp(8)));}
            LinearLayout cell=column();cell.setPadding(dp(14),dp(12),dp(14),dp(12));cell.setBackground(framed(SURFACE,16,STROKE));
            cell.addView(text(items[i][0],10,MUTED,true));
            TextView v=text(items[i][1],14,WHITE,true);v.setMaxLines(2);v.setEllipsize(android.text.TextUtils.TruncateAt.END);cell.addView(v,lp(-1,-2,dp(3)));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(i%cols==0?0:dp(4),0,i%cols==cols-1?0:dp(4),0);
            row.addView(cell,p);
        }
        int rem=items.length%cols;
        if(rem!=0&&row!=null){for(int k=rem;k<cols;k++){View sp=new View(this);row.addView(sp,new LinearLayout.LayoutParams(0,1,1));}}
        return g;
    }

    private Spinner spinner(String[] values){
        Spinner s=new Spinner(this);
        ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,values){
            @Override public View getView(int p,View c,ViewGroup g){View v=super.getView(p,c,g);if(v instanceof TextView){((TextView)v).setTextColor(WHITE);((TextView)v).setTextSize(14);}return v;}
            @Override public View getDropDownView(int p,View c,ViewGroup g){View v=super.getDropDownView(p,c,g);if(v instanceof TextView){((TextView)v).setTextColor(WHITE);((TextView)v).setPadding(dp(16),dp(12),dp(16),dp(12));}v.setBackgroundColor(SURFACE);return v;}
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setPopupBackgroundDrawable(rounded(SURFACE,12));return s;
    }
    private void fieldTo(LinearLayout parent,String label,Spinner s){
        parent.addView(text(label,11,MUTED,true),lp(-1,-2,dp(14)));
        FrameLayout f=new FrameLayout(this);f.setBackground(framed(SURFACE2,14,STROKE));
        s.setBackground(null);s.setPadding(dp(10),dp(6),dp(34),dp(6));
        f.addView(s,new FrameLayout.LayoutParams(-1,dp(50)));
        ImageView ar=new ImageView(this);ar.setImageResource(R.drawable.ic_chevron);ar.setRotation(90);ar.setColorFilter(MUTED);
        FrameLayout.LayoutParams ap=new FrameLayout.LayoutParams(dp(18),dp(18),Gravity.END|Gravity.CENTER_VERTICAL);ap.setMargins(0,0,dp(14),0);f.addView(ar,ap);
        parent.addView(f,lp(-1,-2,dp(6)));
    }

    private MaterialCardView panel(int color,int stroke,int radius){MaterialCardView c=new MaterialCardView(this);c.setCardBackgroundColor(color);c.setStrokeColor(stroke);c.setStrokeWidth(dp(1));c.setRadius(dp(Math.min(radius,16)));c.setCardElevation(0f);c.setUseCompatPadding(false);return c;}
    private TextView section(String s){TextView t=text(s,12,PINK,true);t.setLetterSpacing(.08f);return t;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout.LayoutParams lp(int w,int h,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);p.topMargin=top;return p;}
    private void add(View v){if(v.getLayoutParams()!=null)content.addView(v);else content.addView(v,lp(-1,-2,0));}
    private void add(View v,int width,int top){content.addView(v,lp(width<=0?-1:width,-2,top));}
    private View space(int h){View v=new View(this);v.setLayoutParams(new LinearLayout.LayoutParams(1,dp(h)));return v;}
    private int dp(int n){return(int)(n*getResources().getDisplayMetrics().density+.5f);}

    // ───────────────────────── Engine & penyimpanan (dipertahankan) ─────────────────────────
    private File findFfmpegBinary(){
        File nativeDir=new File(getApplicationInfo().nativeLibraryDir);
        String[] nativeNames={"libffmpeg.so","ffmpeg"};
        for(String n:nativeNames){File f=new File(nativeDir,n);if(f.isFile()&&f.canExecute())return f;}
        File[] roots={new File(getFilesDir(),"youtubedl-android"),new File(getNoBackupFilesDir(),"youtubedl-android")};
        String[] candidates={"packages/ffmpeg/bin/ffmpeg","packages/ffmpeg/ffmpeg","ffmpeg/bin/ffmpeg"};
        for(File base:roots){
            for(String relative:candidates){File f=new File(base,relative);if(f.isFile()&&f.canExecute()){return f;}if(f.isFile()){f.setReadable(true,false);f.setExecutable(true,false);if(f.canExecute())return f;}}
            File found=findNamedFile(base,"ffmpeg",0);if(found!=null){found.setReadable(true,false);found.setExecutable(true,false);if(found.canExecute())return found;}
        }
        return null;
    }
    private boolean probeFfmpeg(File binary){
        ffmpegError="";if(binary==null){ffmpegError="Binary FFmpeg tidak ditemukan";return false;}if(!binary.isFile()){ffmpegError="Bukan file: "+binary;return false;}
        try{
            ProcessBuilder probePb=new ProcessBuilder(binary.getAbsolutePath(),"-version").redirectErrorStream(true);applyFfmpegEnv(probePb,binary);java.lang.Process p=probePb.start();
            p.getOutputStream().close();
            BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()));
            String first=r.readLine();boolean valid=first!=null&&first.toLowerCase(Locale.US).startsWith("ffmpeg version");if(!valid)ffmpegError="Output probe: "+(first==null?"kosong":first);
            boolean exited=p.waitFor(5,java.util.concurrent.TimeUnit.SECONDS);
            if(!exited){p.destroyForcibly();ffmpegError="Probe timeout";return false;}
            int code=p.exitValue();if(valid&&code!=0)android.util.Log.w("JarTools","FFmpeg -version exit="+code);if(!valid&&ffmpegError.isEmpty())ffmpegError="exit="+code+" bin="+binary.getName();return valid;
        }catch(Exception e){ffmpegError=safeMessage(e);android.util.Log.e("JarTools","FFmpeg probe failed: "+binary,e);return false;}
    }
    private void collectSoDirs(File dir,int depth,java.util.Set<String> out){
        if(dir==null||!dir.isDirectory()||depth>8)return;File[] fs=dir.listFiles();if(fs==null)return;
        for(File f:fs){if(f.isDirectory())collectSoDirs(f,depth+1,out);else if(f.getName().contains(".so"))out.add(dir.getAbsolutePath());}
    }
    private void applyFfmpegEnv(ProcessBuilder pb,File binary){
        StringBuilder ld=new StringBuilder(getApplicationInfo().nativeLibraryDir);
        File usr=binary.getParentFile()==null?null:binary.getParentFile().getParentFile();
        if(usr!=null){File l=new File(usr,"lib");if(l.isDirectory())ld.append(":").append(l.getAbsolutePath());}
        File pkg=new File(getNoBackupFilesDir(),"youtubedl-android/packages/ffmpeg/usr/lib");if(pkg.isDirectory())ld.append(":").append(pkg.getAbsolutePath());
        java.util.LinkedHashSet<String> dirs=new java.util.LinkedHashSet<>();
        collectSoDirs(new File(getNoBackupFilesDir(),"youtubedl-android"),0,dirs);collectSoDirs(new File(getFilesDir(),"youtubedl-android"),0,dirs);
        for(String d:dirs)ld.append(":").append(d);
        String old=pb.environment().get("LD_LIBRARY_PATH");if(old!=null&&!old.isEmpty())ld.append(":").append(old);
        pb.environment().put("LD_LIBRARY_PATH",ld.toString());
    }
    private File findNamedFile(File dir,String name,int depth){
        if(dir==null||!dir.exists()||depth>7)return null;File[] files=dir.listFiles();if(files==null)return null;
        for(File f:files){if(f.isFile()&&f.getName().equals(name))return f;if(f.isDirectory()){File found=findNamedFile(f,name,depth+1);if(found!=null)return found;}}return null;
    }
    private void updateYtDlpNightly(LinearLayout button){
        if(updatingYtdlp){toast("Update sedang berjalan.");return;}
        updatingYtdlp=true;setPillEnabled(button,false);setPillText(button,"Memperbarui…");
        worker.execute(()->{
            try{
                Object status=YoutubeDL.getInstance().updateYoutubeDL(this,YoutubeDL.UpdateChannel._NIGHTLY);
                String version=YoutubeDL.getInstance().versionName(this);
                runOnUiThread(()->{updatingYtdlp=false;setPillEnabled(button,true);setPillText(button,"Perbarui yt-dlp");toast("yt-dlp: "+status+" · "+version);});
            }catch(Exception e){String message=safeMessage(e);android.util.Log.e("JarTools","yt-dlp nightly update failed",e);runOnUiThread(()->{updatingYtdlp=false;setPillEnabled(button,true);setPillText(button,"Perbarui yt-dlp");toast("Update gagal: "+message);});}
        });
    }
    // res = sisi pendek (1080p => 1080x1920 untuk video potret, 1920x1080 untuk lanskap).
    // 0 = SDR, 6 = HDR10 (PQ), 7 = HLG
    private int hdrTransfer(Uri uri){
        android.media.MediaExtractor ex=new android.media.MediaExtractor();
        try{
            ex.setDataSource(this,uri,null);
            for(int i=0;i<ex.getTrackCount();i++){
                android.media.MediaFormat f=ex.getTrackFormat(i);String mime=f.getString(android.media.MediaFormat.KEY_MIME);
                if(mime!=null&&mime.startsWith("video/")&&f.containsKey(android.media.MediaFormat.KEY_COLOR_TRANSFER)){int t=f.getInteger(android.media.MediaFormat.KEY_COLOR_TRANSFER);return(t==6||t==7)?t:0;}
            }
        }catch(Throwable e){}finally{try{ex.release();}catch(Throwable e2){}}
        return 0;
    }

    private String buildVideoFilter(int res,String ratio,int srcW,int srcH){
        if(res<=0&&"original".equals(ratio))return null;
        if("original".equals(ratio)){
            if(srcW<=0||srcH<=0)return "scale=-2:"+res+":flags=lanczos,setsar=1";
            boolean portrait=srcH>srcW;
            double ar=portrait?(double)srcH/srcW:(double)srcW/srcH;
            int shortSide=res,longSide=(int)Math.round(shortSide*ar);
            double std=16.0/9;
            if(Math.abs(ar-std)/std<=0.02)longSide=(int)Math.round(shortSide*std); // hampir 16:9 (mis. 1088x1920) => tepat 1080x1920
            shortSide=(shortSide/2)*2;longSide=(longSide/2)*2;
            int w=portrait?shortSide:longSide,h=portrait?longSide:shortSide;
            return "scale="+w+":"+h+":flags=lanczos,setsar=1";
        }
        String[] parts=ratio.split(":");double rw=Double.parseDouble(parts[0]),rh=Double.parseDouble(parts[1]);
        if(res<=0){
            String w="trunc((ih*"+rw+"/"+rh+")/2)*2";
            return "scale="+w+":ih:force_original_aspect_ratio=increase:flags=lanczos,crop="+w+":ih,setsar=1";
        }
        int w,h;
        if(rw<rh){w=res;h=(int)Math.round(res*rh/rw);}else{h=res;w=(int)Math.round(res*rw/rh);}
        w=(w/2)*2;h=(h/2)*2;
        return "scale="+w+":"+h+":force_original_aspect_ratio=increase:flags=lanczos,crop="+w+":"+h+",setsar=1";
    }
    private boolean validTikTokUrl(String url){return (url.startsWith("https://")||url.startsWith("http://"))&&url.toLowerCase(Locale.US).contains("tiktok.com");}
    private Uri saveAudioToMusic(File file,String name,String folder)throws IOException{
        ContentValues values=new ContentValues();values.put(MediaStore.Audio.Media.DISPLAY_NAME,name);values.put(MediaStore.Audio.Media.MIME_TYPE,"audio/mpeg");
        if(Build.VERSION.SDK_INT>=29){values.put(MediaStore.Audio.Media.RELATIVE_PATH,folder);values.put(MediaStore.Audio.Media.IS_PENDING,1);}
        Uri dest=getContentResolver().insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,values);if(dest==null)throw new IOException("Tidak bisa membuat file Music");
        try{try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(dest)){if(out==null)throw new IOException("Output audio tidak tersedia");copy(in,out);}
            if(Build.VERSION.SDK_INT>=29){ContentValues done=new ContentValues();done.put(MediaStore.Audio.Media.IS_PENDING,0);getContentResolver().update(dest,done,null,null);}return dest;
        }catch(Exception e){getContentResolver().delete(dest,null,null);if(e instanceof IOException)throw (IOException)e;throw new IOException(e);}
    }
    private File findNewestExtension(File dir,Set<String> old,String extension){File[] files=dir.listFiles();File newest=null;if(files!=null)for(File f:files)if(f.isFile()&&!old.contains(f.getName())&&!f.getName().endsWith(".part")&&f.getName().toLowerCase(Locale.US).endsWith(extension)&&(newest==null||f.lastModified()>newest.lastModified()))newest=f;return newest;}
    private File findNewestFile(File dir,Set<String> old){File[] files=dir.listFiles();File newest=null;if(files!=null)for(File f:files)if(f.isFile()&&!old.contains(f.getName())&&!f.getName().endsWith(".part")&&(newest==null||f.lastModified()>newest.lastModified()))newest=f;return newest;}
    private Uri saveVideoToGallery(File file,String name,String folder)throws IOException{
        ContentValues values=new ContentValues();values.put(MediaStore.Video.Media.DISPLAY_NAME,name);values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
        if(Build.VERSION.SDK_INT>=29){values.put(MediaStore.Video.Media.RELATIVE_PATH,folder);values.put(MediaStore.Video.Media.IS_PENDING,1);}
        Uri dest=getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);if(dest==null)throw new IOException("Tidak bisa membuat file galeri");
        try{try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(dest)){if(out==null)throw new IOException("Output galeri tidak tersedia");copy(in,out);}
            if(Build.VERSION.SDK_INT>=29){ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);getContentResolver().update(dest,done,null,null);}return dest;
        }catch(Exception e){getContentResolver().delete(dest,null,null);if(e instanceof IOException)throw (IOException)e;throw new IOException(e);}
    }
    private String orDash(String s){return s==null||s.isEmpty()?"-":s;}
    private String formatBytes(long n){if(n<=0)return"—";String[]u={"B","KB","MB","GB"};int i=(int)(Math.log(n)/Math.log(1024));i=Math.max(0,Math.min(i,3));return String.format(Locale.US,"%.1f %s",n/Math.pow(1024,i),u[i]);}
    private String safeMessage(Throwable e){
        String m=e.getMessage();if(m==null||m.trim().isEmpty())m=e.getClass().getSimpleName();
        String err=null;
        for(String ln:m.split("\n")){String t=ln.trim();if(t.startsWith("ERROR:"))err=t.substring(6).trim();}
        if(err!=null&&!err.isEmpty())m=err;
        String low=m.toLowerCase(Locale.US);
        if(low.contains("unsupported url")){
            if(low.contains("/photo/"))return "Link ini adalah postingan foto/slideshow TikTok. Downloader hanya mendukung video.";
            return "Link tidak didukung oleh engine yang tersedia saat ini.";
        }
        if(low.contains("log in for access")||low.contains("comfortable for some audiences")||low.contains("login required")||low.contains("--cookies"))
            return "Konten ini dibatasi: perlu login atau verifikasi usia, jadi tidak bisa diunduh tanpa akun.";
        if(low.contains("private video")||low.contains("this video is private"))return "Video bersifat privat.";
        if(low.contains("video unavailable")||low.contains("has been removed")||low.contains("not available"))return "Video tidak tersedia atau sudah dihapus.";
        if(low.contains("no impersonate target")||low.contains("curl_cffi"))
            return "Runtime browser impersonation belum tersedia. Library Android saat ini belum membundel curl_cffi.";
        if(low.contains("unable to extract webpage")||low.contains("webpage video data"))
            return "TikTok mengubah proteksi halaman. Runtime yt-dlp perlu diperbarui; coba lagi setelah runtime diperbarui.";
        if(low.contains("403")||low.contains("forbidden"))return "Akses ditolak oleh server (403). Coba tautan publik lain atau periksa pembatasan TikTok.";
        if(low.contains("timed out")||low.contains("timeout"))return "Koneksi terlalu lama. Periksa internet lalu coba lagi.";
        if(low.contains("network")||low.contains("connection"))return "Koneksi internet bermasalah. Periksa jaringan lalu coba lagi.";
        if(m.length()>220)m=m.substring(0,220)+"…";return m;
    }
    private void copy(InputStream in,OutputStream out)throws IOException{byte[]b=new byte[64*1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);out.flush();}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}

    @Override protected void onDestroy(){new File(getCacheDir(),"ig_run_cookies.txt").delete();if(ffmpegProcess!=null)ffmpegProcess.destroy();try{if(downloading)YoutubeDL.getInstance().destroyProcessById(downloadProcessId);if(audioDownloading)YoutubeDL.getInstance().destroyProcessById(audioProcessId);}catch(Exception ignored){}compDialog.dismiss();upDialog.dismiss();handler.removeCallbacksAndMessages(null);new File(getCacheDir(),"ig_run_cookies.txt").delete();worker.shutdownNow();super.onDestroy();}
}
