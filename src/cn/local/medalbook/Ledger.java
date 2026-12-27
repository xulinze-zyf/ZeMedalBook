package cn.local.medalbook;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;

// All user values are stored as inline text. Leading zeroes stay intact.
final class Ledger{
    private static final String NS="http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String R="http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    private static final String TYPES="application/vnd.openxmlformats-officedocument.spreadsheetml.";
    private static final String REL="<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">";
    private static void put(ZipOutputStream z,String name,String text)throws IOException{
        z.putNextEntry(new ZipEntry(name));z.write(text.getBytes(StandardCharsets.UTF_8));z.closeEntry();
    }
    private static String escape(String s){
        // Excel treats even inline string values such as “考试_x2026_秋季”
        // as escaped characters. Quote only the leading underscore so
        // literal codes, including _x005F_ itself, survive a round trip.
        return s.replaceAll("[\\p{Cntrl}\\uFFFE\\uFFFF]"," ").replaceAll("_(?=x[0-9a-fA-F]{4}_)","_x005F_")
            .replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");
    }
    static void write(OutputStream stream,List<JSONObject> rows,JSONObject settings)throws Exception{
        if(rows.isEmpty())throw new IOException("请先选择档案");
        for(JSONObject x:rows)Word.check(x);
        List<String[]> cols=new ArrayList<>();
        for(String spec:new String[]{"index/序号/8","name/档案名称/38","subtype/类型/18","holder/持有人/16","number/编号/27","date/签发日期/16","expires/有效期至/16","issuer/颁发单位/32","stage/成长阶段/13","schoolYear/学年/16","gradeYear/年级/14","term/学期/12","level/获奖级别/14","prize/获奖等级/15","score/成绩/12","grade/证书等级/16","major/专业/25","category/标签/16","location/原件位置/29"}){
            String[] part=spec.split("/");
            if(part[0].matches("holder|number|location")&&!settings.optBoolean(part[0]))continue;
            cols.add(part);
        }
        StringBuilder xml=new StringBuilder("<worksheet xmlns='"+NS+"'><sheetViews><sheetView workbookViewId='0'><pane ySplit='1' topLeftCell='A2' activePane='bottomLeft' state='frozen'/></sheetView></sheetViews><cols>");
        for(int i=1;i<=cols.size();i++)xml.append("<col min='"+i+"' max='"+i+"' width='"+cols.get(i-1)[2]+"' customWidth='1'/>");
        xml.append("</cols><sheetData>");
        for(int i=0;i<=rows.size();i++){
            JSONObject row=i>0?rows.get(i-1):null;
            xml.append("<row r='"+(i+1)+"' ht='"+(i==0?28:36)+"' customHeight='1'>");
            for(int j=0;j<cols.size();j++){
                String[] col=cols.get(j);String k=col[0];
                String val=i==0?col[1]:k.equals("index")?""+i:row.optString(k);
                if(i>0&&k.equals("subtype")&&val.isEmpty())val=Word.kind(row);
                if(i>0&&k.equals("expires")&&row.optBoolean("indefinite"))val="长期";
                xml.append("<c r='"+(char)('A'+j)+(i+1)+"' s='"+(i==0?1:i%2==0?2:0)+"' t='inlineStr'><is><t xml:space='preserve'>").append(escape(val)).append("</t></is></c>");
            }
            xml.append("</row>");
        }
        xml.append("</sheetData><autoFilter ref='A1:"+(char)('A'+cols.size()-1)+(rows.size()+1)+"'/></worksheet>");
        String styles="<styleSheet xmlns='"+NS+"'><fonts count='2'><font><sz val='11'/><name val='Microsoft YaHei'/></font><font><b/><sz val='11'/><color rgb='FFFFFFFF'/><name val='Microsoft YaHei'/></font></fonts>"+
                "<fills count='4'><fill><patternFill patternType='none'/></fill><fill><patternFill patternType='gray125'/></fill><fill><patternFill patternType='solid'><fgColor rgb='FF862C41'/></patternFill></fill><fill><patternFill patternType='solid'><fgColor rgb='FFF8F0E6'/></patternFill></fill></fills>"+
                "<borders count='1'><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count='1'><xf numFmtId='0' fontId='0' fillId='0' borderId='0'/></cellStyleXfs><cellXfs count='3'>";
        for(int i=0;i<3;i++)styles+="<xf numFmtId='0' fontId='"+(i==1?1:0)+"' fillId='"+(i==0?0:i+1)+"' borderId='0' xfId='0' applyFont='1' applyFill='1' applyAlignment='1'><alignment vertical='center' horizontal='"+(i==1?"center":"left")+"' wrapText='1'/></xf>";
        styles+="</cellXfs><cellStyles count='1'><cellStyle name='Normal' xfId='0' builtinId='0'/></cellStyles></styleSheet>";
        try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(stream))){
            put(z,"[Content_Types].xml","<Types xmlns='http://schemas.openxmlformats.org/package/2006/content-types'><Default Extension='rels' ContentType='application/vnd.openxmlformats-package.relationships+xml'/><Default Extension='xml' ContentType='application/xml'/><Override PartName='/xl/workbook.xml' ContentType='"+TYPES+"sheet.main+xml'/><Override PartName='/xl/worksheets/sheet1.xml' ContentType='"+TYPES+"worksheet+xml'/><Override PartName='/xl/styles.xml' ContentType='"+TYPES+"styles+xml'/></Types>");
            put(z,"_rels/.rels",REL+"<Relationship Id='rId1' Type='"+R+"/officeDocument' Target='xl/workbook.xml'/></Relationships>");
            put(z,"xl/workbook.xml","<workbook xmlns='"+NS+"' xmlns:r='"+R+"'><sheets><sheet name='荣誉与证书' sheetId='1' r:id='rId1'/></sheets></workbook>");
            put(z,"xl/_rels/workbook.xml.rels",REL+"<Relationship Id='rId1' Type='"+R+"/worksheet' Target='worksheets/sheet1.xml'/><Relationship Id='rId2' Type='"+R+"/styles' Target='styles.xml'/></Relationships>");
            put(z,"xl/styles.xml",styles);
            put(z,"xl/worksheets/sheet1.xml",xml.toString());
        }
    }
}
