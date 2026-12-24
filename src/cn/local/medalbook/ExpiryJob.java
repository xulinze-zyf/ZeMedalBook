package cn.local.medalbook;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import org.json.*;
import java.time.*;
import java.util.*;

public final class ExpiryJob extends JobService {
    private static final int JOB=91317;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("local",MODE_PRIVATE);}
    static boolean allowed(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
        NotificationChannel channel=nm.getNotificationChannel("expiry");
        return nm.areNotificationsEnabled()&&(channel==null||channel.getImportance()>0);
    }
    static void backupStatus(Context c,JSONObject info){
        SharedPreferences p=prefs(c);
        boolean changed=info.optInt("dirty")>0||info.optBoolean("packages")||info.optInt("removed")>0;
        long start=info.optLong("time");
        if(start==0)start=p.getLong("dirtySince",System.currentTimeMillis());
        SharedPreferences.Editor edit=p.edit();
        if(changed)edit.putLong("dirtySince",start);else edit.remove("dirtySince").remove("backupSeen");
        edit.apply();
    }
    static boolean needsBackup(Context c){
        SharedPreferences p=prefs(c);
        return p.getInt("backupInterval",0)>0&&p.contains("dirtySince");
    }
    static void update(Context c,JSONArray items){
        try{
            Set<String> alarms=new HashSet<>();
            for(int i=0;i<items.length();i++){
                JSONObject r=items.getJSONObject(i);
                if(r.optInt("remind")>0&&!r.optBoolean("archived")&&!r.optBoolean("review")&&r.optLong("trashed")==0){
                    long due=LocalDate.parse(r.getString("expires")).toEpochDay();
                    alarms.add((due-r.getInt("remind"))+"/"+due);
                }
            }
            prefs(c).edit().putStringSet("days",alarms).apply();
            JobScheduler js=c.getSystemService(JobScheduler.class);
            if(alarms.isEmpty()&&!needsBackup(c)){js.cancel(JOB);return;}
            if(js.getPendingJob(JOB)==null)js.schedule(new JobInfo.Builder(JOB,new ComponentName(c,ExpiryJob.class)).setPeriodic(12*3600000L).setPersisted(true).build());
            notifyDue(c);
        }catch(Exception ignored){}
    }
    static void notifyDue(Context c){
        if(!allowed(c))return;
        SharedPreferences p=prefs(c);
        long day=LocalDate.now().toEpochDay();
        if(needsBackup(c)){
            long base=Math.max(p.getLong("dirtySince",0),p.getLong("backupSeen",0));
            if(System.currentTimeMillis()-base>=86400000L*p.getInt("backupInterval",30)){
                NotificationManager nm=c.getSystemService(NotificationManager.class);
                nm.createNotificationChannel(new NotificationChannel("expiry","档案提醒",NotificationManager.IMPORTANCE_DEFAULT));
                PendingIntent tap=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
                nm.notify(JOB+1,new Notification.Builder(c,"expiry").setContentTitle("荣誉册")
                 .setSmallIcon(c.getApplicationInfo().icon).setContentText("有改动尚未备份，记得保存新的加密副本。")
                 .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(tap).build());
                p.edit().putLong("backupSeen",System.currentTimeMillis()).apply();
            }
        }
        for(String s:p.getStringSet("days",Collections.emptySet())){
            String[] pair=s.split("/");
            if(day<Long.parseLong(pair[0])||day>Long.parseLong(pair[1])||p.getBoolean("seen"+s,false))continue;
            NotificationManager nm=c.getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("expiry","档案提醒",NotificationManager.IMPORTANCE_DEFAULT));
            PendingIntent tap=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            nm.notify(JOB,new Notification.Builder(c,"expiry").setContentTitle("荣誉册")
              .setSmallIcon(c.getApplicationInfo().icon).setContentText("有档案即将到期，请打开查看。")
              .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(tap).build());
            p.edit().putBoolean("seen"+s,true).apply();
        }
    }
    @Override public boolean onStartJob(JobParameters p){try{notifyDue(this);}catch(Exception ignored){}return false;}
    @Override public boolean onStopJob(JobParameters p){return false;}
}
