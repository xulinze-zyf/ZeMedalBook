package cn.local.medalbook;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.*;

public class ArchiveRegressionChecks {
    private static int count;
    private static final List<String> failures=new ArrayList<>();
    private static void check(boolean ok,String message){
        if(!ok)failures.add(message);
        count++;
    }
    private static File directory()throws Exception{return ContinuityChecks.dir("catalog-roundtrip-");}
    private static ByteArrayInputStream source(int n){return new ByteArrayInputStream(new byte[]{4,3,(byte)n});}
    private static JSONObject copy(JSONObject r)throws Exception{return new JSONObject(r.toString());}
    private static JSONObject pack(String id)throws Exception{
        return new JSONObject().put("name","同名组合").put("ids",new JSONArray().put(id));
    }
    private static JSONObject compare(Book b,byte[] backup)throws Exception{
        return b.inspect(new ByteArrayInputStream(backup),BookCheck.pass);
    }
    private static void folders()throws Exception{
        Book b=BookCheck.open(directory());
        JSONObject a=b.stage(source(1)).put("name","测试记录").put("kind","career");
        b.save(a);
        String id=a.getString("id");
        b.pack(pack(id),false);
        b.pack(pack(id),false);
        String original=b.packages().toString();
        byte[] archive=FourChecks.backup(b);
        File root=directory();
        Book other=BookCheck.open(root);
        check(compare(other,archive).getInt("packs")==2,"empty restore must offer both distinct saved combinations");
        other.applyRecovery(new JSONArray());
        check(other.packages().toString().equals(original),"empty restore keeps order and both combination identities");
        other=BookCheck.open(root);
        check(compare(other,archive).getInt("packs")==0,"repeat restore adds no extra copies");
        other.applyRecovery(new JSONArray());
        check(other.packages().length()==2,"both combinations survive reopen and repeat restore");
        JSONObject amended=copy(other.packages().getJSONObject(0)).put("name","本机调整");
        other.pack(amended,false);
        check(compare(other,archive).getInt("packs")==1,"combination with a colliding ID preserved under a new ID");
        other.applyRecovery(new JSONArray());
        check(other.packages().length()==3,"local edit and both backup combinations survive");
        check(compare(other,archive).getInt("packs")==0,"conflicting combination merge is idempotent");
        other.cancelRecovery();
    }
    private static void conflicts()throws Exception{
        File root=directory();
        Book b=BookCheck.open(root);
        JSONObject x=b.stage(source(2)).put("name","续证").put("kind","career");
        b.save(x);
        String id=x.getString("id");
        b.addFile(id,source(3),"新版",true);
        byte[] archive=FourChecks.backup(b);
        b.save(copy(b.get(id)).put("note","仅备注发生了变化"));
        JSONArray fields=compare(b,archive).getJSONArray("changes").getJSONObject(0).getJSONArray("fields");
        check(fields.length()==1&&"note".equals(fields.optString(0)),"no phantom changes to trash, OCR, attachments: "+fields);
        b.cancelRecovery();
        b=BookCheck.open(root);
        fields=compare(b,archive).getJSONArray("changes").getJSONObject(0).getJSONArray("fields");
        check(fields.length()==1&&"note".equals(fields.optString(0)),"same field choices after reopening: "+fields);
        b.cancelRecovery();
        b.state(id,"trash");
        fields=compare(b,archive).getJSONArray("changes").getJSONObject(0).getJSONArray("fields");
        check(fields.toString().contains("trashed"),"real deletion remains selectable");
        b.cancelRecovery();
        b.state(id,"undo");
        b.scan(id,new JSONObject(),"new text");
        fields=compare(b,archive).getJSONArray("changes").getJSONObject(0).getJSONArray("fields");
        check(fields.toString().contains("scan"),"actual OCR changes remain selectable");
        b.cancelRecovery();
        JSONObject rec=b.stage(source(4)).put("name","私密").put("kind","id").put("privateImport",true);
        b.save(rec);
        String privateId=rec.getString("id");
        try{b.addFile(privateId,source(5),"无法激活的续证",true);}catch(IOException expected){}
        check(!b.get(privateId).has("extras"),"private records cannot acquire unusable revisions");
        b.addFile(privateId,source(6),"附加证明",false);
        check(!b.get(privateId).getJSONArray("extras").getJSONObject(0).optBoolean("revision"),"regular private attachments work");
    }
    private static void limits()throws Exception{
        File root=directory();
        Book first=BookCheck.open(root);
        String id=BookCheck.add(first,"保留原始记录",new byte[]{1,2,3}).getString("id");
        for(int pages:new int[]{100001,0,-1}){
            Book candidate=new Book(root,new File(root,"private"),(file,small,data)->{
                data.put("ext","pdf").put("pages",pages);
                Files.write(small.toPath(),new byte[]{1,2});
            },BookCheck.key);
            boolean refused=false;
            try{candidate.save(candidate.stage(source(8)).put("name","越界 PDF"));}
            catch(IOException expected){refused=true;}
            check(refused,"unsupported page count refused before commit: "+pages);
            try{
                Book reloaded=BookCheck.open(root);
                check(reloaded.list().length()==1&&reloaded.get(id).getString("name").equals("保留原始记录"),"previous records after rejected import");
                check(reloaded.audit().getInt("damaged")==0,"no damage after rejected import");
            }catch(Book.CatalogUnavailable bad){
                check(false,"one PDF made both catalogs unreadable");
                break;
            }
        }
        File path=directory();
        Book sample=BookCheck.open(path);
        String a=BookCheck.add(sample,"测试",new byte[]{2}).getString("id");
        String longText=String.join("",Collections.nCopies(16020,"测"));
        try{sample.scan(a,new JSONObject(),longText);}catch(IOException expected){}
        try{
            Book after=BookCheck.open(path);
            check(after.get(a).optString("raw").length()<=16000,"long OCR retains a readable catalog");
        }catch(Book.CatalogUnavailable bad){check(false,"one long OCR result made both catalogs unreadable");}
    }
    private static void priorCatalog()throws Exception{
        File root=directory();
        Book b=BookCheck.open(root);
        byte[] source={8,2,1,3};
        String id=BookCheck.add(b,"旧版长文档",source).getString("id");
        JSONObject old=copy(b.get(id)).put("ext","pdf").put("pages",100001);
        byte[] catalog=new JSONObject().put("format","MedalBook/4").put("items",new JSONArray().put(old))
                .toString().getBytes("UTF-8");
        for(String name:new String[]{"catalog.hc","catalog-copy.hc"})
            Seal.write(new File(root,name),BookCheck.key,new ByteArrayInputStream(catalog),catalog.length);
        b=BookCheck.open(root);
        check(b.get(id).getInt("pages")==Book.PAGE_LIMIT&&b.get(id).optString("quality").contains("完整原件"),"recover a 4.3.1 oversized document with an explicit preview limit");
        check(Arrays.equals(source,RepairChecks.content(b,b.get(id))),"complete original retained");
        byte[] archive=FourChecks.backup(b);
        File dest=directory();
        Book recipient=new Book(dest,new File(dest,"private"),(file,small,data)->{
            data.put("ext","pdf").put("pages",100001);
            Files.write(small.toPath(),new byte[]{1,2});
        },BookCheck.key);
        check(recipient.restore(new ByteArrayInputStream(archive),BookCheck.pass)==1,"recovered long PDF can be restored");
        Book after=BookCheck.open(dest);
        check(after.get(id).getInt("pages")==Book.PAGE_LIMIT&&Arrays.equals(source,RepairChecks.content(after,after.get(id))),"reopen recovered long PDF without truncating original");
        check(Book.limitedText("测试🏅",3).equals("测试"),"preserve UTF-16 character boundaries");
    }
    private static void updates()throws Exception{
        Book b=BookCheck.open(directory());
        for(int i=0;i<15;i++){
            JSONObject x=b.stage(source(i%6)).put("name","测试项目 "+i);
            b.pin(x);
            b.scan(x.getString("id"),new JSONObject().put("name","自动识别 "+i),"模拟原文 "+i);
        }
        JSONArray snapshot=b.light();
        for(int i=0;i<snapshot.length();i++){
            JSONObject x=snapshot.getJSONObject(i),single=b.lightItem(x.getString("id"));
            check(single.toString().equals(x.toString())&&!single.has("raw")&&!single.has("sha256")&&!single.has("finger"),
                 "one-row OCR event matches full state and omits raw fields "+i);
        }
    }
    private static void tagWhileScanning()throws Exception{
        File root=directory();
        Book b=BookCheck.open(root);
        JSONObject first=b.stage(source(30)).put("name","竞赛 A").put("category","旧类");
        b.save(first);
        JSONObject second=b.stage(source(31)).put("name","竞赛 B").put("category","旧类 B");
        b.save(second);
        JSONObject imported=b.stage(source(32)).put("name","待校对");
        b.pin(imported);
        String a=first.getString("id"),c=second.getString("id"),other=imported.getString("id");
        JSONArray pair=new JSONArray().put(a).put(c);
        b.tag(pair,"新标签");
        b.scan(other,new JSONObject().put("name","后台识别完成").put("issuer","示例学校"),"示例原文");
        boolean undone=true;
        try{b.undoTag();}catch(IOException ex){undone=false;}
        check(undone&&"旧类".equals(b.get(a).optString("category"))&&"旧类 B".equals(b.get(c).optString("category")),
                "immediate tag undo survives an unrelated OCR callback");
        check("后台识别完成".equals(b.get(other).optString("name"))&&"示例原文".equals(b.get(other).optString("raw")),"undo keeps OCR result");
        boolean twice=true;
        try{b.undoTag();}catch(IOException ex){twice=false;}
        check(!twice,"undo remains single-use");
        b.tag(pair,"第二次");b.state(c,"trash");
        boolean stale=true;
        try{b.undoTag();}catch(IOException ex){stale=false;}
        check(!stale&&b.get(c).optLong("trashed")>0&&"第二次".equals(b.get(a).optString("category")),"overlapping changes invalidate the complete undo");
        b.state(c,"undo");
        b.tag(pair,"共同");b.tag(new JSONArray().put(c),"仅第二份");
        b.state(other,"trash");
        try{b.undoTag();}catch(IOException ignored){}
        b=BookCheck.open(root);
        check("共同".equals(b.get(c).optString("category"))&&"共同".equals(b.get(a).optString("category"))&&b.get(other).optLong("trashed")>0,
                "only latest batch reverts without resurrecting unrelated rows");
    }
    private static void retainedFiles()throws Exception{
        File root=directory();
        Book b=BookCheck.open(root);
        JSONObject src=b.stage(source(40)).put("name","背面测试").put("kind","id");
        String id=src.getString("id");
        b.save(src);
        byte[] older=FourChecks.backup(b);
        b.attach(id,source(41));
        b.addFile(id,source(42),"仅本机附件",false);
        JSONObject initial=compare(b,older);
        check(initial.getJSONArray("changes").length()==0&&initial.optInt("retained")==1,
                "older backup cannot offer a no-op deletion of the existing back or attachments");
        b.cancelRecovery();
        b.save(copy(b.get(id)).put("note","本机备注"));
        JSONObject plan=compare(b,older);
        JSONArray fields=plan.getJSONArray("changes").getJSONObject(0).getJSONArray("fields");
        check(fields.length()==1&&"note".equals(fields.optString(0))&&plan.optInt("retained")==1,
                "only effective field updates are selectable, without a false removal");
        FourChecks.recover(b,id,"note");
        b=BookCheck.open(root);
        check(b.get(id).getString("note").isEmpty()&&b.audit().getInt("checked")==3&&b.get(id).has("back"),
                "restore of the note keeps both local files");
        byte[] complete=FourChecks.backup(b);
        b.addFile(id,source(43),"后来增加的文件",false);
        check(compare(b,complete).getJSONArray("changes").length()==0,
                "a proper subset of local attachments does not offer an ineffective replacement");
        b.cancelRecovery();
        String removed=b.get(id).getJSONArray("extras").getJSONObject(0).getString("id");
        b.removeFile(id,removed);
        JSONObject addBack=compare(b,complete).getJSONArray("changes").getJSONObject(0);
        check(addBack.getJSONArray("fields").toString().contains("extras"),"an actual missing backup attachment remains selectable");
        FourChecks.recover(b,id,"extras");
        check(b.get(id).getJSONArray("extras").length()==2&&b.audit().getInt("checked")==4,
                "local and backup attachments both remain after union");
        check(compare(b,complete).getJSONArray("changes").length()==0,"repeat restore no longer advertises removal");
        b.cancelRecovery();
    }
    private static void refusesChangedSource(Book b,JSONObject request,String reason)throws Exception{
        try{Packet.records(b,request);check(false,"unexpected export: "+reason);}
        catch(IOException expected){check(true,reason);}
    }
    private static void exportSources()throws Exception{
        Book b=BookCheck.open(directory());
        JSONObject p=b.stage(source(1)).put("kind","id").put("privateImport",true).put("name","合成证件");
        b.save(p);
        String id=p.getString("id");b.attach(id,source(2));
        String firstBack=b.get(id).getJSONObject("back").getString("id");
        JSONObject pdf=new JSONObject().put("ids",new JSONArray().put(id)).put("mode","pdf")
            .put("privateCopy",true).put("back",true).put("sources",new JSONArray().put(firstBack));
        check(Packet.records(b,pdf).get(0).getString("id").equals(firstBack),"exact private side selected");
        b.detach(id);
        refusesChangedSource(b,pdf,"removed back");
        b.attach(id,source(3));
        refusesChangedSource(b,pdf,"different back on the same record");
        refusesChangedSource(b,copy(pdf).put("back",false),"front substituted for the back");
        pdf.put("sources",new JSONArray().put(b.get(id).getJSONObject("back").getString("id")));
        check(Packet.records(b,pdf).size()==1,"newly previewed replacement side");
        refusesChangedSource(b,copy(pdf).put("privateCopy",false),"private document in ordinary material pack");
        refusesChangedSource(b,copy(pdf).put("mode","text"),"private copy format");
        JSONObject doc=BookCheck.add(b,"合成证明",new byte[]{17,2});
        String key=doc.getString("id");
        JSONObject opts=new JSONObject().put("ids",new JSONArray().put(key)).put("mode","proof");
        refusesChangedSource(b,opts,"unidentified source");
        opts.put("sources",new JSONArray().put(key));
        check(Packet.records(b,opts).get(0).getString("id").equals(key),"matching original");
        b.addFile(key,source(4),"续版",true);
        String next=b.get(key).getJSONArray("extras").getJSONObject(0).getString("id");
        b.activate(key,next,new JSONObject());
        refusesChangedSource(b,opts,"version switched after preview");
        opts.put("sources",new JSONArray().put(next));
        check(Packet.records(b,opts).get(0).getString("id").equals(next),"current version with fresh preview");
        b.state(key,"trash");
        refusesChangedSource(b,opts,"trashed after preview");
    }
    private static void storageFailures()throws Exception{
        Book origin=BookCheck.open(directory());
        String one=BookCheck.add(origin,"备份第一份",new byte[]{11,18}).getString("id");
        String two=BookCheck.add(origin,"备份第二份",new byte[]{16,24}).getString("id");
        byte[] archive=FourChecks.backup(origin);
        File dir=directory();
        // Report enough space only for the first original. Do not fill a real disk.
        File limited=new File(dir.getPath()){
            int reads;
            @Override public long getUsableSpace(){return ++reads==1?1L<<30:0L;}
        };
        Book b=BookCheck.open(limited);
        String keep=BookCheck.add(b,"本机原件",new byte[]{5,6}).getString("id");
        try{compare(b,archive);check(false,"insufficient space should stop staging");}
        catch(IOException ex){check(ex.getMessage().contains("剩余空间不足"),"restore reports insufficient space");}
        check(b.list().length()==1&&b.get(keep).optString("name").equals("本机原件"),"local record unchanged");
        for(String key:new String[]{one,two})
            check(!b.original(key).exists()&&!b.thumb(key).exists(),"partial restore must leave no new files");
        check(Objects.requireNonNull(new File(dir,"private").list()).length==0,"partial restore cleaned temporary files");
        b=BookCheck.open(dir);
        check(b.restore(new ByteArrayInputStream(archive),BookCheck.pass)==2,"retry on normal storage succeeds");
        check(b.audit().getInt("damaged")==0&&b.list().length()==3,"complete retry validates");
        b.state(two,"trash");
        File mirror=new File(dir,"catalog-copy.hc"),held=new File(dir,"held-copy"),barrier=new File(mirror,"busy");
        File primary=new File(dir,"catalog.hc");
        byte[] before=Files.readAllBytes(primary.toPath());
        Files.move(mirror.toPath(),held.toPath());
        Files.createDirectory(mirror.toPath());
        Files.write(barrier.toPath(),new byte[]{1});
        try{
            try{b.state(one,"trash");check(false,"trash should be refused");}
            catch(IOException expected){check(b.get(one).optLong("trashed")==0,"failed trash rolls back");}
            try{b.pack(pack(one),false);check(false,"pack should be refused");}
            catch(IOException expected){check(b.packages().length()==0,"failed pack rolls back");}
            try{b.remove(two);check(false,"deletion should be refused");}
            catch(IOException expected){
                check(b.get(two).optLong("trashed")>0&&b.original(two).isFile()&&b.thumb(two).isFile(),
                    "failed permanent deletion preserves original and cover");
            }
            check(Arrays.equals(before,Files.readAllBytes(primary.toPath())),"primary not changed by failed commits");
        }finally{
            Files.delete(barrier.toPath());Files.delete(mirror.toPath());Files.move(held.toPath(),mirror.toPath());
        }
        b=BookCheck.open(dir);
        check(b.list().length()==3&&b.audit().getInt("damaged")==0,"all original files reopen after a blocked write");
        b.state(two,"undo");
        check(BookCheck.open(dir).get(two).optLong("trashed")==0,"retry after mirror is available succeeds");
    }
    public static void main(String[] args)throws Exception{
        exportSources();
        storageFailures();
        retainedFiles();
        tagWhileScanning();
        folders();conflicts();limits();priorCatalog();updates();
        if(!failures.isEmpty())throw new AssertionError(String.join("\n",failures));
        System.out.println("Archive regression PASS "+count);
    }
}
