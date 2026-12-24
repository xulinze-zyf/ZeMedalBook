package cn.local.medalbook;
import java.io.*;
import java.nio.file.*;
import javax.crypto.spec.SecretKeySpec;
import org.json.*;
public class V3 {
 public static void main(String[] args)throws Exception{
    File root=Files.createTempDirectory(Paths.get("work/v4"),"former-").toFile();
    Files.write(Paths.get("work/v4/fixture3.txt"),root.toString().getBytes("UTF-8"));
    Book a=new Book(new File(root,"local"),new File(root,"cache"),(f,t,x)->{Files.write(t.toPath(),new byte[]{2});x.put("ext","jpg").put("pages",1);},new SecretKeySpec(new byte[32],"AES"));
    JSONObject item=a.stage(new ByteArrayInputStream(new byte[]{5,6,7})).put("kind","career").put("name","模拟资格证书").put("expires","2027-12-31").put("number","0005").put("note","旧备注");
    a.save(item);
    String key=item.getString("id");a.addFile(key,new ByteArrayInputStream(new byte[]{1,3,7}),"续证样本",true);
    a.pack(new JSONObject().put("name","求职").put("ids",new JSONArray().put(key)),false);
    try(OutputStream out=new FileOutputStream(new File(root,"v3.hbk"))){a.backup(out,"example-only-12345".toCharArray());}
 }
}
