package cn.local.medalbook;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;

public class ContinuityChecks {
    static int checks;
    static void ok(boolean condition,String name){
        if(!condition)throw new AssertionError(name);
        System.out.println(++checks+" PASS "+name);
    }
    interface Task{void run()throws Exception;}
    static boolean blocked(Task t)throws Exception{
        try{t.run();return false;}catch(IOException ex){return true;}
    }
    static File dir(String prefix)throws Exception{
        Path root=Files.createDirectories(Paths.get("work/v48"));
        return Files.createTempDirectory(root,prefix).toFile();
    }
    static JSONObject copy(JSONObject value)throws Exception{return new JSONObject(value.toString());}
    static void catalogs()throws Exception{
        File dir=dir("copy-");Book book=BookCheck.open(dir);
        Path primary=dir.toPath().resolve("catalog.hc"),mirror=dir.toPath().resolve("catalog-copy.hc");
        ok(Files.exists(primary)&&Files.exists(mirror),"empty book ready before any import");
        String first=RepairChecks.add(book,1).getString("id"),second=RepairChecks.add(book,2).getString("id");
        Path file=book.original(first).toPath();
        byte[] bytes=Files.readAllBytes(file);
        FourChecks.change(book,first,"note","私密的虚构说明");
        book.draft(copy(book.get(first)).put("note","校对内容"));
        book.state(second,"trash");
        ok(!new String(Files.readAllBytes(mirror),"UTF-8").contains("虚构说明"),"secondary catalog not plaintext");
        Files.move(primary,dir.toPath().resolve("held-primary"));
        book=BookCheck.open(dir);
        ok(book.recoveredCatalog&&book.list().length()==2,"missing primary recovered");
        ok(book.get(first).getJSONObject("writing").getString("note").equals("校对内容"),"recent draft intact");
        ok(Arrays.equals(bytes,Files.readAllBytes(file))&&book.get(second).optLong("trashed")>0,"original untouched and trash retained");
        book.remove(second);
        Files.write(primary,new byte[]{0,1,2});
        book=BookCheck.open(dir);
        ok(book.recoveredCatalog&&book.list().length()==1&&!book.original(second).exists(),"purged item cannot come back from mirror");
        ok(book.audit().getInt("damaged")==0,"originals check after recovery");
        Files.write(mirror,new byte[]{0});
        book=BookCheck.open(dir);
        ok(!book.recoveredCatalog&&Files.size(mirror)>10&&!book.health().optBoolean("mirrorUnavailable"),"bad mirror recreated");
        byte[] live=Files.readAllBytes(primary);
        Files.move(mirror,dir.toPath().resolve("held-copy"));
        book=BookCheck.open(dir);
        ok(Files.isRegularFile(mirror)&&Arrays.equals(live,Files.readAllBytes(primary)),"interrupted mirror write recovered from valid primary");
        ok(blocked(()->FourChecks.open(dir))&&Arrays.equals(live,Files.readAllBytes(primary)),"wrong key cannot reset catalog");
        Files.write(primary,new byte[]{0});Files.write(mirror,new byte[]{1});
        ok(blocked(()->BookCheck.open(dir))&&Arrays.equals(bytes,Files.readAllBytes(file)),"both unreadable refuses cleanup");
        Files.move(primary,dir.toPath().resolve("damaged-main"));
        Files.move(mirror,dir.toPath().resolve("damaged-copy"));
        ok(Book.hasEncryptedData(dir)&&blocked(()->BookCheck.open(dir))&&Arrays.equals(bytes,Files.readAllBytes(file))&&!Files.exists(primary),"legacy missing catalog keeps encrypted originals");
        File dir2=dir("interrupt-");Book stage=BookCheck.open(dir2);
        String pending=stage.stage(new ByteArrayInputStream(new byte[]{5})).getString("id");
        Book restart=BookCheck.open(dir2);
        ok(restart.list().length()==0&&!restart.original(pending).exists(),"interrupted first import has a valid empty index");
    }
    static void edits()throws Exception{
        File dir=dir("edits-");Book b=BookCheck.open(dir);
        String id=RepairChecks.add(b,3).getString("id");
        b.draft(copy(b.get(id)).put("note","已修改"));
        b.state(id,"star");
        b=BookCheck.open(dir);
        ok(b.get(id).getJSONObject("writing").getBoolean("star"),"new favorite reflected in prior draft");
        b.save(copy(b.get(id).getJSONObject("writing")).put("id",id));
        ok(b.get(id).getBoolean("star")&&b.get(id).getString("note").equals("已修改"),"saving draft preserves favorite and note");
        b.draft(copy(b.get(id)).put("star",false));b.state(id,"star");
        ok(!b.get(id).has("writing"),"matching favorite edit no longer blocks version changes");
        b.state(id,"star");
        byte[] snapshot=FourChecks.backup(b);
        b.state(id,"star");b.draft(copy(b.get(id)).put("note","留在本机"));
        b.inspect(new ByteArrayInputStream(snapshot),BookCheck.pass);
        FourChecks.recover(b,id,"star");
        ok(b.get(id).getJSONObject("writing").getBoolean("star")&&b.get(id).getJSONObject("writing").getString("note").equals("留在本机"),"field restore keeps draft and newer favorite");
        JSONObject r=b.stage(new ByteArrayInputStream(new byte[]{8,7})).put("kind","award").put("name","待校对");
        b.pin(r);String key=r.getString("id");
        b.draft(copy(b.get(key)).put("name","临时校对名"));b.state(key,"trash");
        b=BookCheck.open(dir);b.state(key,"undo");
        ok(b.get(key).getJSONObject("writing").getString("name").equals("临时校对名")&&b.get(key).optBoolean("review"),"review draft survives trash and undo");
    }
    static void personal()throws Exception{
        File folder=dir("protected-");Book b=BookCheck.open(folder);
        JSONObject p=b.stage(new ByteArrayInputStream(new byte[]{6,6,6})).put("name","模拟证件").put("kind","id").put("privateImport",true);
        b.pin(p);String id=p.getString("id");
        ok(b.get(id).optBoolean("privateImport"),"explicit private route recorded");
        b.scan(id,new JSONObject().put("kind","award"),"合成文字");
        b.draft(copy(b.get(id)).put("note","测试草稿"));
        Book locked=BookCheck.open(folder);
        ok(locked.get(id).optBoolean("privateImport")&&!locked.get(id).has("raw")&&locked.get(id).getString("kind").equals("id"),"private review survives recognition and reopen");
        JSONObject wrong=copy(locked.get(id)).put("kind","award").put("privateImport",false).put("review",false);
        ok(blocked(()->locked.draft(wrong))&&blocked(()->locked.save(wrong)),"private review cannot become public in draft or save");
        locked.save(new JSONObject().put("id",id).put("kind","id").put("review",false));
        ok(locked.get(id).optBoolean("privateImport")&&blocked(()->Word.check(locked.get(id))),"saved private item excluded from public materials");
        byte[] backup=FourChecks.backup(locked);
        Book restored=BookCheck.open(dir("transfer-"));
        restored.restore(new ByteArrayInputStream(backup),BookCheck.pass);
        ok(restored.get(id).optBoolean("privateImport")&&blocked(()->restored.save(wrong)),"private flag follows backup");
        JSONObject guess=restored.stage(new ByteArrayInputStream(new byte[]{9})).put("kind","id").put("name","误分类图片");
        restored.pin(guess);restored.save(guess.put("kind","award").put("review",false));
        ok(restored.get(guess.getString("id")).getString("kind").equals("award"),"automatic suggestion remains correctable");
    }
    static void migration(String arg)throws Exception{
        File root=new File(new String(Files.readAllBytes(Paths.get(arg)),"UTF-8"));
        for(String where:new String[]{"local","restored"}){
            File sub=new File(root,where);
            Book b=FourChecks.open(sub);
            if(where.equals("restored"))b.restore(new FileInputStream(new File(root,"backup.hbk")),BookCheck.pass);
            String key=b.packages().getJSONObject(0).getJSONArray("ids").getString(0);
            JSONObject a=b.get(key);
            ok(a.getString("story").equals("四零一示例")&&a.getString("number").equals("000099")&&Arrays.equals(RepairChecks.content(b,Book.effective(a)),new byte[]{1,3,7}),"4.0.1 "+where+" active version, package and history");
            ok(new File(sub,"catalog-copy.hc").isFile()&&!b.health().optBoolean("mirrorUnavailable"),"mirror for 4.0.1 "+where);
        }
    }
    public static void main(String[] args)throws Exception{
        catalogs();edits();personal();
        if(args.length>0)migration(args[0]);
    }
}
