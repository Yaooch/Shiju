package app.jadepool.shiju;

import java.io.*;
import java.net.*;
import org.json.*;

final class BufferApi {
    interface Transport { JSONObject send(JSONObject body)throws Exception; }
    final Transport transport;
    BufferApi(Transport transport){this.transport=transport;}
    BufferApi(String token){
        this(body->{
            HttpURLConnection h=(HttpURLConnection)new URL("https://api.buffer.com").openConnection();
            try{
                h.setConnectTimeout(10000); h.setReadTimeout(20000); h.setInstanceFollowRedirects(false);
                h.setRequestMethod("POST"); h.setDoOutput(true);
                h.setRequestProperty("Authorization","Bearer "+token);
                h.setRequestProperty("Content-Type","application/json");
                byte[] bytes=body.toString().getBytes("UTF-8");
                h.setFixedLengthStreamingMode(bytes.length);
                try(OutputStream out=h.getOutputStream()){out.write(bytes);}
                int status=h.getResponseCode();
                if(status==401||status==403)throw new Refused("请检查 Buffer 密钥和权限");
                if(status==429)throw new Refused("Buffer 请求达到上限");
                if(status!=200)throw new IOException();
                return new JSONObject(Main.read(h.getInputStream()));
            }finally{h.disconnect();}
        });
    }
    static final class Refused extends IOException { Refused(String msg){super(msg);} }
    JSONObject query(String query,JSONObject vars)throws Exception{
        JSONObject response=transport.send(new JSONObject().put("query",query).put("variables",vars));
        if(response.optJSONArray("errors")!=null)throw new IOException();
        return response.getJSONObject("data");
    }
    JSONArray channels()throws Exception{
        JSONArray orgs=query("{account{organizations{id}}}",null).getJSONObject("account").getJSONArray("organizations");
        JSONArray result=new JSONArray();
        for(int i=0;i<orgs.length();i++){
            JSONArray channels=query("query($org:OrganizationId!){channels(input:{organizationId:$org}){id name service isDisconnected isLocked}}",
                new JSONObject().put("org",orgs.getJSONObject(i).getString("id"))).getJSONArray("channels");
            for(int j=0;j<channels.length();j++){
                JSONObject c=channels.getJSONObject(j);
                if("twitter".equals(c.getString("service"))&&!c.getBoolean("isDisconnected")&&!c.getBoolean("isLocked"))result.put(c);
            }
        }
        return result;
    }
    static final String FIELDS="id status channelId externalLink";
    JSONObject send(String channel,String text)throws Exception{
        JSONObject input=new JSONObject().put("text",text).put("channelId",channel).put("mode","shareNow").put("schedulingType","automatic");
        JSONObject action=query("mutation($input:CreatePostInput!){createPost(input:$input){... on PostActionSuccess{post{"+FIELDS+"}} ... on MutationError{message}}}",
            new JSONObject().put("input",input)).getJSONObject("createPost");
        if(action.has("message"))throw new Refused("Buffer 拒绝了发布，请检查字数、账号或权限");
        return action.getJSONObject("post");
    }
    JSONObject status(String id)throws Exception{
        return query("query($id:PostId!){post(input:{id:$id}){"+FIELDS+"}}",new JSONObject().put("id",id)).getJSONObject("post");
    }
}
