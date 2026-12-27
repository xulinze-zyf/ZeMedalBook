package cn.local.medalbook;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.os.*;
import java.io.*;
import android.content.Context;

import java.util.List;
import org.json.*;

final class Media {
    private static String type(File f) throws IOException {
        byte[] head = new byte[5];
        try (InputStream in = new FileInputStream(f)) {
            if (in.read(head)==5 && "%PDF-".equals(new String(head,"US-ASCII"))) return "pdf";
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(),o);
        if (o.outMimeType == null || o.outWidth<=0 || o.outHeight<=0)
            throw new IOException("无法读取，请换一张图片或未加密的 PDF");
        String ext = o.outMimeType.replace("image/","").replace("jpeg","jpg");
        if (!ext.matches("jpg|png|webp|heic|heif|avif|gif|bmp"))
            throw new IOException("请使用 JPG、PNG、常见照片或 PDF");
        return ext;
    }
    static void preview(File f, File thumb, JSONObject meta) throws Exception {
        String ext = type(f);
        meta.put("ext",ext).put("pages",1);
        try (FileOutputStream out = new FileOutputStream(thumb)) {
            render(f,ext,0,580,meta,out);
        }
    }
    static byte[] large(File f,int page) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        render(f,type(f),page,2600,null,out);
        return out.toByteArray();
    }
    private static void render(File f, String ext, int page, int edge, JSONObject info, OutputStream out) throws Exception {
        Bitmap b;
        if (ext.equals("pdf")) {
            try (ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
                 PdfRenderer pdf = new PdfRenderer(fd)) {
                if (info!=null) info.put("pages",pdf.getPageCount());
                try (PdfRenderer.Page p = pdf.openPage(page)) {
                    double factor = edge / (double)Math.max(p.getWidth(),p.getHeight());
                    b = Bitmap.createBitmap(Math.max(1,(int)(p.getWidth()*factor)),Math.max(1,(int)(p.getHeight()*factor)),Bitmap.Config.ARGB_8888);
                    b.eraseColor(Color.WHITE);
                    p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                }
            } catch (SecurityException e) { throw new IOException("请使用未加密的 PDF"); }
        } else {
            b = Build.VERSION.SDK_INT >= 28 ? Api28.file(f,edge) : legacy(f,edge);
            if (b == null) throw new IOException("这张照片无法读取");
            if (b.hasAlpha()) {
                Bitmap white = Bitmap.createBitmap(b.getWidth(),b.getHeight(),Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(white);
                c.drawColor(Color.WHITE);
                c.drawBitmap(b,0,0,null);
                b.recycle();
                b = white;
            }
        }
        try {
            if(info!=null&&!ext.equals("pdf")){
                int w=b.getWidth(),h=b.getHeight();
                int[] pixels=new int[w*h];b.getPixels(pixels,0,w,0,0,w,h);
                PhotoCheck.inspect(pixels,w,h,info);
            }
            if (!b.compress(Bitmap.CompressFormat.JPEG,edge>600?94:87,out)) throw new IOException("无法创建预览");
        } finally { b.recycle(); }
    }
    private static ReaderEngine engine;
    private static String pdfText(File f,int page){
        if(Build.VERSION.SDK_INT<35)return "";
        try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer pdf=new PdfRenderer(fd);PdfRenderer.Page p=pdf.openPage(page)){
            StringBuilder sb=new StringBuilder();
            for(Object block:(List<?>)p.getClass().getMethod("getTextContents").invoke(p)){
                sb.append(block.getClass().getMethod("getText").invoke(block)).append('\n');
                if(sb.length()>=Book.RAW_LIMIT)break;
            }
            return sb.toString().trim();
        }catch(Exception e){return "";}
    }
    private static float distance(float[] a,int i,int j){
        return (float)Math.hypot(a[i]-a[j],a[i+1]-a[j+1]);
    }
    private static Bitmap rectify(Bitmap src,String fix){
        if(fix==null||!fix.matches("(?:[0-9]{1,4},){8}[01]"))return src;
        String[] v=fix.split(",");float[] a=new float[8];
        for(int j=0;j<8;j++)a[j]=Math.min(1000,Integer.parseInt(v[j]))/1000f*(j%2==0?src.getWidth():src.getHeight());
        int w=Math.round(Math.max(distance(a,0,2),distance(a,4,6))),h=Math.round(Math.max(distance(a,0,6),distance(a,2,4)));
        if(w<8||h<8)return src;
        float scale=Math.min(1f,Math.max(src.getWidth(),src.getHeight())/(float)Math.max(w,h));
        w=Math.max(1,Math.round(w*scale));h=Math.max(1,Math.round(h*scale));
        Matrix m=new Matrix();if(!m.setPolyToPoly(a,0,new float[]{0,0,w,0,w,h,0,h},0,4))return src;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        if(v[8].equals("1"))p.setColorFilter(new ColorMatrixColorFilter(new float[]{
            1.16f,0,0,0,-13, 0,1.16f,0,0,-13, 0,0,1.16f,0,-13, 0,0,0,1,0}));
        Bitmap dest=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(dest);c.drawColor(Color.WHITE);c.drawBitmap(src,m,p);src.recycle();
        return dest;
    }
    static byte[] adjusted(byte[] jpeg,String fix)throws Exception{
        if(fix==null||fix.isEmpty())return jpeg;
        Bitmap b=rectify(BitmapFactory.decodeByteArray(jpeg,0,jpeg.length),fix);
        try{
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG,94,out);return out.toByteArray();
        }finally{b.recycle();}
    }
    static Bitmap oriented(File f,int page,int turn,int bound,String fix)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        render(f,type(f),page,bound,null,out);
        byte[] b=out.toByteArray();
        Bitmap image=rectify(BitmapFactory.decodeByteArray(b,0,b.length),fix);
        if(turn==0)return image;
        Matrix m=new Matrix();m.setRotate(90*turn);
        Bitmap rotated=Bitmap.createBitmap(image,0,0,image.getWidth(),image.getHeight(),m,true);
        if(image!=rotated)image.recycle();
        return rotated;
    }
    static synchronized String recognize(Context context,File f,int turn,int page,String fix)throws Exception{
        String text=type(f).equals("pdf")?pdfText(f,page):"";
        // A selectable footer, watermark or heading is not necessarily the
        // certificate. Look for a scanned layer on sparsely populated pages.
        if(!text.isEmpty()&&(fix==null||fix.isEmpty())&&turn==0){
            if(text.length()>=240)return text;
            JSONObject info=Suggest.parse(text,"");
            if((info.has("holder")||info.has("number"))&&
               (info.has("date")||info.has("expires")||info.has("issuer")))return text;
        }
        String scanned;
        try{scanned=recognizePixels(context,f,turn,page,fix);}
        catch(Exception|LinkageError|OutOfMemoryError e){
            if(!text.isEmpty())return text;
            throw e;
        }
        if(text.isEmpty())return scanned;
        // Prefer exact embedded lines, append only new lines read in pixels.
        StringBuilder result=new StringBuilder(text);
        String compact=text.replaceAll("\\s+","");
        for(String line:scanned.split("\n")){
            String key=line.replaceAll("\\s+","");
            if(!key.isEmpty()&&!compact.contains(key))result.append('\n').append(line);
        }
        return result.toString();
    }
    private static String recognizePixels(Context context,File f,int turn,int page,String fix)throws Exception{
        if(engine==null)engine=new ReaderEngine(name->{
            try(InputStream input=context.getAssets().open(name)){
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                Book.transfer(input,bytes,20000000,null);
                return bytes.toByteArray();
            }
        });
        Bitmap bmp=oriented(f,page,turn,1650,fix);
        int w=bmp.getWidth(),h=bmp.getHeight();
        int[] pixels;
        try{pixels=new int[w*h];bmp.getPixels(pixels,0,w,0,0,w,h);}
        finally{bmp.recycle();}
        return engine.scan(pixels,w,h);
    }

    private static Bitmap contents(JSONObject input,int page)throws Exception{
        Bitmap bmp=Bitmap.createBitmap(1240,1754,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);c.drawColor(Color.WHITE);
        Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);ink.setColor(Color.rgb(126,35,55));ink.setTextSize(62);ink.setFakeBoldText(true);
        c.drawText("材料目录",94,156,ink);
        ink.setFakeBoldText(false);ink.setTextSize(29);
        c.drawText("序号",94,251,ink);c.drawText("档案名称",216,251,ink);c.drawText("起始页",1045,251,ink);
        ink.setStrokeWidth(3);c.drawLine(94,276,1147,276,ink);
        JSONArray lines=input.getJSONArray("lines");
        for(int i=0;i<16&&page*16+i<lines.length();i++){
            int j=page*16+i;JSONObject line=lines.getJSONObject(j);
            int y=340+85*i;ink.setTextSize(33);ink.setColor(Color.rgb(55,44,41));
            c.drawText(String.valueOf(j+1),94,y,ink);
            String title=line.getString("title");
            int chars=ink.breakText(title,true,770,null);
            if(chars<title.length())title=title.substring(0,chars)+"…";
            c.drawText(title,216,y,ink);c.drawText(String.valueOf(line.getInt("first")),1070,y,ink);
            ink.setColor(Color.rgb(231,224,220));ink.setStrokeWidth(1);c.drawLine(94,y+27,1147,y+27,ink);
        }
        return bmp;
    }
    static Word.Picture picture(Book book,JSONObject x,int page,JSONObject opts,int budget)throws Exception{
        String id=x.getString("id");
        if(page<0||page>=x.optInt("pages",1))throw new IOException("无法读取这一页");
        if(id.equals("toc"))return flatten(contents(x,page),id,page,opts,budget);
        return book.withOriginal(id,f->flatten(oriented(f,page,x.optInt("turn"),1920,x.optString("fix")),id,page,opts,budget));
    }
    private static Word.Picture flatten(Bitmap original,String id,int page,JSONObject opts,int budget)throws Exception{
            Bitmap img=original;
            try{
                if(!img.isMutable()){img=original.copy(Bitmap.Config.ARGB_8888,true);original.recycle();}
                int w=img.getWidth(),h=img.getHeight();
                Canvas c=new Canvas(img);Paint ink=new Paint();
                ink.setColor(Color.rgb(23,23,23));
                for(int[] m:Packet.boxes(opts,id,page,w,h))c.drawRect(m[0],m[1],m[2],m[3],ink);
                String mark=opts.optString("watermark").trim();
                if(mark.length()>40)throw new IOException("水印最多 40 字");
                if(!mark.isEmpty()){
                    ink.setColor(Color.argb(95,129,32,53));ink.setAntiAlias(true);ink.setTextAlign(Paint.Align.CENTER);
                    ink.setTextSize(Math.max(10f,Math.min(w,h)*.051f));
                    ink.setTextSize(ink.getTextSize()*Math.min(1f,w*.76f/Math.max(1f,ink.measureText(mark))));
                    for(float y:new float[]{.23f,.5f,.77f}){
                        c.save();c.rotate(-19,w*.5f,h*y);
                        c.drawText(mark,w*.5f,h*y,ink);c.restore();
                    }
                }
                for(int step=0;step<7;step++){
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    if(!img.compress(Bitmap.CompressFormat.JPEG,new int[]{93,85,76,72,68,62,54}[step],out))throw new IOException("图片编码失败");
                    if(budget<=0||out.size()<=budget)return new Word.Picture(out.toByteArray(),img.getWidth(),img.getHeight());
                    int edge=Math.max(img.getWidth(),img.getHeight());
                    if(step>=1&&edge>560){
                        double factor=Math.max(560d/edge,Math.max(.56,Math.min(.87,Math.sqrt(budget/(double)out.size()))));
                        Bitmap small=Bitmap.createScaledBitmap(img,Math.max(1,(int)(img.getWidth()*factor)),Math.max(1,(int)(img.getHeight()*factor)),true);
                        if(small!=img){img.recycle();img=small;}
                    }
                }
                throw new IOException("压缩后仍超出单页预算，请调大上限或分批导出");
            }finally{img.recycle();}
    }
    // Keep ImageDecoder and its method signatures out of the class loaded on Android 8.
    @android.annotation.TargetApi(28)
    private static final class Api28 {
        static Bitmap file(File f,int edge)throws IOException {
            return decode(ImageDecoder.createSource(f),edge);
        }
        static Bitmap uri(android.content.ContentResolver resolver,android.net.Uri uri,int edge)throws IOException {
            return decode(ImageDecoder.createSource(resolver,uri),edge);
        }
        private static Bitmap decode(ImageDecoder.Source source,int edge)throws IOException{
            return ImageDecoder.decodeBitmap(source, new ImageDecoder.OnHeaderDecodedListener(){
                @Override public void onHeaderDecoded(ImageDecoder d, ImageDecoder.ImageInfo info, ImageDecoder.Source src) {
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    double scale=Math.min(1,edge/(double)Math.max(w,h));
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    d.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
                }
            });
        }
    }
    private static Bitmap legacy(File f,int edge) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(),o);
        o.inJustDecodeBounds = false;
        o.inSampleSize = 1;
        int bound = Math.max(o.outWidth,o.outHeight);
        while (bound/o.inSampleSize > edge*1.35) o.inSampleSize*=2;
        Bitmap b = BitmapFactory.decodeFile(f.getPath(),o);
        if (b == null) return null;
        int ori = 1;
        try(InputStream input=new FileInputStream(f)){
            ori=legacyOrientation(input);
        }catch(IOException|RuntimeException ignored){}
        return withOrientation(b,ori);
    }
    // On Android 8 the framework can silently ignore all EXIF data if its
    // initial probe runs into EOF on a small JPEG. Give only the metadata
    // reader a full probe buffer. Pixel decoding and original bytes stay intact.
    private static int legacyOrientation(InputStream input)throws IOException{
        byte[] prefix=new byte[8192];
        BufferedInputStream stream=new BufferedInputStream(input,prefix.length);
        stream.mark(prefix.length);
        int size=0;
        while(size<prefix.length){
            int n=stream.read(prefix,size,prefix.length-size);
            if(n<=0)break;
            size+=n;
        }
        InputStream metadata;
        if(size>=2&&size<prefix.length&&(prefix[0]&255)==255&&(prefix[1]&255)==216){
            metadata=new ByteArrayInputStream(prefix);
        }else{
            stream.reset();metadata=stream;
        }
        return new ExifInterface(metadata).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
    }
    static Bitmap albumBitmap(android.content.ContentResolver resolver,android.net.Uri uri,int edge)throws IOException{
        if(Build.VERSION.SDK_INT>=28)return Api28.uri(resolver,uri,edge);
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(uri)){BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth<=0||o.outHeight<=0)throw new IOException();
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>edge*1.35)o.inSampleSize*=2;
        int ori=1;
        try(InputStream in=resolver.openInputStream(uri)){
            if(in!=null)ori=legacyOrientation(in);
        }catch(IOException|RuntimeException ignored){}
        try(InputStream in=resolver.openInputStream(uri)){
            Bitmap b=BitmapFactory.decodeStream(in,null,o);
            if(b==null)throw new IOException();
            return withOrientation(b,ori);
        }
    }
    private static Bitmap withOrientation(Bitmap b,int ori){
        Matrix m=new Matrix();
        switch(ori) {
            case 2: m.setScale(-1,1); break;
            case 3: m.setRotate(180); break;
            case 4: m.setScale(1,-1); break;
            case 5: m.setRotate(90); m.postScale(-1,1); break;
            case 6: m.setRotate(90); break;
            case 7: m.setRotate(270); m.postScale(-1,1); break;
            case 8: m.setRotate(270); break;
        }
        if (m.isIdentity()) return b;
        Bitmap rotated = Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
        if (rotated != b) b.recycle();
        return rotated;
    }
}
