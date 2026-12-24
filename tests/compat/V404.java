package cn.local.medalbook;
import org.json.*;import java.io.*;import java.nio.file.*;
// Compile against 4.0.4 and its test classes, not the new release.
public class V404{
 public static void main(String[] args)throws Exception{
  Path folder=Files.createTempDirectory(Files.createDirectories(Paths.get("work/v45")),"platform404-");
  Book b=FourChecks.open(folder.resolve("old").toFile());
  JSONObject item=RepairChecks.add(b,4);String id=item.getString("id");
  b.addFile(id,new ByteArrayInputStream(new byte[]{9,7,6}),"续证样本",true);
  String rev=b.get(id).getJSONArray("extras").getJSONObject(0).getString("id");
  b.activate(id,rev,new JSONObject().put("number","0008842"));
  b.pack(new JSONObject().put("name","旧版测试包").put("ids",new JSONArray().put(id)),false);
  b.scan(id,new JSONObject(),"模拟识别文本",0);
  b.draft(new JSONObject(b.get(id).toString()).put("note","旧版草稿"));
  Files.write(folder.resolve("old.hbk"),FourChecks.backup(b));
  Files.write(Paths.get("work/v45/fixture404.txt"),folder.toString().getBytes("UTF-8"));
 }
}
