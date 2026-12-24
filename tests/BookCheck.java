package cn.local.medalbook;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import org.json.*;
public class BookCheck {
    static javax.crypto.SecretKey key=new javax.crypto.spec.SecretKeySpec(Seal.random(32),"AES");
    static char[] pass="example-only-12345".toCharArray();
    static Book open(File dir)throws Exception{return new Book(dir,new File(dir,"private"),preview,key);}
    static int checks;
    static void ok(boolean flag,String test){if(!flag)throw new AssertionError(test);System.out.println(++checks+" PASS "+test);}
    static Book.Preview preview=(file,small,data)->{
       data.put("ext","jpg").put("pages",1);
       Files.write(small.toPath(),new byte[]{1,2});
    };
    static JSONObject add(Book b,String title,byte[] src)throws Exception{
       JSONObject d=b.stage(new ByteArrayInputStream(src));
       d.put("name",title).put("date","2026-05-01").put("issuer","实验中学").put("star",true).put("category","体育").put("note","新纪录 <&> \n★").put("turn",3);
       b.save(d);
       return d;
    }
    public static void main(String[]args)throws Exception{
       File tmp=Files.createTempDirectory(Paths.get("work/check"),"test-").toFile();
       File local=new File(tmp,"a"),other=new File(tmp,"b");
       Book b=open(local);
       Random rand=new Random(13);
       byte[] src=new byte[1050000];rand.nextBytes(src);
       JSONObject a=add(b,"朗读比赛",src);
       String id=a.getString("id");
       add(b,"接力赛",new byte[]{6,7,8,9});
       ok(b.list().length()==2,"save");
       b=open(local);
       ok(b.get(id).getString("name").equals("朗读比赛")&&b.get(id).getBoolean("star")&&b.get(id).getInt("turn")==3,"persist UTF-8, favorite, rotation");
       String tmpId=b.stage(new ByteArrayInputStream(src)).getString("id");
       b.discard();ok(!b.original(tmpId).exists()&&b.list().length()==2,"discard staged item");
       try{b.save(a.put("name","  "));throw new AssertionError();}catch(IOException expected){}
       ok(b.get(id).getString("name").equals("朗读比赛"),"blank name rejected");
       ByteArrayOutputStream zip=new ByteArrayOutputStream();
       b.backup(zip,pass);
       byte[] bytes=zip.toByteArray();
       Book c=open(other);
       add(c,"已有记录",new byte[]{1});
       try {c.restore(new ByteArrayInputStream(Arrays.copyOf(bytes,bytes.length/2)),pass);throw new AssertionError();}catch(IOException expected){}
       ok(c.list().length()==1&&!c.original(id).exists(),"truncated backup rolled back");
       byte[] corrupt=bytes.clone();corrupt[bytes.length/3]^=0x10;
       try {c.restore(new ByteArrayInputStream(corrupt),pass);throw new AssertionError();}catch(IOException expected){}
       ok(c.list().length()==1&&!c.original(id).exists(),"bad checksum rolled back");
       ok(c.restore(new ByteArrayInputStream(bytes),pass)==2&&c.list().length()==3,"merge");
       JSONObject row=new JSONObject(c.get(id).toString()).put("name","新名称").put("star",false);
       c.save(row);
       ok(c.restore(new ByteArrayInputStream(bytes),pass)==0&&c.list().length()==3&&c.get(id).getString("name").equals("新名称"),"restore deduplicates and preserves edits");
       ByteArrayOutputStream output=new ByteArrayOutputStream();c.export(c.get(id),output);
       ok(Arrays.equals(src,output.toByteArray()),"original exact bytes");
       c.state(id,"trash");c.state(id,"undo");ok(c.get(id).optLong("trashed")==0,"trash undo");
       c.state(id,"trash");c.remove(id);
       ok(!c.thumb(id).exists()&&!c.original(id).exists()&&open(other).list().length()==2,"delete with persistence");
       ok(c.restore(new ByteArrayInputStream(bytes),pass)==1,"restore only missing item");
       try{c.original("../file");throw new AssertionError();}catch(IllegalArgumentException expected){}
       ok(true,"path validation");
       try{c.restore(new ByteArrayInputStream(bytes),"bad-pass".toCharArray());throw new AssertionError();}catch(IOException expected){}
       ok(c.list().length()==3,"wrong password rejected");
       try{c.restore(new ByteArrayInputStream(Arrays.copyOf(bytes,bytes.length-1)),pass);throw new AssertionError();}catch(IOException expected){}
       ok(c.list().length()==3,"missing final authentication tag");
       ok(!new String(Files.readAllBytes(new File(other,"catalog.hc").toPath()),"UTF-8").contains("朗读比赛")&&!Arrays.equals(src,Files.readAllBytes(c.original(id).toPath())),"encrypted local files");
       JSONObject record=c.get(id);
       JSONObject change=new JSONObject(record.toString()).put("kind","id").put("number","00123").put("date","2024-06").put("expires","2030-06-01").put("remind",60);
       c.save(change);c.attach(id,new ByteArrayInputStream(new byte[]{20,30,40}));
       ByteArrayOutputStream backup=new ByteArrayOutputStream();c.backup(backup,pass);
       Book target=open(new File(tmp,"newphone"));
       ok(target.restore(new ByteArrayInputStream(backup.toByteArray()),pass)==3,"two sides with three distinct entries");
       JSONObject res=target.get(id);
       ok(res.getString("number").equals("00123")&&res.getString("date").equals("2024-06")&&res.getInt("remind")==60,"identity and partial dates");
       ByteArrayOutputStream side=new ByteArrayOutputStream();target.export(res.getJSONObject("back"),side);
       ok(Arrays.equals(side.toByteArray(),new byte[]{20,30,40}),"back side bytes");
       File legacy=new File(tmp,"oldphone");legacy.mkdirs();
       byte[] catalog=new JSONObject().put("format","MedalBook/1").put("items",new JSONArray().put(b.get(id))).toString().getBytes("UTF-8");
       Files.write(new File(legacy,"album.json").toPath(),catalog);Files.write(new File(legacy,id+".bin").toPath(),src);
       Book migrated=open(legacy);ok(migrated.upgraded&&migrated.get(id).getBoolean("star")&&!new File(legacy,"album.json").exists(),"v1 migration");
       ByteArrayOutputStream classic=new ByteArrayOutputStream();
       try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(classic)){
        z.putNextEntry(new java.util.zip.ZipEntry("album.json"));z.write(catalog);z.closeEntry();
        z.putNextEntry(new java.util.zip.ZipEntry("originals/"+id+".jpg"));z.write(src);z.closeEntry();
        z.putNextEntry(new java.util.zip.ZipEntry("complete"));z.write("MedalBook/1".getBytes("UTF-8"));z.closeEntry();
       }
       ok(open(new File(tmp,"restore-old")).restore(new ByteArrayInputStream(classic.toByteArray()),null)==1,"v1 zip restore");
    }
}
