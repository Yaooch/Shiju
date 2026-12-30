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
import com.google.android.gms.auth.api.identity.*;

public class Main extends Activity {
    static final String[] files={"feed","posts","decision"};
    final ExecutorService io=Executors.newSingleThreadExecutor();
    WebView page;
    SharedPreferences prefs;
    boolean ready, busy, signingIn;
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
    void refresh(){
        if(busy||signingIn)return;
        busy=true;
        io.execute(()->{
            String failed="";
            try{
                Drive drive=new Drive(this,null);
                for(String f:files)if(prefs.contains(f)){
                    try{call(f,drive.load(f).toString());}
                    catch(SecurityException e){throw e;}
                    catch(Exception e){failed+=" "+(f.equals("feed")?"评论":f.equals("posts")?"主帖":"选择");}
                }
            }catch(Exception e){failed="授权";}
            String result=failed;
            runOnUiThread(()->{busy=false;call("done",result);});
        });
    }
    void login(AuthorizationResult granted){
        signingIn=true;
        call("login","正在连接 Google Drive…");
        io.execute(()->{
            try{
                AuthorizationResult r=granted==null?Drive.auth(this,true):granted;
                if(r.hasResolution()){
                    runOnUiThread(()->{
                        try{startIntentSenderForResult(r.getPendingIntent().getIntentSender(),42,null,0,0,0);}
                        catch(Exception e){loginDone("无法打开 Google 授权，请检查 Google Play 服务");}
                    });
                    return;
                }
                call("login","正在准备同步文件…");
                new Drive(this,r).connect(r);
                loginDone("");
            }catch(Exception e){
                loginDone(e instanceof IOException?"云盘连接失败，请检查网络和同步文件后重试":"连接失败，请检查 Google 授权和 Play 服务");
            }
        });
    }
    void loginDone(String error){
        runOnUiThread(()->{
            signingIn=false;
            call("login",error);
            if(error.isEmpty()){call("bound","3");refresh();}
        });
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==Updates.INSTALL_SETTINGS){Updates.authorized(this);return;}
        if(code==71||code==72){
            if(result!=RESULT_OK||data==null||data.getData()==null)return;
            Uri uri=data.getData();
            if(!"content".equals(uri.getScheme())||prefs.contains("google"))return;
            String kind=code==71?"feed":"posts";
            io.execute(()->{
                try{
                    JSONObject file=new JSONObject(read(getContentResolver().openInputStream(uri)));
                    file.getJSONArray(code==71?"rows":"rounds");
                    if(!kind.equals(file.getString("type")))throw new IOException();
                    getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    if(prefs.contains("google"))return;
                    String old=prefs.getString(kind,null);
                    prefs.edit().putString(kind,uri.toString()).apply();
                    if(old!=null&&!old.equals(uri.toString())&&old.startsWith("content://")){
                        try{getContentResolver().releasePersistableUriPermission(Uri.parse(old),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
                    }
                    call(kind,file.toString());
                    call("resume","");
                    call("tip",code==71?"已连接评论文件":"已连接主帖文件");
                }catch(Exception e){call("tip",code==71?"请选云盘中的 01-评论.txt":"请选云盘中的 02-主帖.txt");}
            });
            return;
        }
        if(code!=42)return;
        if(result!=RESULT_OK||data==null){loginDone("已取消授权");return;}
        try{login(Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data));}
        catch(Exception e){loginDone("Google 授权失败，请重试");}
    }
    final Publisher publisher=new Publisher(this);
    class Bridge {
        @JavascriptInterface public void connectBuffer(){runOnUiThread(publisher::setup);}
        @JavascriptInterface public String publishing(){return publisher.info();}
        @JavascriptInterface public void publish(String json){runOnUiThread(()->publisher.start(json));}
        @JavascriptInterface public void lookup(String ticket){runOnUiThread(()->publisher.lookup(ticket));}
        @JavascriptInterface public void update(){runOnUiThread(()->Updates.check(Main.this,true));}
        @JavascriptInterface public void sync(){runOnUiThread(Main.this::refresh);}
        @JavascriptInterface public String linked(){
            String keys="";
            for(String f:files)if(prefs.contains(f))keys+=f+" ";
            return keys;
        }
        @JavascriptInterface public boolean cloud(){return prefs.contains("google");}
        @JavascriptInterface public void bind(){runOnUiThread(()->{if(!signingIn)login(null);});}
        @JavascriptInterface public void pickReadOnly(boolean posts){
            runOnUiThread(()->{
                if(prefs.contains("google")||signingIn)return;
                try{
                    Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                    startActivityForResult(i,posts?72:71);
                }catch(Exception e){call("tip","未找到系统文件选择器");}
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
                    Drive drive=new Drive(Main.this,null);
                    JSONObject last=drive.load("decision");
                    if(d.getString("round").equals(last.optString("round"))&&last.has("direct")){
                        call("error","本轮已有选择，请刷新");return;
                    }
                    JSONObject r=drive.load("posts").getJSONArray("rounds").getJSONObject(0);
                    long now=System.currentTimeMillis();
                    if(!d.getString("round").equals(r.getString("id"))||!"open".equals(r.getString("state"))||now>=r.getLong("until")){
                        call("error","本轮已变化或已截止，请刷新");return;
                    }
                    d.put("type","decision").put("at",now);
                    drive.save(d);
                    JSONObject saved=drive.load("decision");
                    if(saved.getLong("at")!=now || !saved.getString("round").equals(d.getString("round")))throw new IOException();
                    call("saved",saved.toString());
                }catch(Exception e){call("error","选择未确认，请刷新并检查云盘授权");}
            });
        }
        @JavascriptInterface public void open(String url){
            if(!url.matches("https://x\\.com/(intent/tweet\\?.+|[A-Za-z0-9_]{1,15}/status/[0-9]{10,20})"))return;
            runOnUiThread(()->{
                Intent tab=new Intent(Intent.ACTION_VIEW,Uri.parse(url));
                boolean reply=url.startsWith("https://x.com/intent/tweet?");
                String pkg=null;
                Intent service=new Intent("android.support.customtabs.action.CustomTabsService");
                ResolveInfo def=getPackageManager().resolveActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.org")),0);
                for(ResolveInfo i:getPackageManager().queryIntentServices(service,0)){
                    String p=i.serviceInfo.packageName;
                    boolean preferred=def!=null&&def.activityInfo!=null&&def.activityInfo.packageName.equals(p);
                    if(pkg==null||preferred||p.equals("com.android.chrome"))pkg=p;
                    if(reply?p.equals("com.android.chrome"):preferred)break;
                }
                if(pkg==null && def!=null && def.activityInfo!=null && !"android".equals(def.activityInfo.packageName))
                    pkg=def.activityInfo.packageName;
                if(pkg==null){call("error","请先设置默认浏览器，如 Chrome");return;}
                Bundle extras=new Bundle();extras.putBinder("android.support.customtabs.extra.SESSION",null);
                tab.setPackage(pkg).putExtras(extras);
                try{
                    if(reply){
                        // Only retire our previous reply. Leave original links and login alone.
                        finishActivity(43);
                        tab.putExtra("androidx.browser.customtabs.extra.INITIAL_ACTIVITY_HEIGHT_PX",
                            Math.round(getResources().getDisplayMetrics().heightPixels*.6f));
                        tab.putExtra("androidx.browser.customtabs.extra.ACTIVITY_HEIGHT_RESIZE_BEHAVIOR",1);
                        startActivityForResult(tab,43);
                    }else startActivity(tab);
                    call("opened",url);
                }catch(ActivityNotFoundException|SecurityException e){
                    call("error","浏览器未能打开，请检查默认浏览器");
                }
            });
        }
    }
}
