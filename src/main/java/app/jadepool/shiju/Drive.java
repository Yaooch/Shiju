package app.jadepool.shiju;

import android.accounts.Account;
import android.content.*;
import android.net.Uri;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;
import java.io.*;
import java.net.*;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.json.*;

// The access token only lives in the native request. Google Play services handles renewal.
final class Drive implements Posting.Cloud {
    static final String SCOPE="https://www.googleapis.com/auth/drive.file";
    static final String[] NAMES={"01-评论.txt","02-主帖.txt","03-选择.txt"};
    static final class LinkError extends IOException {
        LinkError(String message){super(message);}
    }
    static final String FOLDER="拾句同步";
    private final String token;
    final SharedPreferences prefs;
    final Context ctx;
    final String feed,account;

    static AuthorizationResult auth(Context c,boolean choose)throws Exception{
        AuthorizationRequest.Builder b=AuthorizationRequest.builder()
            .setRequestedScopes(Collections.singletonList(new Scope(SCOPE)));
        String name=c.getSharedPreferences("sync",0).getString("google",null);
        if(choose)b.setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT);
        else if(name!=null&&!name.isEmpty())b.setAccount(new Account(name,"com.google"));
        return Tasks.await(Identity.getAuthorizationClient(c).authorize(b.build()),45,TimeUnit.SECONDS);
    }
    Drive(Context c,AuthorizationResult login)throws Exception{
        ctx=c;
        prefs=c.getSharedPreferences("sync",0);
        feed=prefs.getString("feed","");
        account=prefs.getString("google","");
        if(login==null&&prefs.contains("google"))login=auth(c,false);
        if(login!=null&&(login.hasResolution()||login.getAccessToken()==null||!login.getGrantedScopes().contains(SCOPE)))
            throw new SecurityException();
        token=login==null?null:login.getAccessToken();
    }
    private JSONObject request(String path,String method,String mime,String body)throws Exception{
        if(token==null)throw new SecurityException();
        HttpURLConnection h=(HttpURLConnection)new URL("https://www.googleapis.com/"+path).openConnection();
        try{
            h.setConnectTimeout(12000);h.setReadTimeout(20000);h.setUseCaches(false);
            h.setInstanceFollowRedirects(false);
            h.setRequestProperty("Authorization","Bearer "+token);
            h.setRequestMethod(method);
            if(body!=null){
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type",mime);
                try(OutputStream out=h.getOutputStream()){out.write(body.getBytes("UTF-8"));}
            }
            int code=h.getResponseCode();
            if(code==401)throw new SecurityException();
            if(code==403)throw new LinkError("Google Drive 暂不允许访问，请核对账号和授权。");
            if(code==404)throw new LinkError("找不到原来的同步内容，请核对账号后重试。");
            if(code!=200&&code!=201)throw new IOException("Drive "+code);
            return new JSONObject(Main.read(h.getInputStream()));
        }finally{h.disconnect();}
    }
    private String find(String name,String parent,boolean folder)throws Exception{
        String mime=folder?"application/vnd.google-apps.folder":"text/plain";
        String q="trashed=false and name='"+name+"' and '"+parent+"' in parents and mimeType='"+mime+"'";
        String path="drive/v3/files?fields=nextPageToken,files(id)&pageSize=2&q="+Uri.encode(q);
        JSONObject page=request(path,"GET",null,null);
        JSONArray list=page.getJSONArray("files");
        if(list.length()>1||page.has("nextPageToken"))
            throw new LinkError("同步内容有重名或无法唯一确定，已保留原有连接。");
        if(list.length()==0)throw new LinkError(folder?
            "这个账号看不到「拾句同步」，请换用原来的 Google 账号。":
            "未能读取完整的拾句内容，请核对账号和授权。");
        return list.getJSONObject(0).getString("id");
    }
    JSONObject[] connect(AuthorizationResult result)throws Exception{
        String folder=find(FOLDER,"root",true);
        JSONObject[] content=new JSONObject[Main.files.length];
        Account account=result.toGoogleSignInAccount()==null?null:result.toGoogleSignInAccount().getAccount();
        SharedPreferences.Editor edit=prefs.edit().putString("google",account==null?"":account.name);
        for(int i=0;i<Main.files.length;i++){
            String id=find(NAMES[i],folder,false);
            String type=Main.files[i];
            JSONObject item=fetch(id);
            if(!type.equals(item.optString("type"))||
                ("feed".equals(type)&&item.optJSONArray("rows")==null)||
                ("posts".equals(type)&&item.optJSONArray("rounds")==null))
                throw new LinkError("同步内容格式有误，已保留原有连接。");
            content[i]=item;
            edit.putString(type,id);
        }
        edit.apply();
        return content;
    }
    // drive.file can hide files created outside the Android OAuth project.
    // Use the linked feed's actual parent. Never choose an unrelated folder by name.
    private String reviewId, receiptId;
    // Only IDs, never tokens or document contents. A cached pair is read-only.
    static final class Pair {
        final String feed,account,folder,review,receipt;
        final long checked=android.os.SystemClock.elapsedRealtime();
        Pair(Drive d,String folder){
            feed=d.feed;account=d.account;this.folder=folder;
            review=d.reviewId;receipt=d.receiptId;
        }
        boolean matches(Drive d){
            return !feed.isEmpty()&&feed.equals(d.feed)&&account.equals(d.account)
                &&android.os.SystemClock.elapsedRealtime()-checked<120000;
        }
    }
    private Pair verified,hint;
    private java.util.concurrent.Future<JSONObject> directory;
    Pair pair(){return verified;}
    void reuseForReads(Pair p){
        if(p!=null&&p.matches(this)){
            verified=p;reviewId=p.review;receiptId=p.receipt;
        }
    }
    void prefetchDirectory(Pair p,java.util.concurrent.ExecutorService reads){
        // Writes revalidate the parent, private access, uniqueness and both IDs every time.
        if(p!=null&&p.matches(this)){
            hint=p;
            directory=reads.submit(()->listDirectory(p.folder));
        }
    }
    private static final String MOBILE_REVIEW="04-手机审核.txt", MOBILE_RECEIPT="05-手机回执.txt";
    private String createText(String folder,String name,JSONObject initial)throws Exception{
        JSONObject meta=new JSONObject().put("name",name).put("mimeType","text/plain")
            .put("parents",new JSONArray().put(folder));
        String boundary="shiju_"+java.util.UUID.randomUUID().toString();
        String body="--"+boundary+"\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"+meta+
            "\r\n--"+boundary+"\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n"+initial+
            "\r\n--"+boundary+"--\r\n";
        return request("upload/drive/v3/files?uploadType=multipart&fields=id","POST",
            "multipart/related; boundary="+boundary,body).getString("id");
    }
    private JSONObject listDirectory(String folder)throws Exception{
        String query="trashed=false and '"+folder+"' in parents and (name='04-评论审核.txt' or name='05-评论回执.txt' or name='"+
            MOBILE_REVIEW+"' or name='"+MOBILE_RECEIPT+"')";
        return request("drive/v3/files?fields=nextPageToken,files(id,name,mimeType,shared,capabilities(canEdit))&pageSize=100&q="+Uri.encode(query),"GET",null,null);
    }
    private synchronized void companions(boolean provision)throws Exception{
        if(reviewId!=null&&receiptId!=null)return;
        String feed=prefs.getString("feed","");
        if(token==null||feed.isEmpty())throw new LinkError("请先连接 Google Drive。");
        JSONObject meta=request("drive/v3/files/"+Uri.encode(feed)+"?fields=parents,trashed,name","GET",null,null);
        JSONArray parents=meta.optJSONArray("parents");
        if(meta.optBoolean("trashed")||!NAMES[0].equals(meta.optString("name"))||parents==null||parents.length()!=1)
            throw new LinkError("未能确认评论目录，请重新授权原 Google 账号。");
        String folder=parents.getString(0);
        JSONObject result;
        if(directory!=null&&folder.equals(hint.folder))result=directory.get();
        else result=listDirectory(folder);
        JSONArray files=result.getJSONArray("files");
        java.util.Map<String,String> byName=new java.util.HashMap<>();
        for(int i=0;i<files.length();i++){
            JSONObject f=files.getJSONObject(i);
            String name=f.getString("name");
            if(!"text/plain".equals(f.optString("mimeType"))||f.optBoolean("shared")||
                !f.getJSONObject("capabilities").optBoolean("canEdit")||
                byName.put(name,f.getString("id"))!=null)
                throw new LinkError("请检查同步目录里的同名文件、共享或写入权限。");
        }
        if(result.has("nextPageToken"))throw new LinkError("审核文件列表不完整，请重试。");
        String a=byName.get(MOBILE_REVIEW), b=byName.get(MOBILE_RECEIPT);
        if(a==null&&b==null&&byName.containsKey("04-评论审核.txt")&&byName.containsKey("05-评论回执.txt")){
            a=byName.get("04-评论审核.txt");
            b=byName.get("05-评论回执.txt");
        }else if(a==null||b==null){
            if(!provision)throw new LinkError("选择代发模式并确认后，拾句会自动连接审核文件。");
            JSONObject dir=request("drive/v3/files/"+Uri.encode(folder)+"?fields=name,shared,ownedByMe,trashed","GET",null,null);
            if(!FOLDER.equals(dir.optString("name"))||dir.optBoolean("shared")||!dir.optBoolean("ownedByMe")||dir.optBoolean("trashed"))
                throw new LinkError("请使用自己未共享的拾句同步目录。");
            if(a!=null)throw new LinkError("手机回执文件缺失，请恢复原文件。");
            if(b==null)b=createText(folder,MOBILE_RECEIPT,new JSONObject().put("type","receipts")
                .put("items",new JSONObject()).put("source",feed));
            a=createText(folder,MOBILE_REVIEW,new JSONObject().put("type","review").put("mode","off")
                .put("items",new JSONObject()).put("source",feed).put("receipts",b));
        }
        reviewId=a;receiptId=b;
        verified=new Pair(this,folder);
    }
    JSONObject review(JSONObject changes)throws Exception{
        String source=prefs.getString("feed","");
        if(changes!=null&&(!feed.equals(source)||!source.equals(changes.getString("source"))))throw new LinkError("账号已变化，请重新打开同步设置。");
        companions(changes!=null&&changes.has("mode")&&!"off".equals(changes.optString("mode")));
        String id=reviewId;
        JSONObject q=fetch(id);
        if(!"review".equals(q.getString("type"))||!source.equals(q.optString("source",source))||
            !receiptId.equals(q.optString("receipts",receiptId)))throw new LinkError("审核与回执文件不匹配。");
        JSONObject items=q.getJSONObject("items");
        if(changes==null)return q;
        long now=System.currentTimeMillis();
        if(changes.has("mode")&&!"off".equals(changes.getString("mode")))receipts();
        if(changes.has("mode")){
            String mode=changes.getString("mode");
            if(!mode.equals("off")&&!mode.equals("approved"))throw new IOException();
            q.remove("resumeId");
            q.put("mode",mode).put("since",now).put("policy","tap-v1");
            items=new JSONObject();
            q.put("items",items);
        }else if(!"approved".equals(q.getString("mode"))||!"tap-v1".equals(q.optString("policy"))||q.optLong("since")!=changes.getLong("since"))throw new IOException();
        JSONArray keys=items.names();
        if(keys!=null)for(int i=0;i<keys.length();i++){
            String k=keys.getString(i);
            if(items.getJSONObject(k).optLong("at")<now-2*86400000L)items.remove(k);
        }
        JSONObject updates=changes.getJSONObject("items");
        if(changes.has("mode")&&updates.length()!=0)throw new IOException();
        if(changes.has("resumeId")){
            if(changes.has("mode")||updates.length()!=0)throw new IOException();
            String pause=changes.getString("resumeId");
            JSONObject r=receipts();
            if(!source.equals(r.optString("source"))||!r.optBoolean("issue")||
               r.optLong("pausedAt")!=q.getLong("since")||!pause.matches("[0-9]+-[0-9]+")||
               !pause.equals(r.optString("pauseId")))throw new LinkError("暂停状态已变化，请刷新后重试。");
            q.put("resumeId",pause);
        }
        keys=updates.names();
        if(keys!=null)for(int i=0;i<keys.length();i++){
            String k=keys.getString(i);
            JSONObject item=updates.getJSONObject(k);
            if(!k.matches("[0-9]{10,20}")||!item.getString("op").matches("approve|hold|skip|manual")
                ||item.optString("text").length()>5000)throw new IOException();
            if("approve".equals(item.getString("op"))&&(!Boolean.TRUE.equals(item.opt("tap"))
                ||item.optString("text").trim().isEmpty()))throw new IOException();
            items.put(k,item.put("at",now));
        }
        String rev=java.util.UUID.randomUUID().toString();
        q.put("rev",rev);
        if(q.toString().getBytes("UTF-8").length>1500000)throw new IOException();
        request("upload/drive/v3/files/"+Uri.encode(id)+"?uploadType=media","PATCH","text/plain; charset=UTF-8",q.toString());
        JSONObject saved=fetch(id);
        if(!rev.equals(saved.optString("rev")))throw new IOException();
        return saved;
    }
    JSONObject receipts()throws Exception{
        companions(false);
        JSONObject r=fetch(receiptId);
        if(!"receipts".equals(r.getString("type"))||
            !prefs.getString("feed","").equals(r.optString("source",prefs.getString("feed",""))))throw new IOException();
        return r;
    }
    private JSONObject fetch(String id)throws Exception{
        return request("drive/v3/files/"+Uri.encode(id)+"?alt=media","GET",null,null);
    }
    public JSONObject load(String type)throws Exception{
        String id=prefs.getString(type,null);
        if(id==null)throw new IOException();
        JSONObject obj=token!=null?fetch(id):new JSONObject(Main.read(ctx.getContentResolver().openInputStream(Uri.parse(id))));
        if(!type.equals(obj.getString("type")))throw new IOException();
        return obj;
    }
    public void save(JSONObject choice)throws Exception{
        String id=prefs.getString("decision",null);
        if(id==null)throw new IOException();
        if(token==null){
            try(OutputStream out=ctx.getContentResolver().openOutputStream(Uri.parse(id),"wt")){
                out.write(choice.toString().getBytes("UTF-8"));
            }
        }else request("upload/drive/v3/files/"+Uri.encode(id)+"?uploadType=media","PATCH","text/plain; charset=UTF-8",choice.toString());
    }
}
