package cn.local.medalbook;
import java.io.*;import java.nio.file.*;import javax.crypto.spec.SecretKeySpec;import org.json.*;
public class V2{
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory(Paths.get("work/v3"),"before-").toFile();
  Files.write(Paths.get("work/v3/fixture.txt"),root.toString().getBytes("UTF-8"));
  Book a=new Book(new File(root,"local"),new File(root,"cache"),(f,t,x)->{Files.write(t.toPath(),new byte[]{2});x.put("ext","jpg").put("pages",1);},new SecretKeySpec(new byte[32],"AES"));
  JSONObject r=a.stage(new ByteArrayInputStream(new byte[]{3,4})).put("name","测试学生证").put("kind","id").put("expires","2027-05-01");
  a.save(r);String id=r.getString("id");
  try(OutputStream out=new FileOutputStream(new File(root,"old.hbk"))){a.backup(out,"test-only".toCharArray());}
  a.attach(id,new ByteArrayInputStream(new byte[]{4,5,6}));
  a.save(new JSONObject(a.get(id).toString()).put("expires","2031-05-01"));
  try(OutputStream out=new FileOutputStream(new File(root,"new.hbk"))){a.backup(out,"test-only".toCharArray());}
 }
}
