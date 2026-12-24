package cn.local.medalbook;
import java.util.*;import java.util.concurrent.*;import android.content.*;import android.net.*;import org.json.*;
public class ProviderTest{
 static int count;
 static void ok(boolean yes){if(!yes)throw new AssertionError("failed "+(count+1));count++;}
 static BlockingQueue<JSONObject> events=new LinkedBlockingQueue<>();
 static JSONObject next()throws Exception{JSONObject r=events.poll(3,TimeUnit.SECONDS);if(r==null)throw new AssertionError("timeout");return r;}
 static PdfFolders open(ContentResolver r){return new PdfFolders(r,(name,d)->events.add((JSONObject)d));}
 public static void main(String[] args)throws Exception{
  ContentResolver r=new ContentResolver(); Uri tree=new Uri("school","school",false);
  PdfFolders f=open(r);
  try{
   f.open(1,3);ok(next().getJSONArray("folders").length()==0&&r.reads==0);
   r.allow=false;f.connect(tree);ok(r.saved.isEmpty());r.allow=true;
   f.connect(tree);f.connect(tree);ok(r.saved.size()==1);
   f.open(2,4);JSONObject a=next(),b=next();
   ok(a.getJSONArray("files").length()==120&&!a.getBoolean("last"));
   ok(b.getJSONArray("files").length()==17&&b.getBoolean("last"));
   ok(a.getJSONArray("folders").getJSONObject(0).getString("name").equals("学校"));
   ok(a.getJSONArray("files").getJSONObject(1).getString("folder").equals("证件"));
   ok(!a.toString().contains("content://"));
   JSONObject x=new JSONObject().put("ids",new JSONArray("[136,0]")).put("token",a.getString("token"));
   List<Uri> picked=f.selected(x,false);
   ok(picked.size()==2&&picked.get(0).id.equals("doc135")&&picked.get(1).id.equals("x"));
   f.destroy();f=open(r);f.open(3,5);JSONObject restarted=next();next();
   ok(restarted.getInt("columns")==5&&restarted.getJSONArray("files").length()==120);
   ok(!a.getString("token").equals(restarted.getString("token")));
   boolean rejected=false;try{f.selected(x,false);}catch(Exception e){rejected=true;}ok(rejected);
   r.fail=true;f.open(4,3);ok(next().getJSONArray("folders").getJSONObject(0).getBoolean("incomplete"));
   r.fail=false;f.disconnect(a.getJSONArray("folders").getJSONObject(0).getString("key"));ok(r.saved.isEmpty());
   int before=r.reads;f.open(5,4);ok(next().getJSONArray("folders").length()==0&&r.reads==before);
   System.out.println("Mock provider / production PdfFolders PASS "+count);
  }finally{f.destroy();}
 }
}