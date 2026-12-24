package cn.local.medalbook;
import java.io.*;import java.nio.file.*;import java.util.*;import javax.crypto.spec.SecretKeySpec;
import java.awt.image.BufferedImage;import javax.imageio.ImageIO;
import org.json.*;

public class NewChecks{
 static int count;
 static void ok(boolean value,String test){
    if(!value)throw new AssertionError(test);
    System.out.println(++count+" PASS "+test);
 }
 static JSONObject clone(JSONObject x)throws Exception{return new JSONObject(x.toString());}
 static JSONObject parse(String s)throws Exception{return Suggest.parse(s,"");}
 static ByteArrayInputStream sample(int i){return new ByteArrayInputStream(new byte[]{1,2,(byte)i});}
 static Book open(File f)throws Exception{
    return new Book(f,new File(f,"cache"),BookCheck.preview,new SecretKeySpec(new byte[32],"AES"));
 }
 public static void main(String[] args)throws Exception{
    File base=new File("work/v48");base.mkdirs();
    File root=Files.createTempDirectory(base.toPath(),"current-").toFile();
    ok(parse("毕业证书\n发证学校：中央民族大学").optString("kind").equals("school"),"school keyword");
    ok(parse("居民身份证\n姓名：虚构样本").optString("kind").equals("id"),"identity keyword");
    for(String label:new String[]{"有效期至","有效期截止日期","有效期限至","届满日","有效期","有效期截至","有效期截止日","到期日期"}){
        JSONObject a=parse("职业资格证书\n"+label+"：2030年06月30日");
        ok(!a.has("date")&&a.optString("expires").equals("2030-06-30"),"expiry "+label);
    }
    JSONObject check=parse("职业资格证书\n签发日期：2026年5月1日\n有效期截止日期：2030年6月30日");
    ok(check.getString("date").equals("2026-05-01")&&check.getString("expires").equals("2030-06-30"),"two dates");
    ok(parse("职业资格证书\n有效期：2020年09月01日至2029年10月20日").getString("expires").equals("2029-10-20"),"range");
    ok(parse("大学英语四级\n总分：528").getString("score").equals("528"),"CET score");
    if(args.length>0){
        File former=new File(new String(Files.readAllBytes(Paths.get(args[0])),"UTF-8"));
        char[] pass="test-only".toCharArray();
        Book updated=open(new File(former,"local"));
        ok(updated.list().length()==1&&updated.list().getJSONObject(0).has("back"),"existing v2 catalog");
        Book dest=open(new File(root,"destination"));
        File old=new File(former,"old.hbk"),fresh=new File(former,"new.hbk");
        ok(dest.restore(new FileInputStream(old),pass)==1,"genuine v2 import");
        String id=dest.list().getJSONObject(0).getString("id");
        JSONObject info=dest.inspect(new FileInputStream(fresh),pass);
        ok(info.getInt("added")==0&&info.getJSONArray("changes").length()==1&&!dest.get(id).has("back"),"preview conflict without changing live data");
        dest.cancelRecovery();
        ok(!dest.get(id).has("back")&&dest.get(id).getString("expires").equals("2027-05-01"),"cancel preserves original");
        dest.inspect(new FileInputStream(fresh),pass);
        ok(dest.applyRecovery(new JSONArray().put(id))==1&&dest.get(id).has("back")&&dest.get(id).getString("expires").equals("2031-05-01"),"opt in to updated expiry and new reverse");
        dest=open(new File(root,"destination"));
        ok(dest.inspect(new FileInputStream(fresh),pass).getInt("same")==1,"idempotent after reopen");
        dest.cancelRecovery();dest.inspect(new FileInputStream(old),pass);dest.applyRecovery(new JSONArray().put(id));
        ok(dest.get(id).has("back"),"previously added reverse survives older backup");
    }
    File here=new File(root,"draft");
    Book b=open(here);
    JSONObject r=b.stage(sample(1)).put("kind","career").put("name","测试");String id=r.getString("id");
    b.pin(r);b.draft(r.put("name","尚未完成").put("date","2027-0"));
    b=open(here);
    ok(b.get(id).optBoolean("review")&&b.get(id).getJSONObject("writing").optString("date").equals("2027-0"),"interrupted form preserves partial dates");
    b.save(clone(b.get(id)).put("name","执业资格").put("review",false).put("score","85").put("stage","大学"));
    ok(!b.get(id).has("writing"),"draft cleared at save");
    b.addFile(id,sample(2),"获奖通知",false);
    b.addFile(id,sample(3),"续期版本",true);
    ok(b.get(id).getJSONArray("extras").length()==2,"multiple files and revisions");
    String side=b.get(id).getJSONArray("extras").getJSONObject(0).getString("id");
    try{b.addFile(id,sample(2),"重复",false);throw new AssertionError();}catch(IOException expected){}
    ok(b.get(id).getJSONArray("extras").length()==2,"duplicate prevented");
    JSONObject only=b.register();String k=only.getString("id");
    b.save(only.put("review",false).put("expires","2032-01-05").put("remind",90));
    ok(!b.original(k).exists()&&b.get(k).optInt("remind")==90,"no photo mode");
    try{b.pack(new JSONObject().put("name","个人证件").put("ids",new JSONArray().put(k)),false);throw new AssertionError();}catch(IOException expected){}
    ok(b.packages().length()==0,"personal excluded from pack");
    b.pack(new JSONObject().put("name","求职材料").put("ids",new JSONArray().put(id)),false);
    ByteArrayOutputStream out=new ByteArrayOutputStream();b.backup(out,BookCheck.pass);
    ok(b.health().getInt("dirty")==2,"dirty since last backup");
    b.saveBackup(b.prepareBackup(BookCheck.pass),new Book.BackupDestination(){
       ByteArrayOutputStream dest=new ByteArrayOutputStream();
       public OutputStream write(){return dest;}
       public InputStream read(){return new ByteArrayInputStream(dest.toByteArray());}
    });b=open(here);
    ok(b.health().getInt("dirty")==0&&!b.health().getBoolean("packages"),"backup marker after reopen");
    Book c=open(new File(root,"fresh"));c.restore(new ByteArrayInputStream(out.toByteArray()),BookCheck.pass);
    ok(c.packages().length()==1&&c.get(k).optBoolean("textOnly")&&c.attachment(id,side).getString("label").equals("获奖通知")&&c.get(id).optString("stage").equals("大学"),"v3 packs and files and stage");
    c.removeFile(id,side);
    ok(!c.original(side).exists()&&c.get(id).getJSONArray("extras").getJSONObject(0).optBoolean("revision"),"targeted file removal");
    b.state(id,"star");ok(b.health().getInt("dirty")==1,"changed badge");
    c.inspect(new ByteArrayInputStream(out.toByteArray()),BookCheck.pass);c.state(id,"star");
    try{c.applyRecovery(new JSONArray().put(id));throw new AssertionError();}catch(IOException expected){}
    ok(!c.original(side).exists(),"stale recovery aborted");
    JSONObject opts=new JSONObject().put("limit",2).put("marks",new JSONObject().put(id+"-0",new JSONArray("[[1000,2000,6000,7000]]")));
    int[] bounds=Packet.boxes(opts,id,0,100,100).get(0);
    ok(Arrays.equals(bounds,new int[]{8,18,62,72})&&Packet.boxes(opts,id,1,100,100).isEmpty(),"per-page redactions with overdraw");
    for(String type:new String[]{"pdf","zip"}){
        File file=new File(base,"test."+type);
        try(FileOutputStream dest=new FileOutputStream(file)){
            Packet.write(dest,Arrays.asList(new JSONObject().put("pages",2),new JSONObject()),opts.put("mode",type),(item,n,budget)->{
                int w=n==0?600:440,h=n==0?440:600;
                BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
                java.awt.Graphics2D g=img.createGraphics();g.setColor(java.awt.Color.white);g.fillRect(0,0,w,h);
                g.setColor(java.awt.Color.black);g.drawString("SAMPLE ONLY   "+(n+1),60,45);
                for(int[] box:Packet.boxes(opts,id,n,w,h))g.fillRect(box[0],box[1],box[2]-box[0],box[3]-box[1]);
                g.dispose();ByteArrayOutputStream jpg=new ByteArrayOutputStream();ImageIO.write(img,"jpg",jpg);
                return new Word.Picture(jpg.toByteArray(),w,h);
            });
        }
        ok(file.length()<2000000&&file.length()>500,"write "+type);
    }
 }
}
