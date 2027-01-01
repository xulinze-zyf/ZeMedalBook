package cn.local.medalbook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;

final class Word {
    static class Picture {
        final byte[] jpeg;final int width,height;
        Picture(byte[] jpeg,int w,int h){this.jpeg=jpeg;width=w;height=h;}
    }
    interface Images{Picture load(JSONObject row)throws Exception;}
    static void check(JSONObject r)throws Exception{
        if(Book.sensitiveOutput(r))
            throw new IOException("请移除个人证件、待校对和回收站中的档案");
    }
    static String kind(JSONObject o){
        String label=o.optString("subtype");if(!label.isEmpty())return label;
        switch(o.optString("kind")){
            case "award":return "荣誉奖状";
            case "school":return "学历学位";
            case "career":return "资格证书";
            case "course":return "培训证书";
            default:return "其他证明";
        }
    }
    private static String esc(String a){return a.replaceAll("[\\p{Cntrl}\\uFFFE\\uFFFF]"," ").replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
    private static final String DOC="http://schemas.openxmlformats.org/officeDocument/2006/relationships/";
    private static final String REL="<Relationships xmlns='http://schemas.openxmlformats.org/package/2006/relationships'>";
    private static final String NS="http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static String rel(String id,String kind,String target){
        return "<Relationship Id='"+id+"' Type='"+DOC+kind+"' Target='"+target+"'/>";
    }
    private static void add(ZipOutputStream out,String path,String value)throws IOException{
        out.putNextEntry(new ZipEntry(path));out.write(value.getBytes(StandardCharsets.UTF_8));out.closeEntry();
    }
    private static String para(String text,String style,boolean page){
        return "<w:p><w:pPr><w:pStyle w:val='"+style+"'/>"+(page?"<w:pageBreakBefore/>":"")+"</w:pPr><w:r><w:t xml:space='preserve'>"+esc(text)+"</w:t></w:r></w:p>";
    }
    private static String style(String name,String display,int size,boolean title){
        return "<w:style w:type='paragraph' w:styleId='"+name+"'><w:name w:val='"+display+"'/><w:pPr>"+(title?"<w:keepNext/>":"")+"<w:spacing w:after='"+(title?200:120)+"' w:line='264' w:lineRule='auto'/></w:pPr><w:rPr><w:rFonts w:ascii='Times New Roman' w:hAnsi='Times New Roman' w:eastAsia='宋体'/>"+(title?"<w:b/>":"")+"<w:color w:val='000000'/><w:sz w:val='"+size+"'/></w:rPr></w:style>";
    }
    private static String join(String sep,String... values){
        StringBuilder b=new StringBuilder();
        for(String v:values)if(!v.isEmpty()){if(b.length()>0)b.append(sep);b.append(v);}
        return b.toString();
    }
    private static String cnDate(String raw){
        if(raw.isEmpty())return "";
        String[] a=raw.split("-");
        return a[0]+"年"+(a.length>1?Integer.parseInt(a[1])+"月":"")+(a.length>2?Integer.parseInt(a[2])+"日":"");
    }
    private static String info(JSONObject x,JSONObject settings){
        return join("，",settings.optBoolean("holder")?x.optString("holder"):"",
                settings.optBoolean("number")&&!x.optString("number").isEmpty()?"编号 "+x.optString("number"):"");
    }
    private static String table(List<JSONObject> rows,JSONObject options){
        int[] widths={730,1470,3450,1560,2150};
        String[] head={"序号","日期","名称及类别","级别与等级","颁发单位"};
        StringBuilder t=new StringBuilder("<w:tbl><w:tblPr><w:tblW w:type='dxa' w:w='9360'/><w:tblBorders>");
        for(String b:new String[]{"top","left","bottom","right","insideH","insideV"})t.append("<w:"+b+" w:val='single' w:sz='5' w:color='D9D9D9'/>");
        t.append("</w:tblBorders><w:tblLayout w:type='fixed'/><w:tblCellMar>");
        for(String b:new String[]{"top","left","bottom","right"})t.append("<w:"+b+" w:type='dxa' w:w='95'/>");
        t.append("</w:tblCellMar></w:tblPr><w:tblGrid>");
        for(int n:widths)t.append("<w:gridCol w:w='"+n+"'/>");
        t.append("</w:tblGrid>");
        for(int i=0;i<=rows.size();i++){
            String[] vals=head;
            if(i>0){
                JSONObject x=rows.get(i-1);
                vals=new String[]{String.valueOf(i),x.optString("date").replace('-','.'),join("\n",x.optString("name"),join("，",kind(x),info(x,options))),
                        join(" ",x.optString("level"),x.optString("prize"),x.optString("grade"),x.optString("score")),x.optString("issuer")};
            }
            t.append("<w:tr><w:trPr><w:cantSplit/>"+(i==0?"<w:tblHeader/>":"")+"</w:trPr>");
            for(int j=0;j<5;j++){
                t.append("<w:tc><w:tcPr><w:tcW w:type='dxa' w:w='"+widths[j]+"'/><w:shd w:fill='"+(i==0?"E3EAF2":i%2==0?"F6F8FA":"FFFFFF")+"'/></w:tcPr>");
                for(String line:vals[j].split("\n")){
                    t.append("<w:p><w:pPr><w:pStyle w:val='Cell'/><w:spacing w:after='45'/><w:jc w:val='"+(j==0?"center":"left")+"'/></w:pPr><w:r>"+(i==0?"<w:rPr><w:b/></w:rPr>":"")+"<w:t>"+esc(line.isEmpty()?"—":line)+"</w:t></w:r></w:p>");
                }
                t.append("</w:tc>");
            }
            t.append("</w:tr>");
        }
        return t.append("</w:tbl><w:p/>").toString();
    }
    private static int lines(String text,int columns){
        int units=0;
        for(int i=0;i<text.length();){
            int cp=text.codePointAt(i);
            units+=cp<128&&"MWmw@%".indexOf(cp)<0?1:2;
            i+=Character.charCount(cp);
        }
        return Math.max(1,(units+2*columns-1)/(2*columns));
    }
    private static String picture(int i,Picture p,int textPoints){
        // Keep a conservative 648 pt picture budget within A4's 697.9 pt text area.
        // The reserve absorbs line height differences across Word and other readers.
        double height=Math.min(4650000.0,12700.0*Math.max(180,648-24-textPoints));
        double scale=Math.min(5943600.0/p.width,height/p.height);
        String size=" cx='"+(long)(p.width*scale)+"' cy='"+(long)(p.height*scale)+"' ";
        return "<w:p><w:pPr><w:spacing w:before='160' w:line='240' w:lineRule='auto'/><w:jc w:val='center'/></w:pPr><w:r><w:drawing>"+
        "<wp:inline xmlns:wp='http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing' xmlns:a='http://schemas.openxmlformats.org/drawingml/2006/main' xmlns:pic='http://schemas.openxmlformats.org/drawingml/2006/picture'>"+
        "<wp:extent"+size+"/><wp:docPr id='"+i+"' name='证书图片 "+i+"'/><a:graphic><a:graphicData uri='http://schemas.openxmlformats.org/drawingml/2006/picture'>"+
        "<pic:pic><pic:nvPicPr><pic:cNvPr id='"+i+"' name='Original'/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed='pic"+i+"'/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>"+
        "<pic:spPr><a:xfrm><a:off x='0' y='0'/><a:ext"+size+"/></a:xfrm><a:prstGeom prst='rect'><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic>"+
        "</wp:inline></w:drawing></w:r></w:p>";
    }
    static void write(OutputStream stream,List<JSONObject> rows,JSONObject opt,Images images)throws Exception{
        String mode=opt.getString("mode");
        if(!mode.matches("proof|table|text")||rows.isEmpty())throw new IOException("先选择档案");
        for(JSONObject x:rows)check(x);
        StringBuilder body=new StringBuilder("<w:document xmlns:w='"+NS+"' xmlns:r='"+DOC.substring(0,DOC.length()-1)+"'><w:body>");
        StringBuilder rels=new StringBuilder(REL+rel("styles","styles","styles.xml"));
        try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(stream))){
            add(z,"[Content_Types].xml","<Types xmlns='http://schemas.openxmlformats.org/package/2006/content-types'><Default Extension='rels' ContentType='application/vnd.openxmlformats-package.relationships+xml'/><Default Extension='xml' ContentType='application/xml'/><Default Extension='jpg' ContentType='image/jpeg'/><Override PartName='/word/document.xml' ContentType='application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml'/><Override PartName='/word/styles.xml' ContentType='application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml'/></Types>");
            add(z,"_rels/.rels",REL+rel("doc","officeDocument","word/document.xml")+"</Relationships>");
            add(z,"word/styles.xml","<w:styles xmlns:w='"+NS+"'>"+style("Normal","Normal",24,false)+style("Cell","Cell",21,false)+style("Title","Title",36,true)+style("Heading1","heading 1",30,true)+"</w:styles>");
            int i=0;
            if(mode.equals("table"))body.append(para("荣誉与证书汇总表","Title",false)).append(table(rows,opt));
            else if(mode.equals("text")){
                body.append(para("获奖与获证经历","Title",false));
                for(JSONObject x:rows){
                    String name=x.optString("name"),prize=x.optString("prize"),level=x.optString("level");
                    String desc=join(" ",name,name.contains(level)?"":level,name.contains(prize)?"":prize,x.optString("grade"),x.optString("score"));
                    String issuer=x.optString("issuer");
                    body.append(para(join("，",cnDate(x.optString("date")),info(x,opt),"获得"+desc,issuer.isEmpty()?"":"由"+issuer+"颁发")+"。","Normal",false));
                }
            }else for(JSONObject x:rows){
                i++;
                String title=x.getString("name"),category="类别　"+kind(x);
                body.append(para(title,"Title",i>1));
                body.append(para(category,"Normal",false));
                int textPoints=34*lines(title,24)+24*lines(category,36);
                String[] keys={"date","holder","issuer","number","level","prize","project","major","hours","score","grade","expires"};
                String[] names={"日期","持有人","颁发单位","证书编号","级别","获奖等级","项目","专业","学时","成绩","证书等级","有效期至"};
                for(int j=0;j<keys.length;j++){
                    String k=keys[j],v=x.optString(k);
                    if((k.equals("holder")||k.equals("number"))&&!opt.optBoolean(k))continue;
                    if(k.equals("expires")&&x.optBoolean("indefinite"))v="长期";
                    if(!v.isEmpty()){
                        String field=names[j]+"　"+v;
                        body.append(para(field,"Normal",false));
                        textPoints+=24*lines(field,36);
                    }
                }
                if(opt.optBoolean("image")){
                    Picture p=images.load(x);String path="media/record"+i+".jpg";
                    z.putNextEntry(new ZipEntry("word/"+path));z.write(p.jpeg);z.closeEntry();
                    rels.append(rel("pic"+i,"image",path));body.append(picture(i,p,textPoints));
                }
            }
            body.append("<w:sectPr><w:pgSz w:w='11906' w:h='16838' w:orient='portrait'/><w:pgMar w:top='1440' w:right='1273' w:bottom='1440' w:left='1273' w:header='720' w:footer='720' w:gutter='0'/></w:sectPr></w:body></w:document>");
            add(z,"word/_rels/document.xml.rels",rels.append("</Relationships>").toString());
            add(z,"word/document.xml",body.toString());
        }
    }
}
