package com.jartools.app;

import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Debug;
import android.widget.Toast;
import java.security.MessageDigest;

/** Pemeriksaan keaslian saat aplikasi dibuka: debugger terpasang, mode debuggable, dan tanda tangan APK.
 *  Build dengan -Pjt.harden=false (mode pengembangan) melewati semua pemeriksaan ini. */
final class SecurityGuard{
    private SecurityGuard(){}

    /** true bila aman dijalankan. */
    static boolean ok(Context c){
        if(!BuildConfig.HARDENED)return true;
        try{
            if(Debug.isDebuggerConnected()||Debug.waitingForDebugger())return false;
            if((c.getApplicationInfo().flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0)return false;
            String want=BuildConfig.CERT_SHA256;
            if(want==null||want.isEmpty())return true;   // tanpa sidik jari: pemeriksaan tanda tangan dilewati
            String have=certSha256(c);
            return !have.isEmpty()&&have.equalsIgnoreCase(want);
        }catch(Throwable t){return true;}
    }

    static void deny(Activity a){
        Toast.makeText(a,"Aplikasi tidak bisa dibuka: terdeteksi debugger atau tanda tangan tidak cocok. Pasang ulang dari sumber resmi.",Toast.LENGTH_LONG).show();
        a.finishAffinity();
    }

    private static String certSha256(Context c){
        try{
            PackageManager pm=c.getPackageManager();Signature[] sigs;
            if(Build.VERSION.SDK_INT>=28){
                PackageInfo pi=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
                if(pi.signingInfo==null)return "";
                sigs=pi.signingInfo.getApkContentsSigners();
            }else{
                PackageInfo pi=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
                sigs=pi.signatures;
            }
            if(sigs==null||sigs.length==0)return "";
            byte[] d=MessageDigest.getInstance("SHA-256").digest(sigs[0].toByteArray());
            StringBuilder sb=new StringBuilder();
            for(byte b:d)sb.append(String.format("%02x",b&0xff));
            return sb.toString();
        }catch(Throwable t){return "";}
    }
}
