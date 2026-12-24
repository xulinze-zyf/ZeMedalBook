package cn.local.medalbook;
import java.io.*;import java.nio.file.*;import java.util.*;import org.json.*;
public class RepairChecks {
 static int passed;
 static void ok(boolean b,String m){if(!b)throw new AssertionError(m);System.out.println(++passed+" PASS "+m);}
 static JSONObject add(Book b,int n)throws Exception{
    JSONObject r=b.stage(new ByteArrayInputStream(new byte[]{4,3,(byte)n})).put("kind","career").put("name","档案样本 "+n);
    b.save(r);return b.get(r.getString("id"));
 }
 static int fixes(Book b,byte[] backup)throws Exception{
    return b.inspect(new ByteArrayInputStream(backup),BookCheck.pass).getInt("repairs");
 }
 static boolean clean(File dir){return dir.listFiles(f->f.getName().endsWith(".part")).length==0;}
 static byte[] content(Book b,JSONObject x)throws Exception{
    ByteArrayOutputStream out=new ByteArrayOutputStream();b.export(x,out);return out.toByteArray();
 }
 public static void main(String[] args)throws Exception{
    File path=new File("work/v48");path.mkdirs();
    File root=Files.createTempDirectory(path.toPath(),"repair-").toFile();
    File dir=new File(root,"album");Book b=BookCheck.open(dir);
    JSONObject a=add(b,1),second=add(b,2);String id=a.getString("id"),id2=second.getString("id");
    b.addFile(id,new ByteArrayInputStream(new byte[]{11,8,7}),"版本 A",true);
    String file=b.get(id).getJSONArray("extras").getJSONObject(0).getString("id");
    b.activate(id,file,new JSONObject().put("number","0022").put("expires","2030-08-01"));
    byte[] backup=FourChecks.backup(b);
    byte[] other=Files.readAllBytes(b.original(id2).toPath());
    Files.delete(b.thumb(id).toPath());
    b=BookCheck.open(dir);
    ok(b.cover(id).length>0&&b.list().length()==2,"missing thumbnail regenerated on startup");
    Files.write(b.thumb(id2).toPath(),new byte[]{0});
    ok(b.audit().getInt("repairable")==1,"damaged thumbnail detected");
    ok(b.audit(true).getInt("rebuilt")==1&&Arrays.equals(other,Files.readAllBytes(b.original(id2).toPath())),"regenerate thumbnail without touching original");
    Files.delete(b.original(id).toPath());
    Files.write(b.original(file).toPath(),new byte[]{0,0,0});
    Files.write(b.thumb(file).toPath(),new byte[]{0});
    b=BookCheck.open(dir);
    ok(b.list().length()==2&&b.health().getInt("damaged")>=1,"missing original does not block entire book");
    ok(b.audit().getInt("damaged")==2&&content(b,b.get(id2))[2]==2,"unaffected rows accessible");
    ok(fixes(b,backup)==2&&!b.original(id).exists()&&b.original(file).length()==3,"preview identifies damaged files without committing");
    b.cancelRecovery();ok(clean(dir)&&!b.original(id).exists(),"cancel clears staged copies");
    fixes(b,backup);b.applyRecovery(new JSONArray(),false);
    ok(b.audit().getInt("damaged")==2&&clean(dir),"explicitly skip repairs");
    try{fixes(b,Arrays.copyOf(backup,backup.length-1));throw new AssertionError("truncated accepted");}catch(IOException expected){}
    ok(clean(dir)&&!b.original(id).exists()&&b.original(file).length()==3,"invalid archive cannot modify local files");
    fixes(b,backup);b.state(id2,"star");
    try{b.applyRecovery(new JSONArray());throw new AssertionError("stale acceptance");}catch(IOException expected){}
    ok(!b.original(id).exists()&&clean(dir),"stale plan aborted");
    FourChecks.change(b,id,"note","新备注");
    fixes(b,backup);b.applyRecovery(new JSONArray(),true);
    ok(b.repaired==2&&b.audit().getInt("damaged")==0&&clean(dir),"confirmed repair back to verified state");
    b=BookCheck.open(dir);
    ok("新备注".equals(b.get(id).getString("note"))&&b.get(id2).getBoolean("star"),"repair preserves local changes");
    ok(Arrays.equals(content(b,b.get(id)),new byte[]{4,3,1})&&Arrays.equals(content(b,Book.effective(b.get(id))),new byte[]{11,8,7}),"byte-exact primary and active revision");
    ok(Arrays.equals(other,Files.readAllBytes(b.original(id2).toPath())),"valid neighbor not rewritten");
    ok(fixes(b,backup)==0,"no repeat repair requested");b.cancelRecovery();
    b.draft(new JSONObject(b.get(id).toString()));ok(!b.get(id).has("writing"),"no empty edit lock");
    b.draft(new JSONObject(b.get(id).toString()).put("name","草稿"));ok(b.get(id).has("writing"),"real drafts saved");
    b.draft(new JSONObject(b.get(id).toString()));ok(!b.get(id).has("writing"),"undo edits clears stale draft");
    b.state(id2,"trash");JSONObject again=b.stage(new ByteArrayInputStream(new byte[]{4,3,2}));
    ok(b.duplicate(again).isEmpty(),"item in trash does not block reimport");b.discard();b.state(id2,"undo");
    again=b.stage(new ByteArrayInputStream(new byte[]{4,3,2}));ok(b.duplicate(again).equals(id2),"active duplicate still detected");b.discard();
    for(String s:new String[]{"居民身份证\n有效期限：2020.01.01-长期","职业资格证书\n有效期：2025年1月1日至永久","执业证书\n有效期：2026-01-01—终身"}){
      JSONObject r=Suggest.parse(s,"");ok(r.optBoolean("indefinite")&&!r.has("expires")&&!r.has("date"),"no bogus expiry for lifetime range");
    }
    ok(Suggest.parse("获奖日期：2026-05","").getString("date").equals("2026-05"),"ISO month date");
    ok(!Suggest.parse("有效期：2026-02-30","").has("expires"),"reject invalid day");
    JSONObject cet=Suggest.parse("英语四级成绩报告单\n总分：528","");
    ok(cet.optString("kind").equals("career")&&cet.optString("score").equals("528"),"abbreviated CET");
    if(args.length>0){
        File old=new File(new String(Files.readAllBytes(Paths.get(args[0])),"UTF-8"));
        for(String n:new String[]{"local","restored"}){
            Book b4=FourChecks.open(new File(old,n));
            if(n.equals("restored"))b4.restore(new FileInputStream(new File(old,"backup.hbk")),BookCheck.pass);
            JSONObject r=b4.get(b4.packages().getJSONObject(0).getJSONArray("ids").getString(0));
            ok(r.getString("location").equals("书柜")&&r.getString("number").equals("000099")&&r.getString("story").equals("示例经历")&&Arrays.equals(content(b4,Book.effective(r)),new byte[]{1,3,7}),"v4 "+n+" migration with active version");
        }
    }
 }
}
