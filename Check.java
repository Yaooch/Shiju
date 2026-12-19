package app.jadepool.shiju;

import android.app.*;
import android.app.job.*;
import android.content.*;
import org.json.JSONObject;

public class Check extends JobService {
    @Override public boolean onStartJob(JobParameters job){
        new Thread(()->{
            SharedPreferences p=getSharedPreferences("sync",0);
            try{
                JSONObject r=Main.load(this,p.getString("posts",null),"posts").getJSONArray("rounds").optJSONObject(0);
                if(r!=null && "open".equals(r.getString("state")) && r.getLong("until")>System.currentTimeMillis()
                        && !r.getString("id").equals(p.getString("notified",""))){
                    NotificationManager m=getSystemService(NotificationManager.class);
                    m.createNotificationChannel(new NotificationChannel("posts","主帖候选",NotificationManager.IMPORTANCE_DEFAULT));
                    PendingIntent pi=PendingIntent.getActivity(this,0,new Intent(this,Main.class).putExtra("posts",true),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
                    m.notify(1,new Notification.Builder(this,"posts").setSmallIcon(android.R.drawable.ic_dialog_email)
                        .setContentTitle("拾句 · 有新主帖待选择").setAutoCancel(true).setContentIntent(pi)
                        .setTimeoutAfter(Math.max(1,r.getLong("until")-System.currentTimeMillis())).build());
                    p.edit().putString("notified",r.getString("id")).apply();
                }
            }catch(Exception ignored){}finally{jobFinished(job,false);}
        }).start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters job){return false;}
}
