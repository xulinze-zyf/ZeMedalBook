package cn.local.medalbook;

import java.io.*;
import java.util.*;
import org.json.*;

/** Mix edits, drafts, versions and trash. All source bytes are synthetic. */
public final class RoundTripChecks {
    private static int checks;
    private static final Random random=new Random(432);
    private static final Map<String,byte[]> originals=new LinkedHashMap<>();
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);checks++;
    }
    private static JSONObject copy(JSONObject x)throws Exception{return new JSONObject(x.toString());}
    private static byte[] bytes(){
        byte[] a=new byte[40+random.nextInt(4096)];random.nextBytes(a);return a;
    }
    private static void file(Book b,JSONObject obj)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        b.export(obj,out);
        check(Arrays.equals(originals.get(obj.getString("id")),out.toByteArray()),"original byte equality");
    }
    private static void compare(Book source,Book other)throws Exception{
        JSONArray list=source.list();
        int n=0,files=0;
        for(int i=0;i<list.length();i++){
            JSONObject x=list.getJSONObject(i);
            if(x.optLong("trashed")!=0)continue;
            n++;
            JSONObject y=other.get(x.getString("id"));
            for(String key:Book.FIELDS)check(x.optString(key).equals(y.optString(key)),"field "+key);
            for(String key:new String[]{"star","indefinite","archived","review","pinned","privateImport","textOnly","checkedVersion"})
                check(x.optBoolean(key)==y.optBoolean(key),key);
            for(String key:new String[]{"turn","remind","scanPage","scanned","created"})
                check(x.optLong(key,-1)==y.optLong(key,-1),key);
            for(String key:new String[]{"fix","raw","writing","history","activeFile","story","note"})
                check(x.optString(key).equals(y.optString(key)),key+" after restore");
            check(Book.effective(x).getString("id").equals(Book.effective(y).getString("id")),"effective source");
            if(!x.optBoolean("textOnly")){file(other,y);files++;}
            check(x.has("back")==y.has("back"),"back presence");
            if(x.has("back")){file(other,y.getJSONObject("back"));files++;}
            check(x.has("extras")==y.has("extras"),"extras presence");
            if(x.has("extras")){
                JSONArray a=x.getJSONArray("extras"),b=y.getJSONArray("extras");
                check(a.length()==b.length(),"extra count");
                for(int j=0;j<a.length();j++){
                    check(a.getJSONObject(j).getString("id").equals(b.getJSONObject(j).getString("id")),"extra order");
                    file(other,b.getJSONObject(j));files++;
                }
            }
        }
        check(n==other.list().length(),"trash excluded");
        JSONObject audit=other.audit();
        check(audit.getInt("checked")==files&&audit.getInt("damaged")==0&&audit.getJSONArray("bad").length()==0,"all files readable");
        check(other.packages().toString().equals(source.packages().toString()),"saved combinations including their order");
    }
    private static Book restart(Book b,File dir)throws Exception{
        byte[] data;
        try(Book.PreparedBackup backup=b.prepareBackup(BookCheck.pass)){
            ByteArrayOutputStream dest=new ByteArrayOutputStream();
            b.saveBackup(backup,new Book.BackupDestination(){
                public OutputStream write(){return dest;}
                public InputStream read(){return new ByteArrayInputStream(dest.toByteArray());}
            });
            data=dest.toByteArray();
        }
        Book local=BookCheck.open(dir);
        JSONObject health=local.health();
        check(health.getInt("dirty")==0&&health.getInt("removed")==0&&!health.getBoolean("packages"),"no phantom edits "+health);
        File temp=ContinuityChecks.dir("synthetic-restore-");
        Book receiver=FourChecks.open(temp);
        JSONObject plan=receiver.inspect(new ByteArrayInputStream(data),BookCheck.pass);
        check(plan.getInt("added")==health.getInt("count"),"backup preview covers live records");
        check(receiver.list().length()==0,"preview has no live records");
        receiver.applyRecovery(new JSONArray());
        receiver=FourChecks.open(temp);
        compare(local,receiver);
        plan=receiver.inspect(new ByteArrayInputStream(data),BookCheck.pass);
        check(plan.getInt("added")==0&&plan.getInt("same")==health.getInt("count")&&plan.getInt("packs")==0&&
              plan.getJSONArray("changes").length()==0,"repeat inspection is stable "+plan);
        receiver.cancelRecovery();
        return local;
    }
    public static void main(String[] args)throws Exception{
        if(args.length!=0)random.setSeed(Long.parseLong(args[0]));
        File root=ContinuityChecks.dir("synthetic-mix-");
        Book b=BookCheck.open(root);
        ArrayList<String> ids=new ArrayList<>();
        for(int i=0;i<28;i++){
            byte[] src=bytes();
            boolean only=i%9==8,personal=only||i%5==1;
            JSONObject x=only?b.register():b.stage(new ByteArrayInputStream(src));
            String id=x.getString("id");
            ids.add(id);if(!only)originals.put(id,src);
            x=copy(x).put("name","样本 "+i+" 🏆").put("kind",personal?"id":"career").put("number","000"+i)
              .put("date","2024-02-29").put("expires","2029-01-02").put("remind",30).put("note","换行\n&<>　"+i)
              .put("review",false).put("turn",i%4);
            b.save(x);
            if(!only&&personal){
                byte[] back=bytes();b.attach(id,new ByteArrayInputStream(back));
                originals.put(b.get(id).getJSONObject("back").getString("id"),back);
            }
            if(!only&&i%2==0){
                byte[] a=bytes();b.addFile(id,new ByteArrayInputStream(a),"附加材料 "+i,!personal);
                String rev=b.get(id).getJSONArray("extras").getJSONObject(0).getString("id");
                originals.put(rev,a);
                if(!personal){
                    b.activate(id,rev,new JSONObject().put("date","2027").put("number","0000R"+i));
                    if(i%4==0)b.activate(id,id,new JSONObject());
                }
            }
            if(!only)b.scan(id,new JSONObject(),"模拟识别原文 "+i);
            if(i%4==0)b.draft(copy(b.get(id)).put("name","草稿 "+i).put("date","2025-"));
            if(i%3==0)b.state(id,"star");
            if(i%7==4)b.state(id,"archive");
            if(i%7==5)b.state(id,"trash");
            if(i%7==6){
                b.pack(new JSONObject().put("name","材料").put("ids",new JSONArray().put(ids.get(0)).put(ids.get(3))),false);
                b=restart(b,root);
            }
        }
        for(int i=0;i<60;i++){
            String id=ids.get(random.nextInt(ids.size()));
            JSONObject x=b.get(id);
            if(x.optLong("trashed")>0)b.state(id,"undo");
            else switch(random.nextInt(6)){
                case 0:b.state(id,"star");break;
                case 1:b.state(id,"archive");break;
                case 2:b.state(id,"trash");break;
                case 3:b.draft(copy(x).put("name","编辑 "+i));break;
                case 4:b.abandon(id,false);break;
                default:b.save(copy(x).put("note","再次修改 "+i));break;
            }
            if(i%20==19)b=restart(b,root);
        }
        System.out.println("Round trip PASS "+checks+" in 7 cycles");
    }
}
