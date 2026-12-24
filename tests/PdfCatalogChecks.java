package cn.local.medalbook;

import org.json.*;
import java.io.*;
import java.util.*;
public class PdfCatalogChecks {
    static int passed;
    static void ok(boolean b,String name){
        if(!b)throw new AssertionError(name);
        System.out.println(++passed+" PASS "+name);
    }
    interface Task{void run()throws Exception;}
    static boolean blocked(Task run){try{run.run();return false;}catch(Exception e){return true;}}
    public static void main(String[] args)throws Exception{
        PdfCatalog<String> shelf=new PdfCatalog<>();
        int[] n={0};
        boolean clean=shelf.collect("root","root","R1",(folder,child)->{
            n[0]++;
            if(folder.equals("root")){
                child.accept("1","a",false,"奖状.PDF","application/octet-stream",81,2300);
                child.accept("2","b",false,"相册","image/jpeg",345,1700);
                child.accept("3","c",false,"成绩单", "application/pdf",1024,4000);
                child.accept("4","d",false,"毕业证书.pdf.jpg","image/jpeg",30,3300);
                child.accept("sub","sub",true,"在校证明",null,0,0);
                child.accept("sub","sub",true,"在校证明",null,0,0);
            }else{
                child.accept("root","root",true,"根目录",null,0,0);
                child.accept("5","e",false,"资格证书.pdf",null,-1,7000);
                child.accept("6","f",false,"空.pdf","application/pdf",0,7000);
                child.accept("7","g",false,"大.pdf","application/pdf",Book.FILE_LIMIT+1,7000);
            }
        },()->false);
        ok(clean&&n[0]==2,"subfolders and cycle detection");
        ok(shelf.entries.size()==5,"only PDFs, extension fallback");
        ok(shelf.entries.get(2).getString("folder").equals("在校证明"),"subfolder name");
        ok(shelf.entries.get(2).getLong("modified")==7000,"modification time");
        ok(!shelf.entries.get(2).getBoolean("blocked"),"unknown length");
        ok(shelf.entries.get(3).getBoolean("blocked")&&shelf.entries.get(4).getBoolean("blocked"),"zero and oversize");
        ok(!shelf.entries.get(0).has("uri")&&!shelf.entries.get(2).has("path"),"no provider URI exposed");
        shelf.collect("sub","sub","R2",(f,child)->{
            child.accept("other/doc/5","e",false,"资格证书.pdf","application/pdf",8192,9000);
            child.accept("other/doc/5","e",false,"资格证书.pdf","application/pdf",8192,9000);
            child.accept("8","new",false,"资格证书.pdf","application/pdf",3192,7000);
        },()->false);
        ok(shelf.entries.size()==6,"same URI identity across trees deduplicated, distinct equal names preserved");
        ok(shelf.entries.get(2).getJSONArray("groups").length()==2,"visible in both overlapping roots");
        String token=shelf.files.token;
        ok(shelf.selected(token,new JSONArray("[5,2,0]"),false).equals(Arrays.asList("8","5","1")),"selection order");
        ok(blocked(()->shelf.selected(token,new JSONArray("[0,1]"),true)),"single private document");
        ok(blocked(()->shelf.selected(token,new JSONArray("[4]"),false)),"oversize refused");
        ok(blocked(()->shelf.selected("stale",new JSONArray("[1]"),false)),"stale selection refused");
        ok(blocked(()->shelf.selected(token,new JSONArray("[99]"),false)),"missing index refused");
        ok(!shelf.collect("no","missing","R3",(a,visitor)->{throw new SecurityException();},()->false),"lost permission indicated");
        ok(blocked(()->shelf.collect("s","id","R4",(a,v)->{},()->true)),"cancelled enumeration");
        ok(shelf.entries.size()==6,"accessible folder unaffected");
        PdfCatalog<String> big=new PdfCatalog<>();
        big.collect("i","i","R5",(a,v)->{for(int i=0;i<1067;i++)v.accept("file"+i,"ref"+i,false,"考级"+i+".PDF",null,199,i);},()->false);
        ok(big.entries.size()==1067&&big.entries.get(1066).getInt("id")==1066,"large directory");
        ok(big.selected(big.files.token,new JSONArray("[1066]"),true).get(0).equals("file1066"),"last document selectable");
    }
}
