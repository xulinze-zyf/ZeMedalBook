package cn.local.medalbook;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.json.*;

public class WorkflowChecks {
    private static int count;
    static void ok(boolean flag,String label){
        if(!flag)throw new AssertionError(label);
        System.out.println(++count+" PASS "+label);
    }
    static JSONObject copy(JSONObject row)throws Exception{return new JSONObject(row.toString());}
    static File dir()throws Exception{return ContinuityChecks.dir("workflow-");}
    static ByteArrayInputStream src(int number){return new ByteArrayInputStream(new byte[]{5,2,(byte)number});}
    static void apply(Book b,String id,byte[] data,String... fields)throws Exception{
        b.inspect(new ByteArrayInputStream(data),BookCheck.pass);
        FourChecks.recover(b,id,fields);
    }
    static void versions()throws Exception{
        File root=dir();Book b=BookCheck.open(root);
        JSONObject rec=b.stage(src(1)).put("name","初始证书").put("number","OLD").put("kind","career");
        b.save(rec);String id=rec.getString("id");
        b.addFile(id,src(2),"第二版",true);String next=b.get(id).getJSONArray("extras").getJSONObject(0).getString("id");
        b.activate(id,next,new JSONObject().put("number","NEW"));
        byte[] remote=FourChecks.backup(b);
        b.activate(id,id,new JSONObject().put("number","CORRECTED").put("expires","2032-02-29").put("remind",90));
        b.save(copy(b.get(id)).put("turn",2).put("fix","0,0,1000,0,1000,1000,0,1000,1"));
        b.pack(new JSONObject().put("name","测试材料").put("ids",new JSONArray().put(id)),false);
        apply(b,id,remote,"version");
        b=BookCheck.open(root);
        String key=b.packages().getJSONObject(0).getJSONArray("ids").getString(0);
        JSONObject active=Book.effective(b.get(key));
        ok(active.getString("id").equals(next)&&active.getString("number").equals("NEW"),"pack points to restored renewal");
        ok(Arrays.equals(RepairChecks.content(b,active),new byte[]{5,2,2}),"export bytes correspond to active version");
        b.activate(id,id,new JSONObject());
        JSONObject original=b.get(id);
        ok(original.getString("number").equals("CORRECTED"),"prior local number preserved on return");
        ok(original.getString("expires").equals("2032-02-29")&&original.getInt("remind")==90,"local expiration and reminder retained");
        ok(original.getInt("turn")==2&&!original.optString("fix").isEmpty(),"rotation and correction retained");
        b.activate(id,next,new JSONObject());
        ok(b.get(id).getString("number").equals("NEW")&&b.get(id).getInt("turn")==0,"version settings remain independent");
    }
    static void rebasing()throws Exception{
        File root=dir();Book b=BookCheck.open(root);
        JSONObject rec=b.stage(src(1)).put("name","证明").put("issuer","甲校").put("kind","career")
                .put("expires","2029-12-31").put("remind",60).put("number","R01234");
        b.save(rec);String id=rec.getString("id");
        b.draft(copy(b.get(id)).put("note","备份中的手写草稿"));
        byte[] archive=FourChecks.backup(b);
        b.save(copy(b.get(id)).put("issuer","乙校").put("expires","").put("indefinite",true).put("number","L00123"));
        b.draft(copy(b.get(id)).put("note","本机草稿").put("number","USER_EDIT"));
        apply(b,id,archive,"issuer","valid","number");b=BookCheck.open(root);
        JSONObject d=b.get(id).getJSONObject("writing");
        ok(d.getString("issuer").equals("甲校")&&d.getString("note").equals("本机草稿"),"unchanged fields follow restored issuer");
        ok(d.getString("expires").equals("2029-12-31")&&!d.getBoolean("indefinite")&&d.getInt("remind")==60,"coherent expiry group");
        ok(b.get(id).getString("number").equals("R01234")&&d.getString("number").equals("USER_EDIT"),"deliberately edited draft field retained");
        b.save(copy(d).put("id",id));
        ok(b.get(id).getString("issuer").equals("甲校"),"saving draft no longer undoes restore");
        FourChecks.change(b,id,"issuer","丙校");
        apply(b,id,archive,"writing");
        d=b.get(id).getJSONObject("writing");
        ok(d.getString("issuer").equals("丙校")&&d.getString("note").equals("备份中的手写草稿"),"draft-only restore respects current formal data");
        ok(d.getString("number").equals("USER_EDIT"),"draft-only restore does not overwrite current number");
    }
    static void backs()throws Exception{
        File root=dir();Book b=BookCheck.open(root);
        JSONObject p=b.stage(src(1)).put("kind","id").put("privateImport",true).put("name","样本");
        b.save(p);String id=p.getString("id");b.attach(id,src(2));
        byte[] a=FourChecks.backup(b);
        b.detach(id);b.attach(id,src(3));byte[] z=FourChecks.backup(b);
        for(int turn=0;turn<4;turn++){
            apply(b,id,turn%2==0?a:z,"back");b=BookCheck.open(root);
            JSONObject r=b.get(id),back=r.getJSONObject("back"),extra=r.getJSONArray("extras").getJSONObject(0);
            ok(r.getJSONArray("extras").length()==1&&!back.getString("id").equals(extra.getString("id")),"one distinct historical back "+turn);
            ok(RepairChecks.content(b,back)[2]==2+turn%2&&RepairChecks.content(b,extra)[2]==3-turn%2,"bytes preserved across swap "+turn);
        }
        Book target=BookCheck.open(dir());
        target.restore(new ByteArrayInputStream(FourChecks.backup(b)),BookCheck.pass);
        ok(target.audit().getInt("checked")==3&&target.audit().getInt("damaged")==0,"both sides and history can be backed up again");
    }
    static Book pages(File dir)throws Exception{
        return new Book(dir,new File(dir,"temporary"),(f,t,row)->{
            row.put("pages",3).put("ext","pdf");Files.write(t.toPath(),new byte[]{1,1});
        },BookCheck.key);
    }
    static void pagesAndPrivacy()throws Exception{
        File root=dir();Book b=pages(root);
        JSONObject r=b.stage(src(1)).put("kind","career").put("name","隐藏档案样本").put("number","E0007654").put("expires","2028-05-17");
        b.save(r);String id=r.getString("id");b.scan(id,new JSONObject(),"第二页文字",1);
        b=pages(root);
        ok(b.light().getJSONObject(0).getInt("scanPage")==1&&!b.light().getJSONObject(0).has("raw"),"page index survives reopen without raw on list");
        byte[] a=FourChecks.backup(b);
        b.scan(id,new JSONObject(),"第三页文字",2);
        apply(b,id,a,"scan");
        ok(b.get(id).getInt("scanPage")==1&&b.get(id).getString("raw").equals("第二页文字"),"recognition page follows restored text");
        Book current=b;
        ok(ContinuityChecks.blocked(()->current.scan(id,new JSONObject(),"无效",3))&&b.get(id).getInt("scanPage")==1,"out of range OCR rejected");
        b.save(copy(b.get(id)).put("number","Q0008945").put("expires","2031-03-01"));
        b.draft(copy(b.get(id)).put("kind","id"));
        String comparison=b.inspect(new ByteArrayInputStream(a),BookCheck.pass).toString();b.cancelRecovery();
        ok(!comparison.contains("隐藏档案样本")&&!comparison.contains("8945")&&!comparison.contains("2028-05-17"),"comparison hides private draft details");
        b.scan(id,new JSONObject(),"待保护文本",0);
        ok(!b.get(id).has("raw"),"private draft scan does not persist raw");
        b.abandon(id,false);b.addFile(id,src(2),"更新",true);
        b.activate(id,b.get(id).getJSONArray("extras").getJSONObject(0).getString("id"),new JSONObject());
        ok(!b.get(id).has("scanPage")&&!b.get(id).has("raw"),"switch clears old scan");
        b.state(id,"trash");b.scan(id,new JSONObject(),"不应写入",1);
        ok(!b.get(id).has("raw"),"late scan ignored in trash");
    }
    static void oldCatalog(String arg)throws Exception{
        File fixture=new File(new String(Files.readAllBytes(Paths.get(arg)),"UTF-8"));
        String id=new String(Files.readAllBytes(new File(fixture,"id.txt").toPath()),"UTF-8");
        File root=dir(),bad=dir(),old=new File(fixture,"old");
        Map<String,byte[]> original=new HashMap<>();
        for(File f:old.listFiles())if(f.isFile()){
            Files.copy(f.toPath(),new File(root,f.getName()).toPath());
            Files.copy(f.toPath(),new File(bad,f.getName()).toPath());
            if(f.getName().endsWith(".src"))original.put(f.getName(),Files.readAllBytes(f.toPath()));
        }
        Book b=FourChecks.open(root);
        ok(b.correctedBack&&b.list().length()==2,"real 4.0.2 duplicate catalog repaired");
        ok(b.get(id).getJSONArray("extras").length()==1&&b.audit().getInt("checked")==4,"other record and history present");
        boolean same=true;
        for(String key:original.keySet())same&=Arrays.equals(original.get(key),Files.readAllBytes(new File(root,key).toPath()));
        ok(same&&original.size()==4,"all four encrypted source files byte-identical");
        b=FourChecks.open(root);ok(!b.correctedBack,"persisted correction needs no further repair");
        Files.move(new File(root,"catalog.hc").toPath(),new File(root,"held-primary").toPath());
        b=FourChecks.open(root);ok(b.recoveredCatalog&&!b.correctedBack&&b.audit().getInt("damaged")==0,"catalog mirror updated");
        Book fresh=FourChecks.open(dir());
        try(InputStream in=new FileInputStream(new File(fixture,"valid.hbk"))){fresh.restore(in,BookCheck.pass);}
        ok(fresh.list().length()==2&&fresh.get(id).has("back"),"valid 4.0.2 HBK still restores");
        // Deliberately create inconsistent file metadata in synthetic test copies.
        SecretKeySpec k=new SecretKeySpec(new byte[32],"AES");
        for(String n:new String[]{"catalog.hc","catalog-copy.hc"}){
            File f=new File(bad,n);JSONObject raw;
            try(InputStream in=Seal.read(f,k)){raw=new JSONObject(new String(in.readAllBytes(),"UTF-8"));}
            JSONObject x=raw.getJSONArray("items").getJSONObject(0);
            for(int i=0;i<x.getJSONArray("extras").length();i++){
                JSONObject part=x.getJSONArray("extras").getJSONObject(i);
                if(part.getString("id").equals(x.getJSONObject("back").getString("id")))part.put("bytes",999);
            }
            Seal.write(f,k,new ByteArrayInputStream(raw.toString().getBytes("UTF-8")),24000000);
        }
        ok(ContinuityChecks.blocked(()->FourChecks.open(bad)),"conflicting file metadata refused");
        for(String key:original.keySet())if(!Arrays.equals(original.get(key),Files.readAllBytes(new File(bad,key).toPath())))throw new AssertionError();
        ok(true,"refusal leaves original bytes intact");
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0)oldCatalog(args[0]);
        versions();rebasing();backs();pagesAndPrivacy();
    }
}
