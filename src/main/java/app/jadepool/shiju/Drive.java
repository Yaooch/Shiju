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
    static final String[] INITIAL={"{\"type\":\"feed\",\"rows\":[]}","{\"type\":\"posts\",\"rounds\":[]}","{\"type\":\"decision\",\"round\":\"\"}"};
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
            if(code!=200&&code!=201)throw new IOException("Drive "+code);
            return new JSONObject(Main.read(h.getInputStream()));
        }finally{h.disconnect();}
    }
    private String ensure(String name,String parent,String initial)throws Exception{
        String q="trashed=false and name='"+name+"' and '"+parent+"' in parents";
        JSONArray list=request("drive/v3/files?fields=files(id)&pageSize=2&q="+Uri.encode(q),"GET",null,null).getJSONArray("files");
        if(list.length()>1)throw new IOException("Duplicate files");
        if(list.length()==1)return list.getJSONObject(0).getString("id");
        // Migration: never create a parallel folder when Drive cannot see the original.
        if(list.length()==0)throw new IOException("Missing shared sync file");
        JSONObject meta=new JSONObject().put("name",name).put("parents",new JSONArray().put(parent));
        if(initial==null)return request("drive/v3/files","POST","application/json",
            meta.put("mimeType","application/vnd.google-apps.folder").toString()).getString("id");
        String data="--shiju\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"+meta.put("mimeType","text/plain")+
            "\r\n--shiju\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\n"+initial+"\r\n--shiju--\r\n";
        return request("upload/drive/v3/files?uploadType=multipart","POST","multipart/related; boundary=shiju",data).getString("id");
    }
    void connect(AuthorizationResult result)throws Exception{
        String folder=ensure(FOLDER,"root",null);
        Account account=result.toGoogleSignInAccount()==null?null:result.toGoogleSignInAccount().getAccount();
        SharedPreferences.Editor edit=prefs.edit().putString("google",account==null?"":account.name);
        for(int i=0;i<Main.files.length;i++){
            String id=ensure(NAMES[i],folder,INITIAL[i]);
            String type=Main.files[i];
            if(!type.equals(fetch(id).getString("type")))throw new IOException();
            edit.putString(type,id);
        }
        edit.apply();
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
