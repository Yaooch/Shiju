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
    // Optional companion files. Never reuse a different account's cached IDs.
    private String companion(String name)throws Exception{
        String feed=prefs.getString("feed","");
        if(token==null||feed.isEmpty())throw new IOException();
        String key="reply."+name+"."+feed;
        String id=prefs.getString(key,null);
        if(id==null){
            String folder=find(FOLDER,"root",true);
            if(!feed.equals(find(NAMES[0],folder,false)))throw new IOException();
            id=find(name,folder,false);
            prefs.edit().putString(key,id).apply();
        }
        return id;
    }
    JSONObject review(JSONObject changes)throws Exception{
        String id=companion("04-评论审核.txt");
        JSONObject q=fetch(id);
        if(!"review".equals(q.getString("type")))throw new IOException();
        JSONObject items=q.getJSONObject("items");
        if(changes==null)return q;
        long now=System.currentTimeMillis();
        if(!prefs.getString("feed","").equals(changes.getString("source")))throw new IOException();
        if(changes.has("mode")){
            String mode=changes.getString("mode");
            if(!mode.equals("off")&&!mode.equals("approved")&&!mode.equals("auto"))throw new IOException();
            q.put("mode",mode).put("since",now);
            items=new JSONObject();
            q.put("items",items);
        }else if("off".equals(q.getString("mode"))||q.optLong("since")!=changes.getLong("since"))throw new IOException();
        JSONArray keys=items.names();
        if(keys!=null)for(int i=0;i<keys.length();i++){
            String k=keys.getString(i);
            if(items.getJSONObject(k).optLong("at")<now-2*86400000L)items.remove(k);
        }
        JSONObject updates=changes.getJSONObject("items");
        keys=updates.names();
        if(keys!=null)for(int i=0;i<keys.length();i++){
            String k=keys.getString(i);
            JSONObject item=updates.getJSONObject(k);
            if(!k.matches("[0-9]{10,20}")||!item.getString("op").matches("approve|hold|skip|manual")
                ||item.optString("text").length()>5000)throw new IOException();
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
        JSONObject r=fetch(companion("05-评论回执.txt"));
        if(!"receipts".equals(r.getString("type")))throw new IOException();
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
