package app.jadepool.shiju;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import androidx.core.content.FileProvider;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.Arrays;

public final class Updates extends FileProvider {
    static final String URL_APK = "https://github.com/Yaooch/Shiju/releases/latest/download/Shiju-Next.apk";
    static final int INSTALL_SETTINGS = 41;
    private static File apk(Context c,int version){
        return new File(c.getCacheDir(),"updates/Shiju-"+version+".apk");
    }
    static void cleanup(Context c,int installed){
        new File(c.getCacheDir(),"Shiju.apk").delete();
        File[] files=apk(c,installed).getParentFile().listFiles();
        if(files!=null)for(File f:files){
            String n=f.getName();
            if(n.matches("Shiju-[0-9]{1,10}[.]apk") && Long.parseLong(n.substring(6,n.length()-4))<=installed)f.delete();
        }
    }

    static void note(Main m,String text){
        m.runOnUiThread(()->Toast.makeText(m,text,Toast.LENGTH_LONG).show());
    }
    static void check(Main m,boolean manual){
        long now=System.currentTimeMillis();
        if(!manual && now-m.prefs.getLong("checked",0)<21600000)return;
        if(m.checking)return;
        m.checking=true;
        m.call("checking","1");
        new Thread(()->{
            HttpURLConnection h=null;
            File tmp=null;
            try{
                tmp=File.createTempFile("incoming-",".apk",m.getCacheDir());
                h=(HttpURLConnection)new URL(URL_APK).openConnection();
                h.setConnectTimeout(10000);h.setReadTimeout(30000);h.setUseCaches(false);h.setInstanceFollowRedirects(true);
                h.setRequestProperty("User-Agent","Shiju-Android");
                int code=h.getResponseCode();
                if(code!=200){
                    if(manual)note(m,code==404?"暂无新签名版本可下载":"GitHub "+code+" · 暂时无法下载更新");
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
                cleanup(m,local.versionCode);
                if(newer){
                    File target=apk(m,update.versionCode);
                    target.getParentFile().mkdirs();
                    if(!tmp.renameTo(target))throw new IOException();
                }
                m.runOnUiThread(()->{
                    if(m.isDestroyed())return;
                    m.prefs.edit().putLong("checked",now).apply();
                    if(!newer){if(manual)note(m,"当前已是最新版本 "+local.versionName);return;}
                    AlertDialog dialog=new AlertDialog.Builder(m).setTitle("拾句 "+local.versionName+" → "+update.versionName)
                        .setMessage("已验证安装包签名。现在更新？").setNegativeButton("稍后",null)
                        .setPositiveButton("更新",(d,i)->install(m,update.versionCode,true)).create();
                    showConfirmation(dialog);
                });
            }catch(SecurityException e){note(m,"更新包身份校验失败，已停止");}
            catch(Exception e){if(manual)note(m,"无法检查更新，请检查能否访问 GitHub");}
            finally{
                if(tmp!=null)tmp.delete();
                if(h!=null)h.disconnect();
                m.runOnUiThread(()->{m.checking=false;m.call("checking","");});
            }
        }).start();
    }

    static void showConfirmation(AlertDialog dialog){
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        // Ignore taps already in progress when the prompt appears.
        for(int id:new int[]{AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_POSITIVE}){
            Button b=dialog.getButton(id);
            b.setEnabled(false);
            b.postDelayed(()->b.setEnabled(true),500);
        }
    }

    static PackageInfo verify(Context c,File file)throws Exception{
        PackageManager pm=c.getPackageManager();
        PackageInfo local=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
        PackageInfo next=pm.getPackageArchiveInfo(file.getPath(),PackageManager.GET_SIGNATURES);
        if(next==null||!local.packageName.equals(next.packageName)||local.signatures==null||
            local.signatures.length==0||!Arrays.equals(local.signatures,next.signatures))throw new SecurityException();
        return next;
    }
    static void authorized(Main m){
        int version=m.prefs.getInt("pendingInstall",0);
        m.prefs.edit().remove("pendingInstall").apply();
        if(version>0)install(m,version,false);
    }
    static void install(Main m,int version,boolean ask){
        try{
            PackageManager pm=m.getPackageManager();
            if(!pm.canRequestPackageInstalls()){
                if(ask){
                    m.prefs.edit().putInt("pendingInstall",version).apply();
                    m.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:"+m.getPackageName())),INSTALL_SETTINGS);
                }
                else note(m,"已取消安装");
                return;
            }
            File file=apk(m,version);
            if(verify(m,file).versionCode!=version||version<=pm.getPackageInfo(m.getPackageName(),0).versionCode)
                throw new SecurityException();
            Uri uri=getUriForFile(m,m.getPackageName()+".updates",file);
            m.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(Exception e){note(m,"无法打开安装程序，请重新检查更新");}
    }
}
