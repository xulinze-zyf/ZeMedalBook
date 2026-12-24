package cn.local.medalbook;
import org.json.*;
import java.io.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.nio.file.*;
import javax.imageio.ImageIO;

public class Example {
    public static void main(String[] args)throws Exception{
        File work=new File("work/qa");
        int w=1400,h=970;
        BufferedImage img=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0xfffbf2));g.fillRect(0,0,w,h);
        g.setColor(new Color(0xa32b35));g.setStroke(new BasicStroke(8));g.drawRect(20,20,w-40,h-40);
        g.setFont(new Font("Microsoft YaHei",Font.BOLD,74));g.drawString("荣誉证书",535,165);
        g.setFont(new Font("Microsoft YaHei",Font.PLAIN,38));g.drawString("虚构样本",1120,100);
        g.setColor(Color.BLACK);g.setFont(new Font("Microsoft YaHei",Font.PLAIN,49));
        g.drawString("获奖人：林小禾",135,310);
        g.drawString("在校园科学创意大赛中荣获校级一等奖",135,440);
        g.drawString("证书编号：0012026",135,570);
        g.drawString("颁发单位：示例学校",135,700);
        g.drawString("颁发日期：2026年5月16日",135,830);
        g.dispose();
        File file=new File(work,"sample.jpg");ImageIO.write(img,"jpg",file);
        JSONObject first=new JSONObject().put("kind","award").put("holder","林小禾").put("number","0012026").put("name","校园科学创意大赛").put("level","校级").put("prize","一等奖").put("date","2026-05-16").put("issuer","示例学校");
        JSONObject second=new JSONObject().put("kind","career").put("name","计算机等级考试二级证书").put("date","2025-09").put("issuer","测试中心");
        for(String m:new String[]{"table","text","proof"}){
            JSONObject opt=new JSONObject().put("mode",m).put("image",true);
            try(FileOutputStream out=new FileOutputStream(new File(work,m+".docx"))){
                Word.write(out,m.equals("proof")?Arrays.asList(first):Arrays.asList(first,second),opt,x->new Word.Picture(Files.readAllBytes(file.toPath()),w,h));
            }
        }
        try{Word.check(new JSONObject().put("kind","id"));throw new AssertionError();}catch(IOException expected){}
        try{Word.check(new JSONObject().put("kind","award").put("review",true));throw new AssertionError();}catch(IOException expected){}
        System.out.println("Private documents and pending confirmation excluded");
        if(args.length>0){
            String assets=Files.isDirectory(Paths.get("assets"))?"assets":"work/Honor41/assets";
            try(ReaderEngine engine=new ReaderEngine(n->Files.readAllBytes(Paths.get(assets,n)))){
                long start=System.currentTimeMillis();
                String raw=engine.scan(img.getRGB(0,0,w,h,null,0,w),w,h);
                JSONObject suggestions=Suggest.parse(raw,"");
                System.out.println(raw+"\n"+suggestions+" time="+(System.currentTimeMillis()-start));
                if(!"award".equals(suggestions.optString("kind"))||!"0012026".equals(suggestions.optString("number"))||!"2026-05-16".equals(suggestions.optString("date")))throw new AssertionError("unexpected OCR fields");
            }
        }
        JSONObject dateCheck=Suggest.parse("职业资格证书\n证书编号：001234\n发证日期：2025年3月1日\n有效期至：2028年3月1日","");
        if(!dateCheck.getString("number").equals("001234")||!dateCheck.getString("expires").equals("2028-03-01")||!dateCheck.getString("date").equals("2025-03-01"))throw new AssertionError();
        System.out.println("Date and number checks passed");
    }
}
