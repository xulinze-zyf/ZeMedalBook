package cn.local.medalbook;

import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class SafeBackupChecks {
    private static int count;
    static void ok(boolean check,String msg){if(!check)throw new AssertionError(msg);System.out.println(++count+" PASS "+msg);}
    static File dir()throws Exception{return ContinuityChecks.dir("safe-");}
    static ByteArrayInputStream bytes(byte...x){return new ByteArrayInputStream(x);}
    static File[] staged(File dir){return new File(dir,"private").listFiles(f->f.getName().startsWith("backup-"));}
    static class Destination implements Book.BackupDestination{
        ByteArrayOutputStream saved=new ByteArrayOutputStream();int opened;
        String mode;
        Destination(String mode){this.mode=mode;}
        public OutputStream write()throws Exception{
            opened++;
            if("denied".equals(mode))throw new IOException("模拟无法写入");
            return new FilterOutputStream(saved){
                public void write(byte[]b,int off,int len)throws IOException{
                    if("partial".equals(mode))len/=2;
                    out.write(b,off,len);
                }
                public void close()throws IOException{super.close();if("close".equals(mode))throw new IOException("模拟关闭失败");}
            };
        }
        public InputStream read()throws IOException{
            byte[] data=saved.toByteArray();
            if("unreadable".equals(mode))throw new IOException("模拟无法回读");
            if("changed".equals(mode))data[data.length-1]^=1;
            if("trailing".equals(mode))data=Arrays.copyOf(data,data.length+1);
            return bytes(data);
        }
    }
    static void backup()throws Exception{
        File root=dir();Book b=BookCheck.open(root);
        byte[] image=new byte[362000];new Random(222).nextBytes(image);
        String id=BookCheck.add(b,"测试材料甲",image).getString("id");
        Book.PreparedBackup first=b.prepareBackup(BookCheck.pass);
        ok(staged(root).length==1&&staged(root)[0].length()>image.length,"staged encrypted multi-block archive");
        byte[] locked=Files.readAllBytes(staged(root)[0].toPath());
        ok(!new String(locked,"UTF-8").contains("测试材料甲")&&locked[0]!=80,"no plaintext ZIP staged");
        first.close();
        ok(staged(root).length==0&&b.health().getLong("time")==0,"picker cancellation discards temporary backup");
        Destination good=new Destination("good");
        b.saveBackup(b.prepareBackup(BookCheck.pass),good);
        long t=b.health().getLong("time");
        ok(t>0&&b.health().getInt("dirty")==0&&staged(root).length==0,"read-back verified then marked");
        Book other=BookCheck.open(dir());other.restore(good.read(),BookCheck.pass);
        ok(Arrays.equals(image,RepairChecks.content(other,other.get(id))),"restored full payload");
        FourChecks.change(b,id,"note","新修改");
        for(String mode:new String[]{"denied","partial","close","unreadable","changed","trailing"}){
            Destination failure=new Destination(mode);
            ok(ContinuityChecks.blocked(()->b.saveBackup(b.prepareBackup(BookCheck.pass),failure)),"failure surfaced "+mode);
            ok(staged(root).length==0&&b.health().getLong("time")==t&&b.health().getInt("dirty")==1,"dirty status and cleanup "+mode);
        }
        Book.PreparedBackup modified=b.prepareBackup(BookCheck.pass);
        File f=staged(root)[0];byte[] data=Files.readAllBytes(f.toPath());data[45]^=1;Files.write(f.toPath(),data);
        Destination unchanged=new Destination("good");
        ok(ContinuityChecks.blocked(()->b.saveBackup(modified,unchanged))&&unchanged.opened==0&&staged(root).length==0,"corrupt cache does not open destination");
        Book.PreparedBackup prepared=b.prepareBackup(BookCheck.pass);
        b.scan(id,new JSONObject(),"打开选择器后识别完成",0);
        b.pack(new JSONObject().put("name","新建组合").put("ids",new JSONArray().put(id)),false);
        Destination snapshot=new Destination("good");
        b.saveBackup(prepared,snapshot);
        ok(b.health().getInt("dirty")==1&&b.health().getBoolean("packages"),"edits after snapshot still pending");
        Book earlier=BookCheck.open(dir());earlier.restore(snapshot.read(),BookCheck.pass);
        ok(!earlier.get(id).has("raw")&&earlier.packages().length()==0&&earlier.get(id).getString("note").equals("新修改"),"backup contains only prior state");
        Book reopened=BookCheck.open(root);
        ok(reopened.health().getInt("dirty")==1&&reopened.health().getBoolean("packages"),"checkpoint persists accurate pending status");
        reopened.saveBackup(reopened.prepareBackup(BookCheck.pass),new Destination("good"));
        ok(reopened.health().getInt("dirty")==0&&!reopened.health().getBoolean("packages"),"second verified archive records edits");
    }
    static void damage()throws Exception{
        File root=dir();Book creating=BookCheck.open(root);
        RepairChecks.add(creating,1);
        String id=RepairChecks.add(creating,2).getString("id");
        FourChecks.change(creating,id,"note","旧备注不能丢");
        byte[] damaged={0,1,2};Files.write(creating.original(id).toPath(),damaged);
        Book b=BookCheck.open(root);ByteArrayOutputStream out=new ByteArrayOutputStream();
        ok(ContinuityChecks.blocked(()->b.backup(out,BookCheck.pass))&&out.size()==0&&staged(root).length==0,"bad source never writes external bytes");
        JSONObject copy=b.stage(bytes(new byte[]{4,3,2}));
        ok(b.duplicate(copy).isEmpty(),"corrupt unread original cannot suppress import");
        b.pin(copy.put("kind","career").put("name","另存副本"));
        String donor=copy.getString("id");
        ok(b.audit().getInt("copies")==1&&Arrays.equals(Files.readAllBytes(b.original(id).toPath()),damaged),"audit suggests exact donor without replacing");
        b.state(donor,"trash");
        ok(b.audit(false,true).getInt("copied")==0&&Arrays.equals(Files.readAllBytes(b.original(id).toPath()),damaged),"trash never supplies repair");
        b.state(donor,"undo");
        byte[] encryptedDonor=Files.readAllBytes(b.original(donor).toPath());
        Files.write(b.original(donor).toPath(),new byte[]{0});
        ok(b.audit(false,true).getInt("copied")==0&&Arrays.equals(Files.readAllBytes(b.original(id).toPath()),damaged),"recheck donor after confirmation");
        Files.write(b.original(donor).toPath(),encryptedDonor);
        Files.move(b.thumb(id).toPath(),new File(root,"held-test-icon").toPath());
        JSONObject fixed=b.audit(false,true);
        ok(fixed.getInt("copied")==1&&fixed.getInt("damaged")==0&&b.thumb(id).exists(),"repair original and missing cover");
        Book after=BookCheck.open(root);
        ok(after.get(id).getString("note").equals("旧备注不能丢")&&after.get(donor).optBoolean("review")&&after.list().length()==3,"both records and notes retained");
        ok(Arrays.equals(RepairChecks.content(after,after.get(id)),new byte[]{4,3,2})&&Arrays.equals(encryptedDonor,Files.readAllBytes(after.original(donor).toPath())),"byte-exact repair without modifying donor");
        JSONObject duplicate=after.stage(bytes(new byte[]{4,3,2}));
        ok(after.duplicate(duplicate).equals(id),"healthy duplicate still detected");after.discard();
        ok(after.audit(false,true).getInt("copied")==0,"no repeat repair");
        Book restored=BookCheck.open(dir());
        restored.restore(bytes(FourChecks.backup(after)),BookCheck.pass);
        ok(restored.audit().getInt("damaged")==0&&restored.list().length()==3,"archive works after repair");
    }
    static void recognize()throws Exception{
        for(String sep:new String[]{"起至","起，至","起 至","至","—","起到"}){
            JSONObject o=Suggest.parse("职业资格证书\n有效期：自2025年1月1日"+sep+"2030年12月31日止","");
            ok(o.optString("expires").equals("2030-12-31")&&!o.has("date"),"expiry range "+sep);
        }
        JSONObject s=Suggest.parse("发证日期：2024年2月29日\n有效期自2025年1月1日起至长期","");
        ok(s.optBoolean("indefinite")&&s.getString("date").equals("2024-02-29")&&!s.has("expires"),"lifetime with a separate issue date");
        ok(!Suggest.parse("培训证书\nNovember 2025\nNotice","").has("number"),"English month/word not a serial");
        for(String no:new String[]{"Certificate No. AB-0012","证书编号：AB-0012","No AB-0012","No：AB-0012"})
            ok(Suggest.parse(no,"").optString("number").equals("AB-0012"),"serial "+no);
        ok(Suggest.parse("编号：NORTH2025","").optString("number").equals("NORTH2025"),"preserve NO prefix");
        ok(!Suggest.parse("在校学习时间：自2023年2月1日起至2025年7月1日止","").has("expires"),"school period is not validity");
    }
    static void compatibility(String path)throws Exception{
        File folder=new File(new String(Files.readAllBytes(Paths.get(path)),"UTF-8"));
        File temp=dir();
        for(File f:new File(folder,"old").listFiles())if(f.isFile())Files.copy(f.toPath(),new File(temp,f.getName()).toPath());
        Book old=FourChecks.open(temp);
        ok(old.health().getInt("dirty")==0&&!old.health().getBoolean("packages"),"4.0.3 backup checkpoint accepted");
        Book fresh=FourChecks.open(dir());
        try(InputStream in=new FileInputStream(new File(folder,"old.hbk"))){fresh.restore(in,BookCheck.pass);}
        for(Book b:new Book[]{old,fresh}){
            String id=b.packages().getJSONObject(0).getJSONArray("ids").getString(0);JSONObject r=b.get(id);
            ok(r.getString("number").equals("0008842")&&r.getString("raw").equals("模拟识别文本")&&r.getInt("scanPage")==0,"4.0.3 local/HBK fields and OCR");
            ok(Arrays.equals(RepairChecks.content(b,Book.effective(r)),new byte[]{9,7,6}),"4.0.3 local/HBK renewal");
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0)compatibility(args[0]);
        recognize();damage();backup();
    }
}
