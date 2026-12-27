package cn.local.medalbook;

import org.json.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;

/** Writes only flattened JPEG pixels into output containers. Never forwards a source PDF. */
final class Packet {
    interface Render {Word.Picture get(JSONObject row,int page,int budget)throws Exception;}
    // Resolve at preview time and again after the destination picker returns.
    // A replacement side or revision must never inherit a previous page's masks.
    static List<JSONObject> records(Book book,JSONObject opts)throws Exception{
        JSONArray keys=opts.getJSONArray("ids"),sources=opts.optJSONArray("sources");
        if(keys.length()<1)throw new IOException("请先选择档案");
        if(sources==null||sources.length()!=keys.length())throw new IOException("请重新选择要导出的档案");
        String mode=opts.getString("mode");
        if(!mode.matches("pdf|zip|proof|table|text|xlsx"))throw new IOException("格式无效");
        if(opts.optBoolean("privateCopy")){
            if(keys.length()!=1||!mode.equals("pdf"))throw new IOException("个人证件仅支持单份副本");
            JSONObject row=book.get(keys.getString(0));
            if(!row.optString("kind").equals("id")||row.optBoolean("review")||row.optLong("trashed")!=0||row.optBoolean("textOnly"))
                throw new IOException("请先校对个人证件");
            JSONObject side=opts.optBoolean("back")?row.optJSONObject("back"):Book.effective(row);
            if(side==null||!side.getString("id").equals(sources.optString(0)))
                throw new IOException("证件页面已变化，请重新预览");
            return Collections.singletonList(side);
        }
        List<JSONObject> list=new ArrayList<>();
        for(int i=0;i<keys.length();i++){
            JSONObject row=book.get(keys.getString(i));Word.check(row);
            JSONObject shown=Book.effective(row);
            if(!shown.getString("id").equals(sources.optString(i)))throw new IOException("选用的版本已变化，请重新预览");
            list.add(shown);
        }
        return withIndex(list,opts);
    }
    static List<JSONObject> withIndex(List<JSONObject> rows,JSONObject opts)throws Exception{
        if(!opts.optBoolean("index")||!"pdf".equals(opts.optString("mode"))||opts.optBoolean("privateCopy"))return rows;
        int pages=(rows.size()+15)/16,number=pages+1;
        List<JSONObject> combined=new ArrayList<>();JSONArray lines=new JSONArray();
        for(JSONObject r:rows){
            lines.put(new JSONObject().put("title",r.getString("name")).put("first",number));
            number+=r.optInt("pages",1);
        }
        combined.add(new JSONObject().put("id","toc").put("pages",pages).put("lines",lines));
        combined.addAll(rows);return combined;
    }
    static int total(List<JSONObject> rows,boolean first)throws Exception{
        long n=0;
        for(JSONObject x:rows)n+=first?1:x.optInt("pages",1);
        if(n<=0||n>2000)throw new IOException("请分批导出，每批最多 2000 页");
        return (int)n;
    }
    static int budget(JSONObject opts,int count)throws Exception{
        int mb=opts.optInt("limit");
        if(mb==0)return 0;
        if(mb!=2&&mb!=5)throw new IOException("大小选项无效");
        int cap=(mb*1000000-4096)/count-1400;
        if(cap<14500)throw new IOException("页数太多，请调大上限或分批保存");
        return cap;
    }
    private static class Count extends FilterOutputStream {
        long pos;
        Count(OutputStream out){super(out);}
        public void write(int b)throws IOException{out.write(b);pos++;}
        public void write(byte[] b,int off,int len)throws IOException{out.write(b,off,len);pos+=len;}
        void line(String s)throws IOException{write((s+"\n").getBytes(StandardCharsets.US_ASCII));}
    }
    static void write(OutputStream out,List<JSONObject> rows,JSONObject opts,Render render)throws Exception{
        int count=total(rows,false),cap=budget(opts,count);
        Count c=new Count(new BufferedOutputStream(out));
        if(opts.getString("mode").equals("zip")){
            try(ZipOutputStream z=new ZipOutputStream(c)){
                int i=0;
                for(JSONObject row:rows){
                    i++;
                    for(int j=0;j<row.optInt("pages",1);j++){
                        Word.Picture pic=render.get(row,j,cap);
                        ZipEntry entry=new ZipEntry(String.format(Locale.ROOT,"%03d/%03d.jpg",i,j+1));
                        CRC32 crc=new CRC32();crc.update(pic.jpeg);
                        entry.setMethod(ZipEntry.STORED);entry.setCrc(crc.getValue());entry.setSize(pic.jpeg.length);entry.setCompressedSize(pic.jpeg.length);
                        z.putNextEntry(entry);z.write(pic.jpeg);z.closeEntry();
                    }
                }
            }
        }else{
            long[] offsets=new long[3+count*3];int n=0;
            c.line("%PDF-1.4");c.write(new byte[]{37,-34,-83,-66,-17,10});
            offsets[1]=c.pos;c.line("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj");
            offsets[2]=c.pos;c.line("2 0 obj\n<< /Type /Pages /Count "+count+" /Kids [");
            for(int i=0;i<count;i++)c.line((3+i*3)+" 0 R");
            c.line("] >>\nendobj");
            for(JSONObject row:rows)for(int j=0;j<row.optInt("pages",1);j++){
                Word.Picture p=render.get(row,j,cap);int id=3+3*n++;
                int w=p.width,h=p.height,pw=w>h?842:595,ph=w>h?595:842;
                double scale=Math.min((pw-34d)/w,(ph-34d)/h);
                String draw=String.format(Locale.ROOT,"q %.3f 0 0 %.3f %.3f %.3f cm /Im Do Q\n",w*scale,h*scale,(pw-w*scale)/2,(ph-h*scale)/2);
                if(opts.optBoolean("index"))draw+="BT /F 9 Tf "+(pw/2-13)+" 6 Td ("+n+" / "+count+") Tj ET\n";
                offsets[id]=c.pos;c.line(id+" 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "+pw+" "+ph+"] /Resources << /Font << /F << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> >> /XObject << /Im "+(id+2)+" 0 R >> >> /Contents "+(id+1)+" 0 R >>\nendobj");
                offsets[id+1]=c.pos;c.line((id+1)+" 0 obj\n<< /Length "+draw.length()+" >>\nstream\n"+draw+"endstream\nendobj");
                offsets[id+2]=c.pos;c.line((id+2)+" 0 obj\n<< /Type /XObject /Subtype /Image /Width "+w+" /Height "+h+" /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "+p.jpeg.length+" >>\nstream");
                c.write(p.jpeg);c.line("\nendstream\nendobj");
            }
            long start=c.pos;c.line("xref\n0 "+offsets.length+"\n0000000000 65535 f ");
            for(int i=1;i<offsets.length;i++)c.line(String.format(Locale.ROOT,"%010d 00000 n ",offsets[i]));
            c.line("trailer\n<< /Size "+offsets.length+" /Root 1 0 R >>\nstartxref\n"+start+"\n%%EOF");
            c.flush();
        }
        if(cap!=0&&c.pos>opts.optInt("limit")*1000000L)throw new IOException("文件超出上限，请减少份数");
    }
    // Coordinates are relative to the oriented, cropped page, in ten-thousandths.
    static List<int[]> boxes(JSONObject opts,String id,int page,int w,int h)throws Exception{
        List<int[]> result=new ArrayList<>();JSONObject marks=opts.optJSONObject("marks");
        String key=id+"-"+page;
        if(marks==null||!marks.has(key))return result;
        JSONArray a=marks.getJSONArray(key);
        for(int i=0;i<a.length();i++){
            JSONArray m=a.getJSONArray(i);int x=m.getInt(0),y=m.getInt(1),u=m.getInt(2),v=m.getInt(3);
            if(x<0||y<0||u>10000||v>10000||u<=x||v<=y)throw new IOException("请重新画遮挡框");
            result.add(new int[]{Math.max(0,x*w/10000-2),Math.max(0,y*h/10000-2),Math.min(w,(u*w+9999)/10000+2),Math.min(h,(v*h+9999)/10000+2)});
        }
        return result;
    }
}
