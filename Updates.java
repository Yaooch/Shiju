package app.jadepool.shiju;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.security.keystore.*;
import android.text.InputType;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

// Only the native dialog handles the private repository token.
public final class Updates extends ContentProvider {
    static final String REPO = "Yaooch/Shiju";
    static final String URL_APK = "https://api.github.com/repos/"+REPO+"/contents/dist/Shiju.apk";
    static final String NEW_TOKEN = "https://github.com/settings/personal-access-tokens/new?name=Shiju-Android&target_name=Yaooch&contents=read&expires_in=365";
    static final Uri APK = Uri.parse("content://app.jadepool.shiju.updates/Shiju.apk");
    static final String KEY = "shiju.update";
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
    static void configure(Main m){
        EditText box=new EditText(m);
        box.setSingleLine();box.setHint("github_pat_…");
        box.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        box.setSaveEnabled(false);
        AlertDialog d=new AlertDialog.Builder(m).setTitle("GitHub 私有更新")
            .setMessage("创建细粒度令牌，选 Only select repositories → Shiju。只保留 Contents 只读和默认的 Metadata 只读。生成后粘贴到这里，令牌仅保存在手机上。")
            .setView(box).setPositiveButton("保存并检查",null).setNeutralButton("去创建",null)
            .setNegativeButton(m.prefs.contains(KEY)?"断开":"取消",(v,i)->{
                m.prefs.edit().remove(KEY).remove("checked").apply();
                m.updateEpoch++;
                m.call("updateStatus","");
            }).create();
        d.show();d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        d.getButton(-3).setOnClickListener(v->{
            try{m.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(NEW_TOKEN)));}
            catch(ActivityNotFoundException e){note(m,"请使用浏览器打开 GitHub 设置");}
        });
        d.getButton(-1).setOnClickListener(v->{
            String token=box.getText().toString().trim();
            if(!token.matches("github_pat_[A-Za-z0-9_]{20,240}")){box.setError("请输入细粒度令牌");return;}
            box.setText("");d.dismiss();m.updateEpoch++; check(m,true,token);
        });
    }
    static String secret(String input,boolean save)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(save&&!ks.containsAlias(KEY)){
            KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
            gen.generateKey();
        }
        Key key=ks.getKey(KEY,null);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        if(save){
            cipher.init(Cipher.ENCRYPT_MODE,key);
            return Base64.encodeToString(cipher.getIV(),2)+"."+Base64.encodeToString(cipher.doFinal(input.getBytes("UTF-8")),2);
        }
        String[] s=input.split("[.]");
        cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.decode(s[0],2)));
        return new String(cipher.doFinal(Base64.decode(s[1],2)),"UTF-8");
    }
    static void check(Main m,boolean manual,String fresh){
        String stored=m.prefs.getString(KEY,null);
        if(stored==null&&fresh==null){if(manual)configure(m);return;}
        long now=System.currentTimeMillis();
        if(!manual && now-m.prefs.getLong("checked",0)<21600000)return;
        if(m.checking){if(manual)note(m,"正在检查更新");return;}
        m.checking=true;
        int epoch=m.updateEpoch;
        if(manual)note(m,"正在检查 "+REPO);
        new Thread(()->{
            HttpURLConnection h=null;
            File tmp=new File(m.getCacheDir(),"incoming.apk");
            try{
                String token=fresh!=null?fresh:secret(stored,false);
                h=(HttpURLConnection)new URL(URL_APK).openConnection();
                h.setConnectTimeout(10000);h.setReadTimeout(15000);h.setUseCaches(false);h.setInstanceFollowRedirects(false);
                h.setRequestProperty("User-Agent","Shiju-Android");
                h.setRequestProperty("Accept","application/vnd.github.raw+json");
                h.setRequestProperty("Authorization","Bearer "+token);
                int code=h.getResponseCode();
                if(code!=200){
                    if(manual)note(m,"GitHub "+code+" · 请检查令牌、仓库权限和安装包");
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
                if(m.isDestroyed()||epoch!=m.updateEpoch)return;
                if(newer&&!tmp.renameTo(apk(m)))throw new IOException();
                String encrypted=fresh!=null?secret(token,true):stored;
                m.runOnUiThread(()->{
                    if(m.isDestroyed()||epoch!=m.updateEpoch)return;
                    m.prefs.edit().putString(KEY,encrypted).putLong("checked",now).apply();
                    m.call("updateStatus","");
                    if(!newer){if(manual)note(m,"当前已是最新版本 "+local.versionName);return;}
                    new AlertDialog.Builder(m).setTitle("拾句 "+update.versionName)
                        .setMessage("已验证安装包签名。现在更新？").setNegativeButton("稍后",null)
                        .setPositiveButton("更新",(d,i)->install(m,true)).show();
                });
            }catch(SecurityException e){note(m,"更新包身份校验失败，已停止");}
            catch(Exception e){if(manual)note(m,"无法检查更新，请检查网络或重新连接 GitHub");}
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
