package cn.local.medalbook;

import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.json.JSONObject;

/** Write synthetic fixtures for the independent readers in check_exports.py. */
public final class ExportSamples {
    private static final Path DIR=Paths.get("work","qa","exports");
    private static Word.Picture picture(boolean tall)throws IOException{
        BufferedImage page=new BufferedImage(tall?320:640,tall?640:320,BufferedImage.TYPE_INT_RGB);
        for(int x=0;x<page.getWidth();x++)for(int y=0;y<page.getHeight();y++)
            page.setRGB(x,y,(tall?0x00bacc:0xc4a000)+(x/5+y/8)%40);
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        if(!ImageIO.write(page,"jpg",data))throw new IOException("missing JPEG writer");
        return new Word.Picture(data.toByteArray(),page.getWidth(),page.getHeight());
    }
    private static OutputStream sink(String name)throws IOException{
        return Files.newOutputStream(DIR.resolve(name));
    }
    public static void main(String[] args)throws Exception{
        Files.createDirectories(DIR);
        Word.Picture landscape=picture(false),portrait=picture(true);
        JSONObject a=new JSONObject().put("kind","award").put("id","a").put("name","奖项 & <A> 🏅")
            .put("issuer","虚构\u0007学校").put("date","2024-02-29").put("level","市级")
            .put("holder","合成姓名甲").put("number","00123456789012345678").put("location","档案柜十二")
            .put("raw","原文测试值").put("note","备注测试值").put("story","故事测试值").put("pages",2);
        JSONObject b=new JSONObject().put("kind","career").put("id","b").put("name","=1+2")
            .put("issuer","样例颁发单位").put("date","2025-03").put("indefinite",true)
            .put("holder","合成姓名乙").put("number","0000400").put("location","档案柜八").put("pages",1);
        List<JSONObject> data=Arrays.asList(a,b);
        for(boolean personal:new boolean[]{false,true}){
            JSONObject settings=new JSONObject().put("number",personal).put("holder",personal).put("location",personal);
            String suffix=personal?"-full":"-basic";
            for(String mode:new String[]{"proof","table","text"}){
                settings.put("mode",mode).put("image",personal&&mode.equals("proof"));
                try(OutputStream out=sink(mode+suffix+".docx")){
                    Word.write(out,data,settings,r->r==a?landscape:portrait);
                }
            }
            JSONObject tagged=new JSONObject(a.toString()).put("category","考试_x2026_秋季 _x0041_ _x005F_ _xD83C__xDFC5_ _X0041_");
            try(OutputStream out=sink("ledger"+suffix+".xlsx")){Ledger.write(out,Arrays.asList(tagged,b),settings);}
        }
        JSONObject detailed=new JSONObject(a.toString()).put("prize","一等奖").put("project","技能测评")
            .put("major","机械工程").put("hours","36").put("score","92.5").put("grade","二级").put("expires","2032-09-14");
        JSONObject wrapped=new JSONObject(detailed.toString()).put("id","c")
            .put("name","校园科技节机械工程与自动化创新设计活动小组联合实践训练阶段成果展示证明")
            .put("issuer","示例学校机械工程与自动化学院学生创新训练中心、示例学校校园科技节联合活动组委会");
        try(OutputStream out=sink("proof-packed.docx")){
            JSONObject settings=new JSONObject().put("mode","proof").put("image",true).put("holder",true).put("number",true);
            Word.write(out,Arrays.asList(detailed,wrapped),settings,r->portrait);
        }
        List<JSONObject> many=new ArrayList<>();
        for(int n=1;n<=60;n++)many.add(new JSONObject(wrapped.toString()).put("name",String.format(Locale.ROOT,"T%03d ",n)+wrapped.getString("name")));
        try(OutputStream out=sink("table-long.docx")){
            Word.write(out,many,new JSONObject().put("mode","table"),r->portrait);
        }
        for(String mode:new String[]{"pdf","zip"})for(int mb:new int[]{0,2,5}){
            JSONObject settings=new JSONObject().put("mode",mode).put("index",mode.equals("pdf")).put("limit",mb);
            try(OutputStream out=sink("data"+mb+"."+mode)){
                Packet.write(out,Packet.withIndex(data,settings),settings,
                    (r,page,cap)->r==a&&page==0?landscape:portrait);
            }
        }
        System.out.println("Wrote 16 synthetic export samples to "+DIR);
    }
}
