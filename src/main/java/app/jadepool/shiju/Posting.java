package app.jadepool.shiju;

import org.json.*;
import java.util.UUID;

// index=0 reserves the round as a skip for older Dot tasks, even if the phone loses its connection.
final class Posting {
    interface Cloud {
        JSONObject load(String key)throws Exception;
        void save(JSONObject choice)throws Exception;
    }
    static void check(JSONObject request,JSONObject round)throws Exception{
        int i=request.getInt("index");
        if(!round.getString("id").equals(request.getString("round")) || !"open".equals(round.getString("state"))
           || System.currentTimeMillis()>=round.getLong("until") || i<1 || i>round.getJSONArray("items").length()
           || !request.getString("original").equals(round.getJSONArray("items").getString(i-1)))
            throw new BufferApi.Refused("本轮已变化或截止，请刷新");
    }
    static void reserve(Cloud cloud,JSONObject request)throws Exception{
        String id=request.getString("round");
        if(id.equals(cloud.load("decision").optString("round")))throw new BufferApi.Refused("本轮已有决定，请刷新");
        check(request,cloud.load("posts").getJSONArray("rounds").getJSONObject(0));
        String nonce=UUID.randomUUID().toString();
        JSONObject skip=new JSONObject().put("type","decision").put("round",id).put("at",System.currentTimeMillis())
            .put("index",0).put("text","").put("direct",nonce).put("directIndex",request.getInt("index"));
        cloud.save(skip);
        JSONObject saved=cloud.load("decision");
        if(!nonce.equals(saved.optString("direct"))||saved.getInt("index")!=0||!id.equals(saved.getString("round")))
            throw new BufferApi.Refused("选择发生冲突，未发布，请刷新");
        check(request,cloud.load("posts").getJSONArray("rounds").getJSONObject(0));
    }
    static void record(JSONObject receipt,JSONObject post)throws Exception{
        if(!receipt.getString("channel").equals(post.getString("channelId"))||
           receipt.has("id")&&!receipt.getString("id").equals(post.getString("id")))throw new java.io.IOException();
        receipt.put("id",post.getString("id")).put("status",post.getString("status"));
        if(!post.isNull("externalLink"))receipt.put("link",post.getString("externalLink"));
    }
}
