package cn.local.medalbook;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import javax.crypto.spec.SecretKeySpec;
import org.json.*;
public class FourChecks {
 static int count;
 static void ok(boolean b,String test){if(!b)throw new AssertionError(test);System.out.println(++count+" PASS "+test);}
 static Book open(File f)throws Exception{return new Book(f,new File(f,"cache"),BookCheck.preview,new SecretKeySpec(new byte[32],"AES"));}
 static JSONObject change(Book a,String key,String field,String val)throws Exception{
   a.save(new JSONObject(a.get(key).toString()).put(field,val));return a.get(key);
 }
 static byte[] backup(Book b)throws Exception{
    ByteArrayOutputStream out=new ByteArrayOutputStream();b.backup(out,BookCheck.pass);return out.toByteArray();
 }
 static void recover(Book b,String id,String...fields)throws Exception{
   b.applyRecovery(new JSONArray().put(new JSONObject().put("id",id).put("pick",new JSONArray(Arrays.asList(fields)))));
 }
 public static void main(String[] args)throws Exception{
    File work=new File("work/v48");work.mkdirs();File root=Files.createTempDirectory(work.toPath(),"round-").toFile();
    String school="毕业证书\n在校学习时间：2023年9月1日至2026年6月30日\n发证日期：2026年6月30日";
    JSONObject s=Suggest.parse(school,"");
    ok(!s.has("expires")&&s.getString("date").equals("2026-06-30"),"no school expiration");
    ok(!Suggest.parse("培训证书\n培训时间：2024年6月1日到2024年7月18日","").has("expires"),"training period ignored");
    for(String v:new String[]{"长期","永久","终身"})ok(Suggest.parse("职业资格证书\n有效期："+v,"").optBoolean("indefinite"),v);
    s=Suggest.parse("执业证书\n签发日期：2026年7月1日\n有效期：2026年7月1日至2030年6月30日","");
    ok(s.getString("date").equals("2026-07-01")&&s.getString("expires").equals("2030-06-30"),"qualification validity");
    if(args.length>0){
      File former=new File(new String(Files.readAllBytes(Paths.get(args[0])),"UTF-8"));
      Book local=open(new File(former,"local"));
      ok(local.packages().length()==1&&local.list().getJSONObject(0).has("extras"),"v3 direct upgrade");
      Book restored=open(new File(root,"clean"));
      ok(restored.restore(new FileInputStream(new File(former,"v3.hbk")),BookCheck.pass)==1&&restored.packages().length()==1,"v3 HBK");
    }
    File album=new File(root,"a");Book a=open(album),b=open(new File(root,"b"));
    JSONObject row=a.stage(new ByteArrayInputStream(new byte[]{8,8,9})).put("kind","career").put("name","=TEST <&>").put("date","2023-01-01").put("expires","2027-06-30").put("note","旧备注").put("holder","样本持有人").put("number","0005").put("location","书柜第二格").put("story","虚构心得").put("turn",1).put("stage","高中").put("term","下学期").put("gradeYear","高一").put("schoolYear","2025-2026");
    a.save(row);String id=row.getString("id");a.pack(new JSONObject().put("name","求职").put("ids",new JSONArray().put(id)),false);
    b.restore(new ByteArrayInputStream(backup(a)),BookCheck.pass);
    change(b,id,"note","本机新备注");
    a.addFile(id,new ByteArrayInputStream(new byte[]{7,7,6}),"续证",true);
    change(a,id,"expires","2030-12-31");
    JSONObject preview=b.inspect(new ByteArrayInputStream(backup(a)),BookCheck.pass);
    ok(preview.getJSONArray("changes").getJSONObject(0).getJSONObject("values").getJSONArray("note").getString(0).equals("本机新备注"),"view local value");
    recover(b,id,"valid","extras");
    ok(b.get(id).getString("note").equals("本机新备注")&&b.get(id).getString("expires").equals("2030-12-31")&&b.get(id).getJSONArray("extras").length()==1,"preserve note and update expiry/files");
    String rev=a.get(id).getJSONArray("extras").getJSONObject(0).getString("id");
    a.activate(id,rev,new JSONObject().put("number","0009").put("date","2028-05-05").put("expires","2033-09-08").put("remind",60));
    a=open(album);
    String selected=a.packages().getJSONObject(0).getJSONArray("ids").getString(0);
    JSONObject active=Book.effective(a.get(selected));
    ok(active.getString("id").equals(rev)&&active.getInt("turn")==0,"bundle resolves renewal after restart");
    ok(a.light().getJSONObject(0).getString("displayId").equals(rev),"current cover");
    ByteArrayOutputStream image=new ByteArrayOutputStream();a.export(Book.side(a.get(id),false),image);
    ok(Arrays.equals(image.toByteArray(),new byte[]{7,7,6}),"current original export");
    try{a.removeFile(id,rev);throw new AssertionError();}catch(IOException expected){}
    ok(a.original(rev).exists(),"active version protected");
    a.activate(id,id,new JSONObject());
    ok(a.get(id).getInt("turn")==1&&a.get(id).getString("number").equals("0005"),"old fields restored");
    a.activate(id,rev,new JSONObject());
    ok(a.get(id).getString("number").equals("0009")&&a.get(id).getInt("remind")==60,"new fields restored");
    b.inspect(new ByteArrayInputStream(backup(a)),BookCheck.pass);recover(b,id,"version");
    ok(b.get(id).getString("note").equals("本机新备注")&&Book.effective(b.get(id)).getString("id").equals(rev),"select version without losing other edits");
    ok(a.get(id).getString("location").equals("书柜第二格")&&b.get(id).getString("story").equals("虚构心得"),"location story persisted");
    b.tag(new JSONArray().put(id),"新标签");ok(b.get(id).getString("category").equals("新标签"),"batch tags");
    b.undoTag();ok(!b.get(id).getString("category").equals("新标签"),"undo bulk tag");
    ok(b.audit().getInt("checked")==2&&b.audit().getJSONArray("bad").length()==0,"original and attachment verification");
    b.settings(new JSONObject().put("theme","jade"));
    ok(open(new File(root,"b")).settings().getString("theme").equals("jade"),"preference persistence");
    Files.write(b.original(rev).toPath(),new byte[]{0});
    ok(b.audit().getJSONArray("bad").length()==1,"tampering detected on test copy");
    for(boolean full:new boolean[]{true,false}){
      try(FileOutputStream out=new FileOutputStream(new File(work,full?"full.xlsx":"safe.xlsx"))){
        Ledger.write(out,Arrays.asList(active,a.get(id)),new JSONObject().put("holder",full).put("number",full).put("location",full));
      }
    }
    List<JSONObject> docs=new ArrayList<>();for(int j=0;j<18;j++)docs.add(new JSONObject().put("pages",j==0?2:1).put("name","样本"+j));
    JSONObject options=new JSONObject().put("mode","pdf").put("index",true);
    List<JSONObject> indexed=Packet.withIndex(docs,options);
    ok(indexed.get(0).getInt("pages")==2&&indexed.get(0).getJSONArray("lines").getJSONObject(1).getInt("first")==5,"multi-page TOC references");
    ok(Packet.total(indexed,false)==21,"cover and document pages");
    try(FileOutputStream out=new FileOutputStream(new File(work,"numbered.pdf"))){
      Packet.write(out,indexed,options,(item,n,cap)->{
        BufferedImage img=new BufferedImage(300,200,BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g=img.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,300,200);g.setColor(java.awt.Color.BLACK);g.drawString("TEST PAGE",100,95);g.dispose();
        ByteArrayOutputStream jpg=new ByteArrayOutputStream();ImageIO.write(img,"jpg",jpg);return new Word.Picture(jpg.toByteArray(),300,200);
      });
    }
 }
}
