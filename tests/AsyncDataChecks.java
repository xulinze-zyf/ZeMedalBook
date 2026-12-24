package cn.local.medalbook;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import static cn.local.medalbook.ContinuityChecks.*;

public class AsyncDataChecks {
    static File folder()throws Exception{return dir("async-");}
    static JSONObject light(Book b)throws Exception{return b.light().getJSONObject(0);}
    static void drafts()throws Exception{
        File local=folder();
        Book b=BookCheck.open(local);
        JSONObject first=RepairChecks.add(b,21);
        String id=first.getString("id");
        JSONObject edit=copy(first).put("date","2025-02-30").put("seq",8).put("note","先保留备注");
        ok(blocked(()->b.save(edit)),"invalid date rejected");
        b.draft(edit);
        Book reopen=BookCheck.open(local);
        JSONObject row=reopen.get(id),writing=row.getJSONObject("writing");
        ok(writing.getString("date").equals("2025-02-30")&&writing.getString("note").equals("先保留备注"),"recover unfinished correction after reopen");
        ok(!writing.has("seq")&&!row.has("seq")&&row.optString("note").isEmpty()&&row.optString("date").isEmpty(),"no transient ids or unapproved field edits");
        reopen.draft(copy(edit).put("seq",9));
        ok(reopen.get(id).getJSONObject("writing").toString().equals(writing.toString()),"identical retry stable");
        edit.put("date","2024-02-29").put("note","已校对").put("name","手工更正");
        reopen.save(edit);
        ok(!reopen.get(id).has("writing")&&!reopen.get(id).has("seq"),"approved data clears draft");
        reopen.scan(id,new JSONObject().put("name","旧名").put("date","2025-01-02"),"原文",0);
        row=reopen.get(id);
        ok(row.getString("name").equals("手工更正")&&row.getString("date").equals("2024-02-29")&&row.getString("note").equals("已校对"),"late OCR preserves manual edits");
        ok(Book.visibleRaw(row).equals("原文")&&light(reopen).optBoolean("hasRaw")&&!light(reopen).has("raw"),"raw text loaded only on demand");
        reopen.state(id,"trash");
        reopen.scan(id,new JSONObject(),"不应写回",0);
        ok(blocked(()->reopen.draft(edit))&&!reopen.get(id).has("writing"),"no draft acknowledgement in trash");
        ok(!light(reopen).getBoolean("hasRaw")&&Book.visibleRaw(reopen.get(id)).isEmpty()&&Book.sensitiveOutput(reopen.get(id)),"trash hides text and private names");
        reopen.state(id,"undo");
        ok(Book.visibleRaw(reopen.get(id)).equals("原文"),"trash race did not replace text");
        reopen.state(id,"trash");reopen.remove(id);
        ok(blocked(()->reopen.draft(edit))&&reopen.list().length()==0,"discarded item stays deleted");
    }
    static void privateText()throws Exception{
        Book b=BookCheck.open(folder());JSONObject first=RepairChecks.add(b,22);
        String id=first.getString("id");
        b.scan(id,new JSONObject(),"旧原文",0);
        ok(!Book.sensitiveOutput(b.get(id))&&light(b).getBoolean("hasRaw"),"ordinary card has text");
        JSONObject privateDraft=copy(first).put("kind","id");
        b.draft(privateDraft);
        ok(!light(b).getBoolean("hasRaw")&&Book.visibleRaw(b.get(id)).isEmpty(),"private draft blocks stored text");
        ok(Book.sensitiveOutput(Book.side(b.get(id),false)),"generic file name for private draft");
        b.abandon(id,false);
        ok(Book.visibleRaw(b.get(id)).equals("旧原文"),"abandon restores ordinary access");
        b.draft(privateDraft);
        b.scan(id,new JSONObject(),"本次不留",0);
        ok(!b.get(id).has("raw")&&!light(b).optBoolean("hasRaw"),"no OCR retained when draft is private");
        b.abandon(id,false);
        b.scan(id,new JSONObject().put("kind","id"),"不留存",0);
        ok(!b.get(id).has("raw")&&!light(b).getBoolean("hasRaw"),"private OCR suggestion has no empty raw-text button");
        b.scan(id,new JSONObject(),"一般原文",0);
        b.save(privateDraft);
        ok(!b.get(id).has("raw")&&Book.sensitiveOutput(b.get(id)),"confirmed identity card drops earlier OCR");
        for(String key:new String[]{"privateImport","textOnly","review","back"}){
            JSONObject row=copy(first).put("raw","临时原文").put(key,true);
            ok(Book.sensitiveOutput(row)&&Book.visibleRaw(row).isEmpty(),"hidden text and name for "+key);
        }
    }
    static void compatibility(String path)throws Exception{
        File source=new File(new String(Files.readAllBytes(Paths.get(path)),"UTF-8"));
        File local=folder();
        for(File f:new File(source,"old").listFiles())if(f.isFile())Files.copy(f.toPath(),new File(local,f.getName()).toPath());
        Book old=FourChecks.open(local),restored=FourChecks.open(folder());
        try(InputStream in=new FileInputStream(new File(source,"old.hbk"))){restored.restore(in,BookCheck.pass);}
        for(Book b:new Book[]{old,restored}){
            String id=b.packages().getJSONObject(0).getJSONArray("ids").getString(0);
            JSONObject row=b.get(id);
            ok(row.getString("number").equals("0008842")&&Book.visibleRaw(row).equals("模拟识别文本")&&light(b).getBoolean("hasRaw"),"4.0.4 local/HBK number and OCR");
            ok(row.getJSONObject("writing").getString("note").equals("旧版草稿"),"4.0.4 local/HBK draft");
            ok(Arrays.equals(RepairChecks.content(b,Book.effective(row)),new byte[]{9,7,6}),"4.0.4 local/HBK active renewal");
        }
    }
    public static void main(String[] args)throws Exception{
        drafts();privateText();
        if(args.length==1)compatibility(args[0]);
    }
}
