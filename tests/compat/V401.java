package cn.local.medalbook;
import java.io.*;import java.nio.file.*;import org.json.*;
public class V401 {
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory(Paths.get("work/v42"),"platform401-").toFile();
  Files.write(Paths.get("work/v42/fixture401.txt"),root.toString().getBytes("UTF-8"));
  Book a=FourChecks.open(new File(root,"local"));
  JSONObject item=a.stage(new ByteArrayInputStream(new byte[]{5,6,7})).put("kind","career").put("name","续证样本").put("expires","2027-12-31").put("gradeYear","高一").put("location","书柜").put("story","四零一示例");
  a.save(item);String id=item.getString("id");a.addFile(id,new ByteArrayInputStream(new byte[]{1,3,7}),"续证样本",true);
  a.activate(id,a.get(id).getJSONArray("extras").getJSONObject(0).getString("id"),new JSONObject().put("number","000099").put("expires","2032-11-23"));
  a.pack(new JSONObject().put("name","求职").put("ids",new JSONArray().put(id)),false);
  try(FileOutputStream out=new FileOutputStream(new File(root,"backup.hbk"))){a.backup(out,BookCheck.pass);}
 }
}
