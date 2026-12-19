package app.jadepool.shiju;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;
import org.json.*;

public class Main extends Activity {
    static final String DRIVE="com.google.android.apps.docs";
    static final String[] files={"feed","posts","decision"};
    final ExecutorService io=Executors.newSingleThreadExecutor();
    WebView page;
    SharedPreferences prefs;
    boolean ready, busy;
    volatile boolean checking;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs=getSharedPreferences("sync",0);
        if(prefs.contains("shiju.update"))prefs.edit().remove("shiju.update").remove("checked").apply();
        page=new WebView(this);
        FrameLayout root=new FrameLayout(this);
        root.addView(page);
        if(Build.VERSION.SDK_INT>=30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,i)->{
                android.graphics.Insets s=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.ime()|WindowInsets.Type.displayCutout());
                v.setPadding(s.left,s.top,s.right,s.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        setContentView(root);
        WebSettings w=page.getSettings();
        w.setAllowFileAccess(false); w.setAllowContentAccess(false);
        w.setJavaScriptEnabled(true); w.setDomStorageEnabled(true);
        page.addJavascriptInterface(new Bridge(),"Phone");
        page.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
            public void onPageFinished(WebView v,String url){
                ready=true; deliver(); refresh(); Updates.check(Main.this,false);
            }
        });
        try {
            page.loadDataWithBaseURL("https://shiju.invalid/",read(getAssets().open("index.html")),"text/html","utf-8",null);
        } catch(IOException e){throw new IllegalStateException(e);}
    }

    void deliver(){
        Intent i=getIntent();
        if(Intent.ACTION_SEND.equals(i.getAction())){
            CharSequence text=i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            Parcelable stream=i.getParcelableExtra(Intent.EXTRA_STREAM);
            i.removeExtra(Intent.EXTRA_STREAM);i.removeExtra(Intent.EXTRA_TEXT);
            if(stream instanceof Uri && "content".equals(((Uri)stream).getScheme())){
                io.execute(()->{
                    try{
                        JSONObject feed=new JSONObject(read(getContentResolver().openInputStream((Uri)stream)));
                        if(!"feed".equals(feed.getString("type")))throw new IOException();
                        call("paste",feed.getJSONArray("rows").toString());
                    }catch(Exception e){Updates.note(this,"请选择 01-评论.txt，或粘贴拾句链接");}
                });
            }else if(text!=null)call("paste",text.toString());
        }
        if(getIntent().getBooleanExtra("posts",false)){call("goPosts","");getIntent().removeExtra("posts");}
    }
    @Override protected void onNewIntent(Intent i){
        super.onNewIntent(i);setIntent(i);if(ready)deliver();
    }
    @Override protected void onResume(){super.onResume(); if(ready){call("resume","");refresh();Updates.check(this,false);}}
    @Override protected void onDestroy(){io.shutdown();page.destroy();super.onDestroy();}
    @Override public void onBackPressed(){
        page.evaluateJavascript("back()",r->{if(!"true".equals(r))moveTaskToBack(true);});
    }
    void call(String op,String data){
        runOnUiThread(()->{if(!isDestroyed())page.evaluateJavascript("receive("+JSONObject.quote(op)+","+JSONObject.quote(data)+")",null);});
    }
    static String read(InputStream input)throws IOException{
        if(input==null)throw new IOException();
        try(InputStream in=input;ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] b=new byte[8192];int n;
            while((n=in.read(b))!=-1){
                if(bytes.size()+n>2*1024*1024)throw new IOException();
                bytes.write(b,0,n);
            }
            return bytes.toString("UTF-8");
        }
    }
    static JSONObject load(Context c,String uri,String type)throws Exception{
        if(uri==null)throw new IOException();
        JSONObject obj=new JSONObject(read(c.getContentResolver().openInputStream(Uri.parse(uri))));
        if(!type.equals(obj.getString("type")))throw new IOException();
        return obj;
    }
    void refresh(){
        if(busy)return;
        busy=true;
        io.execute(()->{
            String failed="";
            for(String f:files){
                String uri=prefs.getString(f,null);
                if(uri==null)continue;
                try{call(f,load(this,uri,f).toString());}
                catch(Exception e){failed+=" "+(f.equals("feed")?"评论":f.equals("posts")?"主帖":"选择");}
            }
            String result=failed;
            runOnUiThread(()->{busy=false;call("done",result);});
        });
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==Updates.INSTALL_SETTINGS){Updates.install(this,false);return;}
        if(code!=8||result!=RESULT_OK||data==null)return;
        ClipData clip=data.getClipData();
        io.execute(()->{
            int n=0; boolean local=false;
            for(int i=0;i<(clip==null?1:Math.min(3,clip.getItemCount()));i++)try{
                Uri uri=clip==null?data.getData():clip.getItemAt(i).getUri();
                if(!"content".equals(uri.getScheme()))continue;
                android.content.pm.ProviderInfo provider=getPackageManager().resolveContentProvider(uri.getAuthority(),0);
                if(provider==null||!DRIVE.equals(provider.packageName)){local=true;continue;}
                String f=new JSONObject(read(getContentResolver().openInputStream(uri))).getString("type");
                if(!java.util.Arrays.asList(files).contains(f))continue;
                int mode=f.equals("decision")?3:1;
                getContentResolver().takePersistableUriPermission(uri,mode);
                String prev=prefs.getString(f,null);
                prefs.edit().putString(f,uri.toString()).apply();n++;
                if(prev!=null&&!prev.equals(uri.toString()))try{
                    getContentResolver().releasePersistableUriPermission(Uri.parse(prev),mode);
                }catch(Exception ignored){}
            }catch(Exception ignored){}
            int count=n;boolean warn=local;
            runOnUiThread(()->{call("bound",""+count);if(warn)Updates.note(this,"未连接本地副本。请从侧栏选择 Google Drive 原文件"); refresh();});
        });
    }
    class Bridge {
        @JavascriptInterface public void update(){runOnUiThread(()->Updates.check(Main.this,true));}
        @JavascriptInterface public void sync(){runOnUiThread(Main.this::refresh);}
        @JavascriptInterface public String linked(){
            String keys="";
            for(String f:files)if(prefs.contains(f))keys+=f+" ";
            return keys;
        }
        @JavascriptInterface public boolean hasDrive(){return getPackageManager().getLaunchIntentForPackage(DRIVE)!=null;}
        @JavascriptInterface public void drive(){
            runOnUiThread(()->{
                Intent app=getPackageManager().getLaunchIntentForPackage(DRIVE);
                try{startActivity(app!=null?app:new Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+DRIVE)));}
                catch(ActivityNotFoundException e){Updates.note(Main.this,"请在应用商店搜索 Google Drive");}
            });
        }
        @JavascriptInterface public void bind(){
            runOnUiThread(()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
                .addFlags(3|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),8);}
                catch(ActivityNotFoundException e){Updates.note(Main.this,"系统文件选择器不可用，请分享拾句链接导入");}
            });
        }
        @JavascriptInterface public void notifyPosts(){
            runOnUiThread(()->{
                if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},2);
                getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(1,new ComponentName(Main.this,Check.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60000L).build());
                call("tip","已申请系统提醒，时效以 Dot 通知为准");
            });
        }
        @JavascriptInterface public void decide(String json){
            io.execute(()->{
                try{
                    JSONObject d=new JSONObject(json);
                    String uri=prefs.getString("decision",null);
                    load(Main.this,uri,"decision");
                    JSONObject r=load(Main.this,prefs.getString("posts",null),"posts").getJSONArray("rounds").getJSONObject(0);
                    long now=System.currentTimeMillis();
                    if(!d.getString("round").equals(r.getString("id"))||!"open".equals(r.getString("state"))||now>=r.getLong("until")){
                        call("error","本轮已变化或已截止，请刷新");return;
                    }
                    d.put("type","decision").put("at",now);
                    try(OutputStream out=getContentResolver().openOutputStream(Uri.parse(uri),"wt")){
                        out.write(d.toString().getBytes("UTF-8"));
                    }
                    JSONObject saved=load(Main.this,uri,"decision");
                    if(saved.getLong("at")!=now || !saved.getString("round").equals(d.getString("round")))throw new IOException();
                    call("saved",saved.toString());
                }catch(Exception e){call("error","选择未确认，请检查 03 文件的写入权限");}
            });
        }
        @JavascriptInterface public void open(String url){
            if(!url.matches("https://x\\.com/(intent/tweet\\?.+|[A-Za-z0-9_]{1,15}/status/[0-9]{10,20})"))return;
            runOnUiThread(()->{
                Intent tab=new Intent(Intent.ACTION_VIEW,Uri.parse(url));
                String pkg=null;
                Intent service=new Intent("android.support.customtabs.action.CustomTabsService");
                ResolveInfo def=getPackageManager().resolveActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.org")),0);
                for(ResolveInfo i:getPackageManager().queryIntentServices(service,0)){
                    String p=i.serviceInfo.packageName;
                    if(pkg==null||p.equals("com.android.chrome"))pkg=p;
                    if(def!=null&&def.activityInfo!=null&&def.activityInfo.packageName.equals(p)){pkg=p;break;}
                }
                if(pkg==null && def!=null && def.activityInfo!=null && !"android".equals(def.activityInfo.packageName))
                    pkg=def.activityInfo.packageName;
                if(pkg==null){call("error","请先设置默认浏览器，如 Chrome");return;}
                Bundle extras=new Bundle();extras.putBinder("android.support.customtabs.extra.SESSION",null);
                tab.setPackage(pkg).putExtras(extras).putExtra("androidx.browser.customtabs.extra.INITIAL_ACTIVITY_HEIGHT_PX",
                    (int)(getResources().getDisplayMetrics().heightPixels*.70));
                try{startActivity(tab); call("opened",url);}catch(Exception e){call("error","浏览器未能打开，请检查默认浏览器");}
            });
        }
    }
}
