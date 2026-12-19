package app.jadepool.shiju;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.security.keystore.*;
import android.text.InputType;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.security.KeyStore;
import java.util.UUID;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

final class Publisher {
    private final Main m;
    private boolean busy;
    private static final String ALIAS="shiju.buffer";
    Publisher(Main main){m=main;}
    private String pref(String name){return m.prefs.getString("buffer."+name,"");}
    private static String encode(byte[] data){return Base64.encodeToString(data,Base64.NO_WRAP);}
    private static byte[] decode(String data){return Base64.decode(data,Base64.NO_WRAP);}
    private static SecretKey key(boolean create)throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if(create&&!store.containsAlias(ALIAS)){
            KeyGenerator gen=KeyGenerator.getInstance("AES","AndroidKeyStore");
            gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            return gen.generateKey();
        }
        return (SecretKey)store.getKey(ALIAS,null);
    }
    private void connect(String token,JSONObject c){
        try{
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,key(true));
            String sealed=encode(cipher.doFinal(token.getBytes("UTF-8")));
            m.prefs.edit().putString("buffer.key",sealed).putString("buffer.iv",encode(cipher.getIV()))
                .putString("buffer.channel",c.getString("id")).putString("buffer.name",c.getString("name").replaceFirst("^@","")).apply();
            done("Buffer 已连接");
        }catch(Exception e){done("本机无法安全保存密钥，未连接");}
    }
    private BufferApi api()throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,decode(pref("iv"))));
        return new BufferApi(new String(cipher.doFinal(decode(pref("key"))),"UTF-8"));
    }
    private JSONArray history()throws Exception{
        String data=pref("history");
        return data.isEmpty()?new JSONArray():new JSONArray(data);
    }
    String info(){
        try{return new JSONObject().put("name",pref("name")).put("history",history()).toString();}
        catch(Exception e){return "{\"name\":\"\",\"history\":[]}";}
    }
    private void done(String msg){
        m.runOnUiThread(()->{busy=false;m.call("publishing",msg);});
    }
    void setup(){
        if(busy)return;
        if(!pref("channel").isEmpty()){
            new AlertDialog.Builder(m).setTitle("Buffer · @"+pref("name"))
                .setMessage("仅在本机保存连接。断开后，仍可把选稿发给 Dot。")
                .setNegativeButton("返回",null).setPositiveButton("断开连接",(d,i)->{
                    m.prefs.edit().remove("buffer.key").remove("buffer.iv").remove("buffer.name").remove("buffer.channel").apply();
                    done("已断开 Buffer");
                }).show();
            return;
        }
        EditText field=new EditText(m);
        field.setHint("粘贴个人 API 密钥");
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setSaveEnabled(false);
        AlertDialog dialog=new AlertDialog.Builder(m).setTitle("连接 Buffer")
            .setMessage("在 Buffer 创建个人密钥，勾选 account:read、posts:read、posts:write。仅在本机加密保存。")
            .setView(field).setNegativeButton("取消",null).setNeutralButton("获取密钥",(d,i)->{
                try{m.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://publish.buffer.com/settings/api")));}
                catch(ActivityNotFoundException e){Updates.note(m,"请在浏览器打开 Buffer 设置 → API");}
            }).setPositiveButton("连接",(d,i)->{
                String token=field.getText().toString().trim();field.setText("");
                if(token.isEmpty()||token.matches("(?s).*\\s.*")){Updates.note(m,"请输入完整的个人密钥");return;}
                busy=true;Updates.note(m,"正在核对 X 账号");
                m.io.execute(()->{
                    try{
                        JSONArray all=new BufferApi(token).channels();
                        if(all.length()==0){done("没有可用的 X 账号，请检查 Buffer");return;}
                        String[] names=new String[all.length()];
                        for(int j=0;j<names.length;j++)names[j]="@"+all.getJSONObject(j).getString("name").replaceFirst("^@","");
                        m.runOnUiThread(()->{
                            busy=false;
                            if(!m.isFinishing()&&!m.isDestroyed())new AlertDialog.Builder(m).setTitle("选择发帖账号")
                                .setItems(names,(a,j)->connect(token,all.optJSONObject(j))).setNegativeButton("取消",null).show();
                        });
                    }catch(Exception e){done("连接失败，请检查网络、密钥和读取权限");}
                });
            }).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }
    private void persist(JSONArray history)throws Exception{
        if(!m.prefs.edit().putString("buffer.history",history.toString()).commit())throw new IOException();
    }
    void start(String json){
        if(busy){m.call("publishing","正在处理，未重复提交");return;}
        busy=true;
        m.io.execute(()->{
            boolean submitted=false;
            try{
                JSONObject request=new JSONObject(json);
                String round=request.getString("round"),text=request.getString("text").trim(),channel=pref("channel");
                if(channel.isEmpty()||!pref("name").equals(request.getString("name")))throw new BufferApi.Refused("请核对 Buffer 账号");
                if(text.isEmpty()||text.length()>5000)throw new BufferApi.Refused("请检查正文长度");
                JSONArray log=history();
                long now=System.currentTimeMillis();
                for(int j=0;j<log.length();j++){
                    JSONObject old=log.getJSONObject(j);
                    if(!round.isEmpty()&&round.equals(old.optString("round")))throw new BufferApi.Refused("本轮已处理，请查看发布记录");
                    if(channel.equals(old.optString("channel"))&&text.equals(old.optString("text"))&&!"error".equals(old.optString("status"))
                        &&(now-old.optLong("at")<60000||"unknown".equals(old.optString("status"))))
                        throw new BufferApi.Refused("请先在 Buffer 核对上次提交，未重复发送");
                }
                BufferApi api=api();
                if(!round.isEmpty()){
                    if(!m.prefs.contains("google"))throw new BufferApi.Refused("候选稿直发需要先登录 Google Drive");
                    Posting.reserve(new Drive(m,null),request);
                }
                JSONObject receipt=new JSONObject().put("ticket",UUID.randomUUID().toString()).put("at",now)
                    .put("channel",channel).put("name",pref("name")).put("round",round).put("text",text).put("status","unknown");
                if(log.length()>=50)log.remove(0);
                log.put(receipt);persist(log);
                submitted=true;
                try{Posting.record(receipt,api.send(channel,text));}
                catch(BufferApi.Refused e){receipt.put("status","error");persist(log);throw e;}
                persist(log);
                String status=receipt.getString("status");
                done("sent".equals(status)?"已发布到 X":"error".equals(status)?"发布失败，请检查 Buffer":"已提交 Buffer，正在核对状态");
                if(status.equals("sending")||status.equals("scheduled")){
                    String ticket=receipt.getString("ticket");
                    m.page.postDelayed(()->{if(!busy&&!m.isDestroyed()&&!m.isFinishing())lookup(ticket);},4500);
                }
            }catch(BufferApi.Refused e){done(e.getMessage());}
            catch(Exception e){done(submitted?"发送结果待核实，请查看 Buffer，勿重复发送":"未提交，请检查连接并刷新本轮");}
        });
    }
    void lookup(String ticket){
        if(busy){m.call("tip","正在处理");return;}
        busy=true;
        m.io.execute(()->{
            try{
                JSONArray log=history();
                for(int j=0;j<log.length();j++){
                    JSONObject r=log.getJSONObject(j);
                    if(ticket.equals(r.optString("ticket"))&&pref("channel").equals(r.optString("channel"))&&r.has("id")){
                        Posting.record(r,api().status(r.getString("id")));persist(log);done("状态已更新");return;
                    }
                }
                done("请用原账号核对 Buffer 记录");
            }catch(Exception e){done("暂时无法核对，请查看 Buffer");}
        });
    }
}
