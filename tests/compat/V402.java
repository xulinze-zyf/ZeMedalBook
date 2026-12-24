package cn.local.medalbook;

import java.io.*;
import java.nio.file.*;
import org.json.*;

// Compile only against 4.0.2 and its desktop test classes.
public class V402 {
    public static void main(String[] args)throws Exception{
        Path tmp=Files.createDirectories(Paths.get("work/v43"));
        Path folder=Files.createTempDirectory(tmp,"platform402-");
        Book b=FourChecks.open(folder.resolve("old").toFile());
        JSONObject rec=b.stage(new ByteArrayInputStream(new byte[]{7,7,1})).put("name","证件样本").put("kind","id").put("privateImport",true);
        b.save(rec);String id=rec.getString("id");
        BookCheck.add(b,"另一个测试记录",new byte[]{6,6,7});
        b.attach(id,new ByteArrayInputStream(new byte[]{7,7,2}));
        byte[] first=FourChecks.backup(b);
        b.detach(id);b.attach(id,new ByteArrayInputStream(new byte[]{7,7,3}));
        byte[] last=FourChecks.backup(b);
        Files.write(folder.resolve("valid.hbk"),last);
        for(byte[] sample:new byte[][]{first,last}){
            b.inspect(new ByteArrayInputStream(sample),BookCheck.pass);
            FourChecks.recover(b,id,"back");
        }
        String back=b.get(id).getJSONObject("back").getString("id");
        if(!b.get(id).getJSONArray("extras").toString().contains(back))throw new AssertionError("requires unmodified 4.0.2");
        try{FourChecks.open(folder.resolve("old").toFile());throw new AssertionError("duplicate must fail on old version");}
        catch(IOException expected){System.out.println("4.0.2 duplicate reproduced");}
        Files.write(folder.resolve("id.txt"),id.getBytes("UTF-8"));
        Files.write(tmp.resolve("fixture402.txt"),folder.toString().getBytes("UTF-8"));
    }
}
