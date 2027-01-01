package cn.local.medalbook;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.json.*;

/** Offline v4.4 regressions. Includes an older catalog and interrupted review. */
public final class ExperienceChecks {
    private static int checks;
    private static void expect(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
        checks++;
    }
    private static String pin(Book b,byte value)throws Exception{
        JSONObject r=b.stage(new ByteArrayInputStream(new byte[]{value})).put("name","合成档案 "+value).put("kind","award");
        b.pin(r);return r.getString("id");
    }
    private static void review()throws Exception{
        File dir=ContinuityChecks.dir("review-");
        Book b=BookCheck.open(dir);
        String first=pin(b,(byte)1),second=pin(b,(byte)2),third=pin(b,(byte)3);
        expect(b.reviewPosition().length()==0,"old catalog can open without a cursor");
        b.draft(new JSONObject().put("id",first).put("kind","award").put("name","我的修改"));
        b.scan(first,new JSONObject().put("name","识别标题"),"三好学生 荣誉证书");
        b.reviewPosition(new JSONObject().put("ids",new JSONArray().put(first).put(second).put(third).put(first).put(Book.id()))
                .put("at",second).put("later",new JSONArray().put(first).put(Book.id())).put("extra","不应保存"));
        b=BookCheck.open(dir);
        JSONObject cursor=b.reviewPosition();
        expect(cursor.length()==3&&second.equals(cursor.optString("at")),"cursor reopens without unknown fields");
        expect(cursor.getJSONArray("ids").length()==3&&first.equals(cursor.getJSONArray("ids").getString(0)),"ordered, unique, known ids");
        expect(cursor.getJSONArray("later").length()==1&&first.equals(cursor.getJSONArray("later").getString(0)),"skipped ids");
        JSONObject row=b.get(first),light=b.lightItem(first);
        expect("我的修改".equals(row.getJSONObject("writing").getString("name")),"late OCR preserves typed draft");
        expect(light.optBoolean("hasReviewText")&&!light.has("raw")&&!light.optBoolean("hasRaw"),"light catalog exposes availability only");
        expect(Book.visibleRaw(row).isEmpty()&&"三好学生 荣誉证书".equals(Book.reviewText(row)),"pending OCR restricted to editor");
        for(String key:new String[]{"privateImport","archived","textOnly","trashed","back","kind","writing","review"}){
            JSONObject altered=new JSONObject(row.toString());
            Object value=true;
            if(key.equals("trashed"))value=1L;
            if(key.equals("back"))value=new JSONObject();
            if(key.equals("kind"))value="id";
            if(key.equals("writing"))value=new JSONObject().put("kind","id");
            if(key.equals("review"))value=false;
            expect(Book.reviewText(altered.put(key,value)).isEmpty(),"editor guard "+key);
        }
        b.scan(second,new JSONObject().put("kind","id"),"证件识别文本");
        expect(!b.get(second).has("raw")&&!b.lightItem(second).optBoolean("hasReviewText"),"private scan discarded");
        b.save(new JSONObject().put("id",third).put("name","已校对").put("review",false));
        expect(!b.get(third).optBoolean("review")&&!b.get(third).has("writing"),"save ends review");
        b.reviewPosition(new JSONObject());
        expect(BookCheck.open(dir).reviewPosition().length()==0,"finished queue cleared");
        b.reviewPosition(new JSONObject().put("ids",new JSONArray().put(first)).put("at",first));
        File file=new File(dir,"review-position.hc");
        expect(file.isFile(),"local cursor file");
        Files.write(file.toPath(),new byte[]{1,2,3});
        b=BookCheck.open(dir);
        expect(b.reviewPosition().length()==0&&b.list().length()==3,"unreadable cursor cannot block startup");
        expect("我的修改".equals(b.get(first).getJSONObject("writing").optString("name")),"cursor loss independent of drafts");
    }
    private static JSONObject prefs()throws Exception{
        return new JSONObject().put("theme","jade").put("hidePacks",true).put("hideWall",false)
            .put("frame","gold").put("wall","sage").put("watermark","仅供合成测试")
            .put("starts",new JSONObject().put("大学",2022).put("高中",2019).put("初中",88).put("随意阶段",2009))
            .put("autumn",9).put("spring",2).put("lock",false).put("backupGuideAfter",45)
            .put("backupInterval",7).put("uri","private").put("notifications",true);
    }
    private static void options()throws Exception{
        JSONObject portable=Book.portable(prefs());
        expect(portable.length()==9&&portable.getJSONObject("starts").length()==2,"only nine portable setting keys");
        expect(!portable.has("lock")&&!portable.has("backupInterval")&&!portable.has("uri")&&!portable.has("backupGuideAfter"),"no device controls");
        JSONObject bad=new JSONObject().put("theme","<script>").put("wall",1).put("frame","red").put("hideWall","true")
            .put("hidePacks",1).put("starts",new JSONObject().put("大学",2100.5).put("初中","2019"))
            .put("spring",6).put("autumn",3).put("watermark","abc\ntext").put("__proto__",new JSONObject());
        expect(Book.portable(bad).length()==0,"bad values safely ignored");
        expect(Book.portable(bad.put("watermark",String.join("",Collections.nCopies(41,"字")))).length()==0,"long watermark omitted");
        expect(Book.portable(new JSONObject().put("starts",new JSONObject()).put("watermark","")).length()==2,"intentional clears survive");
        File src=ContinuityChecks.dir("prefs-source-"),dst=ContinuityChecks.dir("prefs-target-");
        Book b=BookCheck.open(src),dest=BookCheck.open(dst);
        byte[] image=new byte[420000];new Random(440).nextBytes(image);
        BookCheck.add(b,"合成测试",image);
        String id=pin(b,(byte)8);
        b.reviewPosition(new JSONObject().put("ids",new JSONArray().put(id)).put("at",id));
        byte[] before=FourChecks.backup(b);
        b.settings(prefs());
        expect(b.health().optBoolean("options"),"portable edits visible in backup status");
        List<String> stages=new ArrayList<>();
        b.progress((stage,done,total)->{
            if(total<0||done<0||done>total)throw new AssertionError("progress bounds");
            stages.add(stage+" "+done+"/"+total);
        });
        SafeBackupChecks.Destination store=new SafeBackupChecks.Destination("ok");
        try(Book.PreparedBackup prepared=b.prepareBackup(BookCheck.pass)){
            expect(!prepared.preferencesSkipped,"portable options fit");
            b.settings(prefs().put("theme","dark"));
            b.saveBackup(prepared,store);
        }
        expect(b.health().optBoolean("options"),"late setting change stays pending after verification");
        b.settings(prefs().put("backupGuideAfter",909));
        expect(!b.health().optBoolean("options"),"device-only change ignored");
        byte[] data=store.saved.toByteArray();
        expect(stages.contains("加密档案 1/2")&&stages.contains("加密档案 2/2"),"archive counts");
        for(String label:new String[]{"校验临时备份","检查待写入文件","写入备份","回读校验"}){
            expect(stages.contains(label+" 0/"+data.length)&&stages.contains(label+" "+data.length+"/"+data.length),"measured bytes "+label);
        }
        dest.settings(new JSONObject().put("theme","navy").put("lock",true).put("backupGuideAfter",35));
        dest.progress((stage,done,total)->stages.add(stage+" "+done+"/"+total));
        JSONObject check=dest.inspect(new ByteArrayInputStream(before),BookCheck.pass);
        expect(!check.optBoolean("hasPreferences"),"old archives can omit preferences");
        dest.cancelRecovery();
        check=dest.inspect(new ByteArrayInputStream(data),BookCheck.pass);
        expect(check.optBoolean("hasPreferences")&&check.optInt("added")==2,"offer restore separately");
        expect(!check.toString().contains("仅供合成测试")&&!check.has("preferences"),"inspection does not expose settings");
        dest.cancelRecovery();
        expect(dest.list().length()==0&&dest.settings().optString("theme").equals("navy"),"verify-only leaves state untouched");
        dest.inspect(new ByteArrayInputStream(data),BookCheck.pass);
        expect(dest.applyRecovery(new JSONArray(),true)==2&&!dest.preferencesApplied,"default restore preserves existing options");
        expect(dest.settings().optString("theme").equals("navy")&&dest.reviewPosition().length()==0,"no cursor in new device");
        dest.reviewPosition(new JSONObject().put("ids",new JSONArray().put(id)).put("at",id).put("later",new JSONArray().put(id)));
        check=dest.inspect(new ByteArrayInputStream(data),BookCheck.pass);
        expect(check.optInt("added")==0&&check.optBoolean("hasPreferences"),"preference-only restore possible");
        expect(dest.applyRecovery(new JSONArray(),true,true)==0&&dest.preferencesApplied&&!dest.preferencesFailed,"opt-in applies preferences alone");
        JSONObject local=BookCheck.open(dst).reviewPosition();
        expect(id.equals(local.optString("at"))&&id.equals(local.getJSONArray("later").getString(0)),"preferences restore preserves local progress");
        JSONObject now=BookCheck.open(dst).settings();
        expect(now.optString("theme").equals("jade")&&now.optString("watermark").equals("仅供合成测试")&&now.getJSONObject("starts").getInt("大学")==2022,"round trip uses staged settings");
        expect(now.optBoolean("lock")&&now.optInt("backupGuideAfter")==35&&!now.has("uri"),"preserve local controls");
        File badTarget=ContinuityChecks.dir("failed-preferences-");
        Book fail=BookCheck.open(badTarget);
        fail.inspect(new ByteArrayInputStream(data),BookCheck.pass);
        Files.write(new File(badTarget,"options.hc").toPath(),new byte[]{9,8});
        expect(fail.applyRecovery(new JSONArray(),true,true)==2&&fail.preferencesFailed&&!fail.preferencesApplied,"personal settings failure separately reported");
        expect(BookCheck.open(badTarget).audit().optInt("damaged")==0,"settings failure cannot discard committed originals");
        try(Book.PreparedBackup prepared=fail.prepareBackup(BookCheck.pass)){
            expect(prepared.preferencesSkipped,"unreadable options never prevent a backup");
        }
    }
    public static void main(String[] args)throws Exception{
        review();options();System.out.println("Experience checks passed "+checks);
    }
}
