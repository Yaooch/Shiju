package app.jadepool.shiju;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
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
    // Serialise writes and account changes. Reads never queue in front of a phone decision.
    final ExecutorService reads=Executors.newFixedThreadPool(7);
    final java.util.concurrent.atomic.AtomicLong reviewEpoch=new java.util.concurrent.atomic.AtomicLong();
    volatile Drive.Pair pair;
    int accountEpoch;
    WebView page;
    FrameLayout root;
    SharedPreferences prefs;
    boolean ready, busy, signingIn;
    volatile boolean checking;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs=getSharedPreferences("sync",0);
        if(prefs.contains("shiju.update"))prefs.edit().remove("shiju.update").remove("checked").apply();
        page=new WebView(this);
        root=new FrameLayout(this);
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
        applySystemBars();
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

    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        applySystemBars();
    }

    // Edge-to-edge windows expose the root padding behind the status bar.
    private void applySystemBars(){
        boolean night=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                ==Configuration.UI_MODE_NIGHT_YES;
        int surface=getColor(R.color.surface);
        Window window=getWindow();
        window.setBackgroundDrawable(new ColorDrawable(surface));
        root.setBackgroundColor(surface);
        page.setBackgroundColor(surface);
        if(Build.VERSION.SDK_INT>=29){
            window.setStatusBarContrastEnforced(false);
            window.setNavigationBarContrastEnforced(false);
        }
        if(Build.VERSION.SDK_INT<35){
            window.setStatusBarColor(surface);
            window.setNavigationBarColor(getColor(R.color.bottom_bar));
        }
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController bars=window.getInsetsController();
            int icons=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    |WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if(bars!=null)bars.setSystemBarsAppearance(night?0:icons,icons);
        }else{
            View decor=window.getDecorView();
            int icons=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            int flags=decor.getSystemUiVisibility();
            decor.setSystemUiVisibility(night?flags&~icons:flags|icons);
        }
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
    @Override protected void onDestroy(){io.shutdown();reads.shutdown();page.destroy();super.onDestroy();}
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
    void reviews(Drive drive){
        if(!prefs.contains("google"))return;
        try{
            JSONObject q=drive.review(null);
            q.put("source",prefs.getString("feed",""));
            call("review",q.toString());
        }catch(Exception e){call("reviewOffline",loginError(e));return;}
        try{call("receipts",drive.receipts().toString());}
        catch(Exception e){call("receiptError",loginError(e));}
    }
    void refresh(){refresh(false);}
    void refresh(boolean commentsOnly){
        if(signingIn){call("done","授权");return;}
        if(busy)return; // The in-progress refresh also delivers the current comment view.
        busy=true;
        final long version=reviewEpoch.get();
        final int account=accountEpoch;
        reads.execute(()->{
            String failed="";
            try{
                Drive d=new Drive(this,null);
                boolean cloud=prefs.contains("google");
                d.reuseForReads(pair);
                Future<JSONObject> feed=load(d,"feed");
                Future<JSONObject> review=cloud?reads.submit(()->d.review(null)):null;
                Future<JSONObject> receipts=cloud?reads.submit(d::receipts):null;
                Future<JSONObject> posts=commentsOnly?null:load(d,"posts");
                Future<JSONObject> decision=commentsOnly?null:load(d,"decision");
                failed+=deliverFile(account,"feed",feed,"评论");
                if(cloud){
                    try{
                        JSONObject q=review.get();
                        q.put("source",d.feed);
                        String value=q.toString();
                        runOnUiThread(()->{
                            if(account!=accountEpoch||version!=reviewEpoch.get())return;
                            pair=d.pair();
                            call("review",value);
                        });
                        try{deliverRead(account,"receipts",receipts.get().toString());}
                        catch(Exception e){deliverRead(account,"receiptError",loginError(e));failed+=" 回执";}
                    }catch(Exception e){
                        String message=loginError(e);
                        runOnUiThread(()->{
                            if(account!=accountEpoch)return;
                            pair=null;
                            if(version==reviewEpoch.get())call("reviewOffline",message);
                        });
                        failed+=" 审核";
                    }
                }
                failed+=deliverFile(account,"posts",posts,"主帖");
                failed+=deliverFile(account,"decision",decision,"选择");
            }catch(Exception e){
                failed="授权";
                String message=loginError(e);
                runOnUiThread(()->{if(account==accountEpoch&&version==reviewEpoch.get())call("reviewOffline",message);});
            }finally{
                String result=failed;
                runOnUiThread(()->{busy=false;if(account==accountEpoch)call("done",result);});
            }
        });
    }
    Future<JSONObject> load(Drive d,String key){
        return prefs.contains(key)?reads.submit(()->d.load(key)):null;
    }
    void deliverRead(int account,String op,String value){
        runOnUiThread(()->{if(account==accountEpoch)call(op,value);});
    }
    String deliverFile(int account,String op,Future<JSONObject> result,String name){
        if(result==null)return "";
        try{deliverRead(account,op,result.get().toString());return "";}
        catch(Exception e){return " "+name;}
    }
    void login(AuthorizationResult granted){
        accountEpoch++;
        pair=null;
        if(busy)call("done","");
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
                call("login","正在同步评论和主帖…");
                Drive connected=new Drive(this,r);
                JSONObject[] data=connected.connect(r);
                runOnUiThread(()->{
                    loginDone("");
                    for(int i=0;i<files.length;i++)call(files[i],data[i].toString());
                    call("done","");
                });
                reviews(connected);
            }catch(Exception e){
                loginDone(loginError(e));
            }
        });
    }
    static String loginError(Exception e){
        Throwable cause=e instanceof ExecutionException&&e.getCause()!=null?e.getCause():e;
        if(cause instanceof Drive.LinkError)return cause.getMessage();
        if(cause instanceof com.google.android.gms.common.api.ApiException){
            int code=((com.google.android.gms.common.api.ApiException)cause).getStatusCode();
            if(code==16||code==12501)return "已取消授权，可重新选择账号。";
            if(code==7)return "连接 Google 失败，请检查网络后重试。";
            if(code==10)return "Google 尚未识别此版本的签名，请稍后重试（10）。";
            return "Google 授权未完成，请重试（"+code+"）。";
        }
        if(cause instanceof SecurityException)return "未获得拾句同步权限，请重新授权。";
        if(cause instanceof TimeoutException||cause instanceof java.net.SocketTimeoutException)
            return "连接 Google 超时，请检查网络后重试。";
        if(cause instanceof IOException)return "暂时无法读取 Google Drive，请检查网络后重试。";
        return "连接失败，请检查 Google Play 服务后重试。";
    }
    void loginDone(String error){
        runOnUiThread(()->{
            signingIn=false;
            call("login",error);
            if(error.isEmpty())call("bound","3");
        });
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==Updates.INSTALL_SETTINGS){Updates.authorized(this);return;}
        if(code!=42)return;
        if(data==null){loginDone("未完成 Google 授权，请重新选择账号。");return;}
        try{
            AuthorizationResult auth=Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data);
            if(result!=RESULT_OK||auth==null||auth.hasResolution()){
                loginDone("未完成 Google 授权，请重新选择账号。");return;
            }
            login(auth);
        }catch(Exception e){loginDone(loginError(e));}
    }
    final Publisher publisher=new Publisher(this);
    class Bridge {
        @JavascriptInterface public void connectBuffer(){runOnUiThread(publisher::setup);}
        @JavascriptInterface public String publishing(){return publisher.info();}
        @JavascriptInterface public void publish(String json){runOnUiThread(()->publisher.start(json));}
        @JavascriptInterface public void lookup(String ticket){runOnUiThread(()->publisher.lookup(ticket));}
        @JavascriptInterface public void update(){runOnUiThread(()->Updates.check(Main.this,true));}
        @JavascriptInterface public void sync(){runOnUiThread(Main.this::refresh);}
        @JavascriptInterface public void syncComments(){runOnUiThread(()->refresh(true));}
        @JavascriptInterface public String linked(){
            String keys="";
            for(String f:files)if(prefs.contains(f))keys+=f+" ";
            return keys;
        }
        @JavascriptInterface public boolean cloud(){return prefs.contains("google");}
        @JavascriptInterface public void bind(){runOnUiThread(()->{if(!signingIn)login(null);});}
        @JavascriptInterface public void notifyPosts(){
            runOnUiThread(()->{
                if(Build.VERSION.SDK_INT>=33)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},2);
                getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(1,new ComponentName(Main.this,Check.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15*60000L).build());
                call("tip","已申请系统提醒，时效以 Dot 通知为准");
            });
        }
        @JavascriptInterface public String reviewSource(){return prefs.getString("feed","");}
        @JavascriptInterface public void review(String json){
            reviewEpoch.incrementAndGet();
            io.execute(()->{
                String op="reviewSaved",value;
                try{
                    Drive d=new Drive(Main.this,null);
                    d.prefetchDirectory(pair,reads);
                    JSONObject q=d.review(new JSONObject(json));
                    pair=d.pair();
                    value=q.put("source",d.feed).toString();
                }catch(Exception e){
                    pair=null;
                    op="reviewError";value=loginError(e);
                }
                reviewEpoch.incrementAndGet();
                call(op,value);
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
