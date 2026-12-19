package app.jadepool.shiju;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.Arrays;

public final class Updates extends ContentProvider {
    static final String URL_APK = "https://github.com/Yaooch/Shiju/releases/latest/download/Shiju.apk";
    static final Uri APK = Uri.parse("content://app.jadepool.shiju.updates/Shiju.apk");
    static final int INSTALL_SETTINGS = 41;
    private static File apk(Context c){return new File(c.getCacheDir(),"Shiju.apk");}

    // An unexported, read-only URI for a single verified package.
    public boolean onCreate(){return true;}
    public String getType(Uri u){return "application/vnd.android.package-archive";}
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!APK.equals(u)||!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(apk(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
    public int delete(Uri u,String s,String[] a){return 0;}

    static void note(Main m,String text){
        m.runOnUiThread(()->Toast.makeText(m,text,Toast.LENGTH_LONG).show());
    }
    static void check(Main m,boolean manual){
        long now=System.currentTimeMillis();
        if(!manual && now-m.prefs.getLong("checked",0)<21600000)return;
        if(m.checking){if(manual)note(m,"正在检查更新");return;}
        m.checking=true;
        if(manual)note(m,"正在检查更新");
        new Thread(()->{
            HttpURLConnection h=null;
            File tmp=new File(m.getCacheDir(),"incoming.apk");
            try{
                h=(HttpURLConnection)new URL(URL_APK).openConnection();
                h.setConnectTimeout(10000);h.setReadTimeout(30000);h.setUseCaches(false);h.setInstanceFollowRedirects(true);
                h.setRequestProperty("User-Agent","Shiju-Android");
                int code=h.getResponseCode();
                if(code!=200){
                    if(manual)note(m,"GitHub "+code+" · 暂时无法下载更新");
                    return;
                }
                try(InputStream in=h.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){
                    byte[] buf=new byte[8192]; int n,total=0;
                    while((n=in.read(buf))!=-1){
                        if((total+=n)>4*1024*1024)throw new IOException();
                        out.write(buf,0,n);
                    }
                }
                PackageInfo update=verify(m,tmp);
                PackageInfo local=m.getPackageManager().getPackageInfo(m.getPackageName(),0);
                boolean newer=update.versionCode>local.versionCode;
                if(m.isDestroyed())return;
                if(newer&&!tmp.renameTo(apk(m)))throw new IOException();
                m.runOnUiThread(()->{
                    if(m.isDestroyed())return;
                    m.prefs.edit().putLong("checked",now).apply();
                    if(!newer){if(manual)note(m,"当前已是最新版本 "+local.versionName);return;}
                    new AlertDialog.Builder(m).setTitle("拾句 "+update.versionName)
                        .setMessage("已验证安装包签名。现在更新？").setNegativeButton("稍后",null)
                        .setPositiveButton("更新",(d,i)->install(m,true)).show();
                });
            }catch(SecurityException e){note(m,"更新包身份校验失败，已停止");}
            catch(Exception e){if(manual)note(m,"无法检查更新，请检查能否访问 GitHub");}
            finally{tmp.delete();if(h!=null)h.disconnect();m.checking=false;}
        }).start();
    }

    static PackageInfo verify(Context c,File file)throws Exception{
        PackageManager pm=c.getPackageManager();
        PackageInfo local=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
        PackageInfo next=pm.getPackageArchiveInfo(file.getPath(),PackageManager.GET_SIGNATURES);
        if(next==null||!local.packageName.equals(next.packageName)||local.signatures==null||
            local.signatures.length==0||!Arrays.equals(local.signatures,next.signatures))throw new SecurityException();
        return next;
    }
    static void install(Main m,boolean ask){
        try{
            PackageManager pm=m.getPackageManager();
            if(!pm.canRequestPackageInstalls()){
                if(ask)m.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:"+m.getPackageName())),INSTALL_SETTINGS);
                else note(m,"已取消安装");
                return;
            }
            if(verify(m,apk(m)).versionCode<=pm.getPackageInfo(m.getPackageName(),0).versionCode)return;
            m.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(APK,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(Exception e){note(m,"无法打开安装程序，请重新检查更新");}
    }
}
