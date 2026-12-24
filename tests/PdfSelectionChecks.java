package cn.local.medalbook;
import java.io.*;
import java.util.*;
import org.json.*;
public class PdfSelectionChecks {
    static int count;
    static void ok(boolean yes,String name){if(!yes)throw new AssertionError(name);System.out.println(++count+" PASS "+name);}
    interface Call {void run()throws Exception;}
    static boolean failed(Call call){try{call.run();return false;}catch(Exception expected){return true;}}
    public static void main(String[] args)throws Exception{
        PdfSelection<String> p=new PdfSelection<>(false);
        ok(failed(p::describe),"no empty review");
        p.add("a","证书甲.pdf",500);p.add("a","重复.pdf",700);
        p.add("b"," ",-1);p.add("c","过大.pdf",Book.FILE_LIMIT+1);p.add("d","空文件.pdf",0);p.add("e","证书甲.pdf",Book.FILE_LIMIT);
        JSONArray a=p.describe().getJSONArray("files");
        ok(a.length()==5,"deduplicate a repeated URI only");
        ok(a.getJSONObject(1).getString("name").equals("文件 2.pdf")&&!a.getJSONObject(1).getBoolean("blocked"),"metadata unavailable");
        ok(a.getJSONObject(2).getBoolean("blocked")&&a.getJSONObject(3).getBoolean("blocked"),"zero byte and too large");
        ok(!a.getJSONObject(4).getBoolean("blocked"),"exact size boundary");
        ok(p.selected(p.token,new JSONArray("[4,1,4,0]")).equals(Arrays.asList("e","b","a")),"deduplicated selected order");
        ok(failed(()->p.selected("old",new JSONArray("[0]"))),"stale session");
        ok(failed(()->p.selected(p.token,new JSONArray("[6]"))),"invalid row");
        ok(failed(()->p.selected(p.token,new JSONArray("[0,2]"))),"too large");
        ok(failed(()->p.selected(p.token,new JSONArray())),"none selected");
        PdfSelection<String> privatePdf=new PdfSelection<>(true);
        privatePdf.add("priv","证件.pdf",20);
        ok(failed(()->privatePdf.add("back","背面.pdf",30)),"one file per side");
        ok(privatePdf.selected(privatePdf.token,new JSONArray("[0]")).equals(Collections.singletonList("priv")),"private import");
        ok(!privatePdf.describe().has("uri")&&!privatePdf.describe().toString().contains("priv"),"no provider URI exposed");
        byte[] real=("%PDF-1.7\n"+new String(new char[16000])+"\n%%EOF").getBytes("UTF-8");
        ok(Arrays.equals(PdfSelection.checked(new ByteArrayInputStream(real)).readAllBytes(),real),"header check does not consume the original");
        for(String body:new String[]{"%PDF","file.jpg","","%PDf-","%PDF "})
            ok(failed(()->PdfSelection.checked(new ByteArrayInputStream(body.getBytes("UTF-8")))),"not PDF "+body);
    }
}
