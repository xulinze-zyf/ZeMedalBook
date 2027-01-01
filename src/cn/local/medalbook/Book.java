package cn.local.medalbook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.SecretKey;
import org.json.*;

// All writes come through one executor. The catalog is committed last.
final class Book {
    interface Preview {void make(File original,File thumbnail,JSONObject info)throws Exception;}
    interface WithFile<T> {T use(File file)throws Exception;}
    static final long FILE_LIMIT=80L*1024*1024;
    static final int PAGE_LIMIT=100000;
    static final int RAW_LIMIT=16000;
    private static final int INDEX_LIMIT=24*1024*1024;
    // A local catalog also stores trash timestamps. Charge only their exact
    // serialized size to this allowance. Archives still have a 24 MiB ceiling.
    private static final int LOCAL_LIMIT=INDEX_LIMIT+6*1024*1024;
    private static final String FULL_INDEX="档案目录容量不足，请缩短本次内容或在核实备份后精简档案";
    private static final String FORMAT="MedalBook/4";
    private JSONArray packs=new JSONArray();
    private JSONObject checkpoint=new JSONObject();
    private File marker;
    private Recovery recovery;
    private final File root,index,mirror,temp;
    private boolean mirrorUnavailable;
    boolean recoveredCatalog,correctedBack;

    static final class CatalogUnavailable extends IOException {
        CatalogUnavailable(){super("档案目录无法读取。为保留原件，已停止清理。请勿卸载或清除数据，保留原备份。");}
    }
    static boolean hasEncryptedData(File root)throws IOException{
        if(!root.exists())return false;
        String[] names=root.list();
        if(names==null)throw new IOException("无法检查档案目录");
        for(String name:names)if(name.equals("catalog.hc")||name.equals("catalog-copy.hc")||name.equals("checkpoint.hc")
                ||name.matches("[a-f0-9]{32}[.](src|ico)"))return true;
        return false;
    }
    private final Preview preview;
    private final SecretKey key;
    private LinkedHashMap<String,JSONObject> rows=new LinkedHashMap<>();
    private JSONObject pending;
    boolean upgraded;
    private final Set<String> damaged=new HashSet<>();
    int repaired;

    Book(File dir,File tmp,Preview preview,SecretKey key)throws Exception{
        root=dir;temp=tmp;this.preview=preview;this.key=key;
        if(!root.isDirectory()&&!root.mkdirs())throw new IOException();
        if(!temp.isDirectory()&&!temp.mkdirs())throw new IOException();
        index=new File(root,"catalog.hc");
        mirror=new File(root,"catalog-copy.hc");
        marker=new File(root,"checkpoint.hc");
        if(marker.exists())try(InputStream in=Seal.read(marker,key)){
            ByteArrayOutputStream b=new ByteArrayOutputStream();transfer(in,b,INDEX_LIMIT,null);
            checkpoint=new JSONObject(b.toString("UTF-8"));
        }catch(Exception ignored){checkpoint=new JSONObject();}
        File old=new File(root,"album.json");
        if(index.exists()||mirror.exists()){
            openCatalog();
            if(correctedBack)commit(rows);
        }else if(old.exists()){
            try(InputStream in=new FileInputStream(old)){load(in,true);}
            for(JSONObject a:rows.values()){
                String id=a.getString("id");
                File f=new File(dir,id+".bin");
                if(!hash(f).equals(a.getString("sha256")))throw new IOException("旧版原件校验失败，已停止升级");
                store(f,a);
                try(InputStream in=source(id)){
                    MessageDigest md=MessageDigest.getInstance("SHA-256");
                    transfer(in,sink(),FILE_LIMIT,md);
                    if(!digest(md).equals(a.getString("sha256")))throw new IOException("升级校验失败");
                }
            }
            commit(rows);
            upgraded=true;
        }else{
            if(hasEncryptedData(root))throw new CatalogUnavailable();
            // Establish an empty catalog before the first import can be interrupted.
            commit(rows);
        }
        Set<String> valid=new HashSet<>();
        for(JSONObject r:rows.values())for(JSONObject f:parts(r)){
            String id=f.getString("id");
            // Keep unrelated records accessible even if one asset is lost.
            if(!original(id).isFile())damaged.add(id);
            else if(!thumb(id).isFile())try{recreateCover(f);}catch(Exception|OutOfMemoryError ex){damaged.add(id);}
            valid.add(id);
        }
        File[] local=root.listFiles();
        if(local!=null)for(File f:local){
            String n=f.getName();
            if(index.exists()&&(n.matches("[a-f0-9]{32}[.](bin|jpg)")||n.equals("album.json")||n.equals("album.next")))f.delete();
            if(n.matches("[a-f0-9]{32}[.](src|ico)")&&!valid.contains(n.substring(0,32)))f.delete();
            if(n.startsWith("seal-")&&n.endsWith(".part"))f.delete();
        }
    }
    private void openCatalog()throws Exception{
        try(InputStream in=Seal.read(index,key)){load(in,false);}
        catch(Exception unavailable){
            rows.clear();packs=new JSONArray();
            try(InputStream in=Seal.read(mirror,key)){load(in,false);}
            catch(Exception noCopy){throw new CatalogUnavailable();}
            // Only repair after the encrypted copy passed authentication and parsing.
            try(InputStream in=Seal.read(mirror,key)){Seal.write(index,key,in,LOCAL_LIMIT);}
            recoveredCatalog=true;
            return;
        }
        // Includes the first successful open after upgrading from earlier versions.
        try{
            if(mirror.isFile()&&MessageDigest.isEqual(catalogHash(index),catalogHash(mirror)))return;
        }catch(Exception badCopy){/* refresh from the verified primary */}
        if(mirror.exists()&&!mirror.delete()){mirrorUnavailable=true;return;}
        try(InputStream in=Seal.read(index,key)){Seal.write(mirror,key,in,LOCAL_LIMIT);}
        catch(Exception|OutOfMemoryError failed){mirrorUnavailable=true;}
    }
    private byte[] catalogHash(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=Seal.read(f,key)){transfer(in,sink(),LOCAL_LIMIT,md);}
        return md.digest();
    }
    private void load(InputStream in,boolean legacy)throws Exception{
        Catalog c=parse(in,legacy,true);
        correctedBack=c.correctedBack;
        for(JSONObject r:c.data)rows.put(r.getString("id"),r);
        packs=c.packs;
    }
    static String id(){return UUID.randomUUID().toString().replace("-","");}
    private static String check(String s){
        if(!s.matches("[a-f0-9]{32}"))throw new IllegalArgumentException("无效编号");
        return s;
    }
    File original(String id){return new File(root,check(id)+".src");}
    File thumb(String id){return new File(root,check(id)+".ico");}
    InputStream source(String id)throws Exception{return Seal.read(original(id),key);}
    byte[] cover(String id)throws Exception{
        try(InputStream in=Seal.read(thumb(id),key)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            transfer(in,out,4*1024*1024,null);return out.toByteArray();
        }
    }
    <T>T withOriginal(String id,WithFile<T> fn)throws Exception{
        File f=File.createTempFile("read-", ".tmp",temp);
        try{
            try(InputStream in=source(id);OutputStream out=new FileOutputStream(f)){transfer(in,out,FILE_LIMIT,null);}
            return fn.use(f);
        }finally{f.delete();}
    }
    private static List<JSONObject> parts(JSONObject a)throws Exception{
        List<JSONObject> parts=new ArrayList<>();if(!a.optBoolean("textOnly"))parts.add(a);
        if(a.has("back"))parts.add(a.getJSONObject("back"));
        JSONArray more=a.optJSONArray("extras");
        if(more!=null)for(int i=0;i<more.length();i++)parts.add(more.getJSONObject(i));
        return parts;
    }
    JSONObject get(String id)throws Exception{
        JSONObject r=rows.get(check(id));if(r==null)throw new IOException("找不到这份档案");return r;
    }
    JSONArray list(){return new JSONArray(rows.values());}
    JSONArray light()throws Exception{return light(null);}
    JSONObject lightItem(String id)throws Exception{return light(check(id)).getJSONObject(0);}
    private JSONArray light(String only)throws Exception{
        JSONArray out=new JSONArray();
        Map<String,Integer> fingerprints=new HashMap<>();
        for(JSONObject r:rows.values()){
            JSONObject visible=effective(r);
            String hash=visible.optString("sha256");
            if(!hash.isEmpty()&&!fingerprints.containsKey(hash))fingerprints.put(hash,fingerprints.size()+1);
            if(only!=null&&!only.equals(r.getString("id")))continue;
            JSONObject x=new JSONObject(r.toString());
            x.put("hasRaw",!visibleRaw(r).isEmpty());
            if(!reviewText(r).isEmpty())x.put("hasReviewText",true);
            x.remove("raw");
            if(visible!=r){
                x.put("displayId",visible.getString("id")).put("versionLabel",visible.optString("versionLabel"));
                for(String k:new String[]{"pages","ext","bytes","quality"})if(visible.has(k))x.put(k,visible.get(k));else x.remove(k);
            }
            if(!hash.isEmpty())x.put("sameFile",fingerprints.get(hash));
            for(JSONObject part:parts(x)){
                part.remove("sha256");part.remove("finger");
                if(damaged.contains(part.getString("id")))x.put("damaged",true);
            }
            out.put(x);
            if(only!=null)break;
        }
        return out;
    }
    private static String text(JSONObject obj,String name,int max)throws Exception{
        String s=obj.optString(name,"").trim();
        if(s.length()>max)throw new IOException("填写的文字太长了");
        return s;
    }
    static String limitedText(String value,int max){
        if(value.length()<=max)return value;
        if(max>0&&Character.isHighSurrogate(value.charAt(max-1)))max--;
        return value.substring(0,max);
    }
    private static int pageCount(JSONObject file,boolean existing)throws Exception{
        int n=file.optInt("pages",1);
        if(n<1)throw new IOException("页数不正确");
        if(n>PAGE_LIMIT){
            // Earlier builds accepted these PDFs but then rejected both catalogs.
            // Retain every byte and limit only the preview of existing files.
            if(!existing||!"pdf".equals(file.optString("ext")))throw new IOException("单份 PDF 最多支持 10 万页，请拆分后导入");
            file.put("quality","超长 PDF 仅预览前 10 万页，请导出完整原件查看其余页面");
            return PAGE_LIMIT;
        }
        return n;
    }
    private static String date(String s)throws Exception{
        if(s.isEmpty())return "";
        try{
            if(s.length()==4)Year.parse(s);else if(s.length()==7)YearMonth.parse(s);else LocalDate.parse(s);
            if(!s.matches("[0-9]{4}(-[0-9]{2}(-[0-9]{2})?)?"))throw new IllegalArgumentException();
        }catch(Exception e){throw new IOException("请检查日期，支持年、年月或完整日期");}
        return s;
    }
    static final String[] FIELDS={"holder","number","level","prize","project","stage","location","schoolYear","gradeYear","term","mentor","team","role","period","major","hours","score","grade","title","issuer","category","subtype","name","date","expires"};
    static JSONObject edit(JSONObject base,JSONObject fields)throws Exception{
        JSONObject r=new JSONObject(base.toString());
        String kind=fields.optString("kind",base.optString("kind","award"));
        if(!kind.matches("award|school|career|course|id|other"))throw new IOException("请选择档案类型");
        if(fields.optBoolean("privateImport"))r.put("privateImport",true);
        if((r.has("back")||r.optBoolean("textOnly")||r.optBoolean("privateImport"))&&!kind.equals("id"))throw new IOException("请保留在个人证件中");
        if(kind.equals("id")&&!r.optString("activeFile").isEmpty())throw new IOException("请先切换到初始原件");
        r.put("kind",kind);
        for(String name:FIELDS){
            if(fields.has(name)||!r.has(name))r.put(name,text(fields,name,name.equals("category")?32:120));
        }
        if(r.getString("name").isEmpty())throw new IOException("请填写名称");
        String issued=date(r.getString("date")),expires=date(r.getString("expires"));
        if(!expires.isEmpty()&&expires.length()!=10)throw new IOException("请填写完整的到期日");
        if(!expires.isEmpty()&&issued.compareTo(expires)>0)throw new IOException("到期日不能早于签发日期");
        int days=fields.optInt("remind",r.optInt("remind",0));
        r.put("remind",!expires.isEmpty()&&(days==30||days==60||days==90)?days:0);
        for(String k:new String[]{"star","review","archived","indefinite"})r.put(k,fields.optBoolean(k,r.optBoolean(k)));
        if(!expires.isEmpty())r.put("indefinite",false);
        if(fields.has("story")||!r.has("story"))r.put("story",text(fields,"story",2000));
        if(fields.has("note")||!r.has("note"))r.put("note",text(fields,"note",2000));
        r.put("turn",Math.floorMod(fields.optInt("turn",r.optInt("turn")),4));
        String fix=fields.optString("fix",r.optString("fix",""));
        if(!fix.isEmpty()&&!fix.matches("(?:[0-9]{1,4},){8}[01]"))throw new IOException("请重新调整裁剪框");
        r.put("fix",fix);
        if(kind.equals("id"))r.remove("raw");
        return r;
    }
    private static JSONObject meta(JSONObject a,Set<String> ids)throws Exception{
        if(a.optBoolean("textOnly")){
            String id=check(a.getString("id"));
            if(!ids.add(id))throw new IOException("档案编号重复");
            return new JSONObject().put("id",id).put("textOnly",true).put("created",a.optLong("created"));
        }
        String id=check(a.getString("id")),ext=a.getString("ext"),hash=a.getString("sha256");
        long size=a.getLong("bytes");
        if(!ids.add(id)||!ext.matches("jpg|png|webp|heic|heif|avif|gif|bmp|pdf")
           ||!hash.matches("[a-f0-9]{64}")||size<1||size>FILE_LIMIT)throw new IOException("目录数据有误");
        JSONObject out=new JSONObject();
        int pages=pageCount(a,true);
        for(String k:new String[]{"finger","quality","label"})if(a.has(k))out.put(k,text(a,k,150));
        if(a.optBoolean("revision"))out.put("revision",true);
        return out.put("id",id).put("ext",ext).put("sha256",hash)
                .put("pages",pages).put("bytes",size).put("created",a.optLong("created",0))
                .put("turn",Math.floorMod(a.optInt("turn"),4));
    }
    private static final class Catalog {
        String format; boolean correctedBack; List<JSONObject> data; JSONArray packs=new JSONArray(); JSONObject preferences=new JSONObject();
    }
    // A back promoted from version attachments may occur twice in a 4.0.2
    // local catalog. Only deduplicate two references to the exact same file.
    private static boolean sameBack(JSONObject back,JSONObject extra)throws Exception{
        if(back==null||!back.getString("id").equals(extra.getString("id")))return false;
        if(extra.optBoolean("textOnly")||!back.getString("sha256").equals(extra.getString("sha256"))
                ||back.getLong("bytes")!=extra.getLong("bytes")||!back.getString("ext").equals(extra.getString("ext")))
            throw new IOException("证件背面与附件的文件信息冲突");
        return true;
    }
    private static Catalog parse(InputStream in,boolean legacy,boolean local)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        transfer(in,bytes,local&&!legacy?LOCAL_LIMIT:INDEX_LIMIT,null);
        JSONObject b=new JSONObject(bytes.toString("UTF-8"));
        Catalog cat=new Catalog();cat.format=b.optString("format");
        if(legacy?!cat.format.equals("MedalBook/1"):!cat.format.equals(FORMAT)&&!cat.format.equals("MedalBook/3")&&!cat.format.equals("MedalBook/2"))throw new IOException("备份版本不匹配");
        if(!local&&!legacy&&FORMAT.equals(cat.format))cat.preferences=portable(b.optJSONObject("preferences"));
        JSONArray arr=b.getJSONArray("items");List<JSONObject> result=new ArrayList<>();Set<String> ids=new HashSet<>();
        for(int i=0;i<arr.length();i++){
            JSONObject a=arr.getJSONObject(i),m=meta(a,ids);
            if(!legacy&&a.has("back"))m.put("back",fileMeta(a.getJSONObject("back"),ids));
            if(!legacy&&a.has("extras")){
                JSONArray more=a.getJSONArray("extras"),out=new JSONArray();
                for(int j=0;j<more.length();j++){
                    JSONObject extra=more.getJSONObject(j);
                    if(local&&sameBack(m.optJSONObject("back"),extra)){
                        cat.correctedBack=true;continue;
                    }
                    out.put(fileMeta(extra,ids));
                }
                if(out.length()>0)m.put("extras",out);
            }
            if(m.optBoolean("textOnly")&&(legacy||a.has("back")||a.has("extras")))throw new IOException("无原件档案数据有误");
            if(!legacy&&a.optBoolean("similar"))m.put("similar",true);
            if(!legacy&&a.has("writing"))m.put("writing",draftFields(a.getJSONObject("writing")));
            if(!legacy){
                if(a.has("raw"))m.put("raw",limitedText(a.optString("raw").trim(),RAW_LIMIT));
                m.put("scanned",a.optLong("scanned")).put("trashed",a.optLong("trashed"));
            }
            if(!legacy){
                if(a.optBoolean("pinned"))m.put("pinned",true);
                if(a.optBoolean("checkedVersion"))m.put("checkedVersion",true);
                if(!a.optString("activeFile").isEmpty())m.put("activeFile",check(a.getString("activeFile")));
                if(a.has("history"))m.put("history",cleanHistory(m,a.getJSONObject("history")));
                JSONObject shown=effective(m);
                int page=a.optInt("scanPage",-1);
                if(page>=0&&page<shown.optInt("pages",1))m.put("scanPage",page);
            }
            result.add(edit(m,a));
        }
        cat.data=result;
        if(!legacy&&b.has("packs")){
            JSONArray src=b.getJSONArray("packs");Set<String> seen=new HashSet<>();
            for(int j=0;j<src.length();j++){
                JSONObject x=src.getJSONObject(j);
                String id=check(x.getString("id"));if(!seen.add(id))throw new IOException("材料包重复");
                cat.packs.put(bundle(id,text(x,"name",40),x.getJSONArray("ids")));
            }
        }
        return cat;
    }
    private static JSONObject fileMeta(JSONObject a,Set<String> ids)throws Exception{
        if(a.optBoolean("textOnly"))throw new IOException("附件格式错误");
        return meta(a,ids);
    }
    private static final Set<String> OPTIONAL_TEXT=new HashSet<>(Arrays.asList(FIELDS));
    // Only omit defaults that parse/edit reconstruct identically. No user
    // text or image data is truncated to make an oversized catalog fit.
    private static JSONObject storedRow(JSONObject row)throws Exception{
        JSONObject out=new JSONObject();
        for(Iterator<?> it=row.keys();it.hasNext();){
            String k=(String)it.next();
            Object value=row.get(k);
            if("".equals(value)&&(OPTIONAL_TEXT.contains(k)||k.equals("note")||k.equals("story")||k.equals("fix")))continue;
            if((k.equals("trashed")||k.equals("scanned"))&&row.optLong(k)==0)continue;
            out.put(k,value);
        }
        return out;
    }
    private static void appendIndex(ByteArrayOutputStream out,String s,int limit)throws IOException{
        byte[] part=s.getBytes(StandardCharsets.UTF_8);
        if(part.length>limit-out.size())throw new IOException(FULL_INDEX);
        out.write(part);
    }
    private byte[] encode(Map<String,JSONObject> data)throws Exception{
        return encode(data,null);
    }
    private byte[] encode(Map<String,JSONObject> data,JSONObject preferences)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream(4096);
        int limit=INDEX_LIMIT;
        appendIndex(out,"{\"format\":"+JSONObject.quote(FORMAT)+",\"items\":[",limit);
        boolean first=true;
        for(JSONObject row:data.values()){
            if(!first)out.write(',');
            first=false;
            long trashed=row.optLong("trashed");
            if(trashed!=0)limit=Math.min(LOCAL_LIMIT,limit+(",\"trashed\":"+trashed).length());
            appendIndex(out,storedRow(row).toString(),limit);
        }
        String settings=preferences==null||preferences.length()==0?"":",\"preferences\":"+preferences;
        appendIndex(out,"],\"packs\":"+packs.toString()+settings+"}",limit);
        return out.toByteArray();
    }
    private void commit(LinkedHashMap<String,JSONObject> next)throws Exception{
        byte[] b=encode(next);
        // In-flight OCR may replace an unrelated row while undo is offered.
        boolean changed=false;
        if(undoTags!=null)for(String id:undoTags.keySet()){
            if(rows.get(id)!=next.get(id)){changed=true;break;}
        }
        // Invalidate before committing, so a stale copy cannot resurrect deletions.
        if(mirror.exists()&&!mirror.delete())throw new IOException("无法更新本机目录副本");
        mirrorUnavailable=true;
        Seal.write(index,key,new ByteArrayInputStream(b),LOCAL_LIMIT);
        rows=next;
        if(changed)undoTags=null;
        // Once the primary commits, callers must keep the source files even when
        // the secondary copy cannot be made on a nearly full volume.
        try{
            Seal.write(mirror,key,new ByteArrayInputStream(b),LOCAL_LIMIT);
            mirrorUnavailable=false;
        }catch(Exception|OutOfMemoryError failed){mirrorUnavailable=true;}
    }
    static long transfer(InputStream in,OutputStream out,long limit,MessageDigest hash)throws IOException{
        return transfer(in,out,limit,hash,SILENT,"");
    }
    private static long transfer(InputStream in,OutputStream out,long limit,MessageDigest hash,Progress progress,String label)throws IOException{
        if(progress!=SILENT)progress.report(label,0,limit);
        if(in==null||out==null)throw new IOException("无法打开文件");
        byte[] buf=new byte[65536];long total=0;int n;
        while((n=in.read(buf))!=-1){
            total+=n;
            if(total>limit)throw new IOException("单个文件不能超过 80 MB，或备份数据有误");
            if(hash!=null)hash.update(buf,0,n);
            out.write(buf,0,n);
            if(progress!=SILENT)progress.report(label,total,limit);
        }
        return total;
    }
    private static OutputStream sink(){
        return new OutputStream(){public void write(int b){} public void write(byte[] b,int off,int len){}};
    }
    private static String digest(MessageDigest md){
        StringBuilder s=new StringBuilder();for(byte b:md.digest())s.append(Integer.toHexString(256+(b&255)).substring(1));return s.toString();
    }
    private static String hash(File src)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(src)){transfer(in,sink(),FILE_LIMIT,md);}return digest(md);
    }
    private void clearFiles(String id){original(id).delete();thumb(id).delete();damaged.remove(id);}
    void discard()throws Exception{
        if(pending!=null)clearFiles(pending.getString("id"));pending=null;
    }
    private void store(File f,JSONObject data)throws Exception{
        String id=data.getString("id");
        boolean existing=data.has("ext");
        File th=File.createTempFile("new-",".tmp",temp);
        try{
            // A different decoder may produce longer quality hints or a new
            // perceptual fingerprint. During restore, keep the archived hints
            // and verify only facts about the decoded original.
            JSONObject inspected=existing?new JSONObject():data;
            preview.make(f,th,inspected);
            if(th.length()==0)throw new IOException("无法创建预览");
            if(existing)data.put("ext",inspected.getString("ext")).put("pages",inspected.optInt("pages",1));
            data.put("pages",pageCount(data,existing)).put("turn",data.optInt("turn"));
            try(InputStream in=new FileInputStream(f)){Seal.write(original(id),key,in,FILE_LIMIT);}
            try(InputStream in=new FileInputStream(th)){Seal.write(thumb(id),key,in,4*1024*1024);}
        }finally{th.delete();}
    }
    String duplicate(JSONObject data)throws Exception{
        if(!data.has("sha256"))return "";
        for(JSONObject r:rows.values())if(r.optLong("trashed")==0)for(JSONObject side:parts(r)){
            if(!side.optString("sha256").equals(data.getString("sha256")))continue;
            // Only discard an incoming file if there is a readable, matching original.
            if(sourceOK(side))return r.getString("id");
            damaged.add(side.getString("id"));
        }
        return "";
    }
    boolean similar(JSONObject d){
        String a=d.optString("finger");
        if(a.length()!=64)return false;
        for(JSONObject r:rows.values()){
            String b=r.optString("finger");
            if(b.length()!=64||r.optLong("trashed")!=0||r.optString("id").equals(d.optString("id")))continue;
            int n=0;for(int i=0;i<64;i++)if(a.charAt(i)!=b.charAt(i))n++;
            if(n<6)return true;
        }
        return false;
    }
    JSONObject stage(InputStream in)throws Exception{
        discard();
        String id=id();File f=File.createTempFile("new-",".tmp",temp);
        try{
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            try(FileOutputStream out=new FileOutputStream(f)){
                if(transfer(in,out,FILE_LIMIT,md)<1)throw new IOException("文件是空的");
            }
            JSONObject data=new JSONObject().put("id",id).put("created",System.currentTimeMillis())
                .put("bytes",f.length()).put("sha256",digest(md));
            store(f,data);
            pending=data;
            return new JSONObject(data.toString());
        }finally{
            f.delete();if(pending==null)clearFiles(id);
        }
    }
    private void put(JSONObject r)throws Exception{
        LinkedHashMap<String,JSONObject> next=new LinkedHashMap<>(rows);
        next.put(r.getString("id"),r);commit(next);
    }
    void save(JSONObject fields)throws Exception{
        String id=fields.getString("id");
        boolean fresh=pending!=null&&id.equals(pending.optString("id"));
        JSONObject saved=edit(fresh?pending:get(id),fields);
        saved.remove("writing");
        if(saved.optBoolean("review")&&fields.optBoolean("similar"))saved.put("similar",true);else saved.remove("similar");
        put(saved);if(fresh)pending=null;
    }
    // New imports enter the encrypted review queue before OCR starts.
    void pin(JSONObject fields)throws Exception{
        JSONObject copy=new JSONObject(fields.toString()).put("review",true);
        if(copy.optString("name").isEmpty())copy.put("name","待整理 "+LocalDate.now());
        save(copy);
    }
    JSONObject register()throws Exception{
        JSONObject r=edit(new JSONObject().put("id",id()).put("textOnly",true).put("created",System.currentTimeMillis()),
                new JSONObject().put("name","个人证件").put("kind","id").put("review",true));
        put(r);return r;
    }
    private static JSONObject draftFields(JSONObject data)throws Exception{
        JSONObject out=new JSONObject();
        for(String key:FIELDS)out.put(key,text(data,key,key.equals("category")?32:120));
        String kind=data.optString("kind");
        if(!kind.matches("award|school|career|course|id|other"))throw new IOException("草稿类型无效");
        String fix=text(data,"fix",50);
        if(!fix.isEmpty()&&!fix.matches("(?:[0-9]{1,4},){8}[01]"))throw new IOException("裁剪信息无效");
        return out.put("story",text(data,"story",2000)).put("kind",kind).put("turn",Math.floorMod(data.optInt("turn"),4)).put("fix",fix)
          .put("star",data.optBoolean("star")).put("note",text(data,"note",2000)).put("indefinite",data.optBoolean("indefinite")).put("remind",data.optInt("remind"));
    }
    void draft(JSONObject data)throws Exception{
        String id=data.getString("id");
        JSONObject r=new JSONObject(get(id).toString());
        if(r.optLong("trashed")!=0)throw new IOException("请先从回收站恢复档案");
        JSONObject draft=draftFields(data);
        if((r.optBoolean("privateImport")||r.optBoolean("textOnly")||r.has("back"))&&!"id".equals(draft.optString("kind")))
            throw new IOException("请保留在个人证件中");
        if(!r.optBoolean("review")&&stable(draft).equals(stable(draftFields(r)))){
            if(r.has("writing")){r.remove("writing");put(r);}
            return;
        }
        if(r.has("writing")&&stable(r.getJSONObject("writing")).equals(stable(draft)))return;
        r.put("writing",draft);put(r);
    }
    void abandon(String id,boolean drop)throws Exception{
        if(!rows.containsKey(id))return;
        JSONObject r=new JSONObject(get(id).toString());
        if(drop&&r.optBoolean("review")){
            LinkedHashMap<String,JSONObject> next=new LinkedHashMap<>(rows);
            next.remove(id);commit(next);
            for(JSONObject f:parts(r))clearFiles(f.getString("id"));
        }else if(r.has("writing")){r.remove("writing");put(r);}
    }
    void addFile(String id,InputStream in,String label,boolean revision)throws Exception{
        JSONObject row=new JSONObject(get(id).toString());
        if(row.optBoolean("textOnly")||row.optBoolean("review")||row.optLong("trashed")!=0)throw new IOException("这份档案无法添加附件");
        if(revision&&privateRow(row))throw new IOException("个人证件只支持普通附件，请调整文件用途");
        if(label.trim().isEmpty()||label.length()>60)throw new IOException("请填写附件名称");
        JSONObject extra=stage(in);
        try{
            for(JSONObject existing:parts(row))if(extra.getString("sha256").equals(existing.getString("sha256")))throw new IOException("该档案已有相同文件");
            extra.put("label",label.trim());if(revision){extra.put("revision",true);row.remove("checkedVersion");}
            JSONArray more=row.optJSONArray("extras");if(more==null)row.put("extras",more=new JSONArray());
            more.put(extra);put(row);pending=null;
        }finally{discard();}
    }
    JSONObject attachment(String id,String file)throws Exception{
        JSONObject row=get(id);
        JSONArray a=row.optJSONArray("extras");
        if(a!=null)for(int j=0;j<a.length();j++)if(a.getJSONObject(j).getString("id").equals(file))return a.getJSONObject(j);
        throw new IOException("附件不存在");
    }
    void removeFile(String id,String file)throws Exception{
        attachment(id,file);
        if(file.equals(get(id).optString("activeFile")))throw new IOException("请先切换当前版本");
        JSONObject row=new JSONObject(get(id).toString());JSONArray a=row.getJSONArray("extras"),kept=new JSONArray();
        for(int j=0;j<a.length();j++)if(!a.getJSONObject(j).getString("id").equals(file))kept.put(a.getJSONObject(j));
        if(kept.length()>0)row.put("extras",kept);else row.remove("extras");
        if(row.has("history"))row.getJSONObject("history").remove(file);
        put(row);clearFiles(file);
    }
    void attach(String id,InputStream in)throws Exception{
        JSONObject row=new JSONObject(get(id).toString());
        if(!row.optString("kind").equals("id")||row.has("back")||row.optBoolean("textOnly"))throw new IOException("这份档案不能再添加背面");
        JSONObject extra=stage(in);
        try{
            if(row.getString("sha256").equals(extra.getString("sha256")))throw new IOException("与正面完全相同，请重新选择背面");
            put(row.put("back",extra));pending=null;
        }finally{discard();}
    }
    void detach(String id)throws Exception{
        JSONObject row=new JSONObject(get(id).toString());
        String side=row.getJSONObject("back").getString("id");row.remove("back");put(row);clearFiles(side);
    }
    void scan(String id,JSONObject suggested,String raw)throws Exception{scan(id,suggested,raw,0);}
    void scan(String id,JSONObject suggested,String raw,int page)throws Exception{
        boolean fresh=pending!=null&&id.equals(pending.optString("id"));
        if(!fresh&&!rows.containsKey(id))return;
        JSONObject item=new JSONObject((fresh?pending:get(id)).toString());
        if(item.optLong("trashed")!=0)return;
        if(page<0||page>=effective(item).optInt("pages",1))throw new IOException("识别页已变化，请重新选择");
        boolean review=item.optBoolean("review");
        if(!fresh&&review&&!item.has("writing")){
            for(String k:FIELDS)if((item.optString(k).isEmpty()||k.equals("name"))&&suggested.has(k))item.put(k,suggested.getString(k));
            if(suggested.optBoolean("indefinite")&&item.optString("expires").isEmpty())item.put("indefinite",true);
            if(suggested.has("kind")&&!item.optString("kind").equals("id"))item.put("kind",suggested.getString("kind"));
        }
        item.put("scanned",System.currentTimeMillis()).put("scanPage",page);
        if(!privateRow(item)&&!"id".equals(suggested.optString("kind")))item.put("raw",limitedText(raw.trim(),RAW_LIMIT));
        else item.remove("raw");
        if(fresh)pending=item;else put(edit(item,item));
    }
    void state(String id,String action)throws Exception{
        JSONObject r=new JSONObject(get(id).toString());
        if(action.equals("trash"))r.put("trashed",System.currentTimeMillis());
        else if(action.equals("undo"))r.put("trashed",0);
        else if(action.equals("archive"))r.put("archived",!r.optBoolean("archived"));
        else if(action.equals("pin")&&r.optString("kind").equals("award")&&!r.optBoolean("review")){if(r.optBoolean("pinned"))r.remove("pinned");else r.put("pinned",true);}
        else if(action.equals("star")){
            r.put("star",!r.optBoolean("star"));
            if(r.has("writing")){
                r.getJSONObject("writing").put("star",r.getBoolean("star"));
                if(!r.optBoolean("review")&&stable(r.get("writing")).equals(stable(draftFields(r))))r.remove("writing");
            }
        }
        else throw new IOException();
        put(r);
    }
    void remove(String id)throws Exception{
        JSONObject row=get(id);
        if(row.optLong("trashed")==0)throw new IOException("请先移入回收站");
        LinkedHashMap<String,JSONObject> next=new LinkedHashMap<>(rows);
        next.remove(id);commit(next);
        for(JSONObject part:parts(row))clearFiles(part.getString("id"));
    }

    // A permanent record id anchors saved bundles and backups. Only the rendered
    // media id changes on version switches. Keep original bytes and file hashes.
    static JSONObject effective(JSONObject r)throws Exception{
        String key=r.optString("activeFile");if(key.isEmpty())return r;
        JSONArray more=r.optJSONArray("extras");
        if(more!=null)for(int i=0;i<more.length();i++){
            JSONObject a=more.getJSONObject(i);
            if(!a.optBoolean("revision")||!key.equals(a.optString("id")))continue;
            JSONObject out=new JSONObject(r.toString());
            for(String k:new String[]{"id","pages","ext","sha256","bytes","quality","finger"})
                if(a.has(k))out.put(k,a.get(k));else out.remove(k);
            return out.put("versionLabel",a.optString("label"));
        }
        throw new IOException("找不到选中的续证文件");
    }
    static JSONObject side(JSONObject row,boolean back)throws Exception{return back?row.getJSONObject("back"):effective(row);}
    private static final String[] DETAILS={"date","expires","number","remind","indefinite","turn","fix"};
    private static JSONObject snapshot(JSONObject x)throws Exception{
        JSONObject fields=new JSONObject();
        for(String k:DETAILS)if(x.has(k))fields.put(k,x.get(k));
        return fields;
    }
    private static JSONObject cleanHistory(JSONObject row,JSONObject source)throws Exception{
        JSONObject out=new JSONObject();
        for(JSONObject part:parts(row)){
            String id=part.getString("id");if(!source.has(id))continue;
            JSONObject f=source.getJSONObject(id);
            JSONObject data=edit(new JSONObject().put("name","版本"),snapshot(f));
            out.put(id,snapshot(data));
        }
        return out;
    }
    void activate(String id,String next,JSONObject changes)throws Exception{
        JSONObject r=new JSONObject(get(id).toString());
        if(r.has("writing"))throw new IOException("请先保存或放弃编辑草稿");
        if(r.optBoolean("review")||r.optLong("trashed")>0||r.optString("kind").equals("id"))throw new IOException("此档案无法切换版本");
        String prev=effective(r).getString("id");
        if(prev.equals(next)){r.put("checkedVersion",true);put(r);return;}
        JSONObject history=r.optJSONObject("history");if(history==null)history=new JSONObject();
        history.put(prev,snapshot(r));
        JSONObject remembered=history.optJSONObject(next);
        JSONObject f=new JSONObject().put("date","").put("expires","").put("number","").put("indefinite",false).put("remind",0).put("turn",0).put("fix","");
        if(remembered!=null)for(String k:DETAILS)if(remembered.has(k))f.put(k,remembered.get(k));
        for(String k:new String[]{"date","expires","number","indefinite","remind"})if(changes.has(k))f.put(k,changes.get(k));
        history.remove(next);r.put("history",history);
        if(id.equals(next))r.remove("activeFile");else r.put("activeFile",check(next));
        effective(r);
        r.remove("raw");r.remove("scanPage");r.put("scanned",0).put("checkedVersion",true);
        put(edit(r,f));
    }
    // The bookmark is device-local and disposable. Never put a title, OCR text or an
    // image in it. Missing/stale bookmarks do not affect the encrypted catalog.
    private File reviewFile(){return new File(root,"review-position.hc");}
    private static final int REVIEW_LIMIT=512*1024;
    JSONObject reviewPosition(){
        if(reviewFile().exists())try(InputStream in=Seal.read(reviewFile(),key)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();transfer(in,out,REVIEW_LIMIT,null);
            return new JSONObject(out.toString("UTF-8"));
        }catch(Exception ignored){}
        return new JSONObject();
    }
    void reviewPosition(JSONObject requested)throws Exception{
        JSONArray ids=requested.optJSONArray("ids");
        if(ids==null||ids.length()==0){if(reviewFile().exists()&&!reviewFile().delete())throw new IOException("无法清除校对位置");return;}
        JSONArray saved=new JSONArray(),skipped=new JSONArray();
        Set<String> seen=new HashSet<>();
        for(int i=0;i<ids.length();i++){
            String id=check(ids.getString(i));
            if(rows.containsKey(id)&&seen.add(id))saved.put(id);
        }
        JSONArray later=requested.optJSONArray("later");
        if(later!=null)for(int i=0;i<later.length();i++)if(seen.contains(later.optString(i)))skipped.put(later.optString(i));
        String at=requested.optString("at");
        JSONObject bookmark=new JSONObject().put("ids",saved).put("later",skipped).put("at",seen.contains(at)?at:"");
        byte[] data=bookmark.toString().getBytes(StandardCharsets.UTF_8);
        if(data.length>REVIEW_LIMIT)throw new IOException("校对记录过长");
        Seal.write(reviewFile(),key,new ByteArrayInputStream(data),REVIEW_LIMIT);
    }
    private File settingsFile(){return new File(root,"options.hc");}
    JSONObject settings(){
        try{return readSettings();}catch(Exception ignored){return new JSONObject();}
    }
    private JSONObject readSettings()throws Exception{
        if(!settingsFile().exists())return new JSONObject();
        try(InputStream in=Seal.read(settingsFile(),key)){
            ByteArrayOutputStream out=new ByteArrayOutputStream();transfer(in,out,32768,null);
            return new JSONObject(out.toString("UTF-8"));
        }
    }
    void settings(JSONObject data)throws Exception{
        byte[] buf=data.toString().getBytes(StandardCharsets.UTF_8);
        if(buf.length>32768)throw new IOException("设置过长");
        Seal.write(settingsFile(),key,new ByteArrayInputStream(buf),32768);
    }
    // Only appearance, school calendar and the user's watermark travel with HBK.
    // Unknown fields, permissions and device-specific choices stay on this device.
    static JSONObject portable(JSONObject source)throws JSONException{
        JSONObject out=new JSONObject();
        if(source==null)return out;
        String[][] options={{"theme","wine|navy|jade|simple|dark|system"},{"frame","gold|walnut|white"},{"wall","linen|sage|ink"}};
        for(String[] option:options){
            Object value=source.opt(option[0]);
            if(value instanceof String&&((String)value).matches(option[1]))out.put(option[0],value);
        }
        for(String key:new String[]{"hideWall","hidePacks"})if(source.opt(key) instanceof Boolean)out.put(key,source.opt(key));
        Object mark=source.opt("watermark");
        if(mark instanceof String&&((String)mark).length()<=40&&!((String)mark).matches("(?s).*\\p{Cntrl}.*"))out.put("watermark",mark);
        int autumn=validNumber(source,"autumn",1,12),spring=validNumber(source,"spring",1,12);
        if(spring>0&&autumn>spring)out.put("autumn",autumn).put("spring",spring);
        JSONObject starts=source.optJSONObject("starts");
        if(starts!=null){
            JSONObject selected=new JSONObject();
            for(String key:new String[]{"小学","初中","高中","中职","大学","研究生"}){
                int year=validNumber(starts,key,1900,2199);
                if(year!=0)selected.put(key,year);
            }
            if(starts.length()==0||selected.length()>0)out.put("starts",selected);
        }
        return out;
    }
    private static int validNumber(JSONObject obj,String name,int min,int max){
        Object value=obj.opt(name);
        if(!(value instanceof Number))return 0;
        double n=((Number)value).doubleValue();
        return n>=min&&n<=max&&n==(int)n?(int)n:0;
    }
    private JSONObject mergedPreferences(JSONObject incoming)throws Exception{
        JSONObject local=readSettings();
        for(Iterator<?> keys=incoming.keys();keys.hasNext();){
            String key=(String)keys.next();local.put(key,incoming.get(key));
        }
        return local;
    }
    interface Progress{void report(String label,long done,long total);}
    private static final Progress SILENT=(label,done,total)->{};
    private Progress progress=SILENT;
    void progress(Progress callback){progress=callback==null?SILENT:callback;}
    private boolean sourceOK(JSONObject file){
        try{export(file,sink());return true;}catch(Exception e){return false;}
    }
    private boolean coverOK(String id){
        try{return cover(id).length>0;}catch(Exception e){return false;}
    }
    private void makePreview(File src,File dest,JSONObject file)throws Exception{
        JSONObject clone=new JSONObject(file.toString());
        preview.make(src,dest,clone);
        if(!clone.getString("ext").equals(file.getString("ext"))||dest.length()<=0)throw new IOException("缩略图重建失败");
    }
    private void recreateCover(JSONObject file)throws Exception{
        String id=file.getString("id");
        withOriginal(id,f->{
            if(!hash(f).equals(file.getString("sha256")))throw new IOException("原件校验失败");
            File th=File.createTempFile("cover-",".tmp",temp);
            try{
                makePreview(f,th,file);
                try(InputStream in=new FileInputStream(th)){Seal.write(thumb(id),key,in,4*1024*1024);}
            }finally{th.delete();}
            return null;
        });
    }
    JSONObject audit()throws Exception{return audit(false);}
    JSONObject audit(boolean rebuild)throws Exception{return audit(rebuild,false);}
    private void copyOriginal(JSONObject donor,JSONObject lost)throws Exception{
        if(!donor.getString("sha256").equals(lost.getString("sha256"))||
           donor.getLong("bytes")!=lost.getLong("bytes"))throw new IOException("修复文件不匹配");
        final String expected=lost.getString("sha256");
        final long total=lost.getLong("bytes");
        final MessageDigest md=MessageDigest.getInstance("SHA-256");
        // Authenticate the donor and compare its digest again inside the atomic write.
        // No unencrypted copy is stored on disk. Keep the old bytes on any error.
        try(InputStream src=source(donor.getString("id"));InputStream checked=new FilterInputStream(src){
            long seen;
            @Override public int read(byte[] block,int off,int len)throws IOException{
                int n=super.read(block,off,len);
                if(n>0){md.update(block,off,n);seen+=n;}
                if(n<0&&(seen!=total||!expected.equals(digest(md))))throw new IOException("本机副本校验失败");
                return n;
            }
        }){
            Seal.write(original(lost.getString("id")),key,checked,FILE_LIMIT);
        }
    }
    JSONObject audit(boolean rebuild,boolean localRepair)throws Exception{
        int repairable=0,fixed=0;
        Map<String,JSONObject> intact=new HashMap<>();
        List<JSONObject> missing=new ArrayList<>();
        JSONArray bad=new JSONArray();int count=0;
        for(JSONObject row:rows.values()){
            for(JSONObject file:parts(row)){
                count++;
                String id=file.getString("id");boolean good=sourceOK(file),has=coverOK(id);
                if(row.optLong("trashed")==0){
                    if(good)intact.put(file.getString("sha256"),file);else missing.add(file);
                }
                if(good&&!has&&rebuild)try{recreateCover(file);has=coverOK(id);if(has)fixed++;}catch(Exception|OutOfMemoryError ignored){}
                if(good&&!has)repairable++;
                if(good&&has)damaged.remove(id);
                else{bad.put(row.getString("id"));damaged.add(id);}
            }
        }
        int copies=0,repairedFromCopies=0;
        for(JSONObject lost:missing){
            JSONObject donor=intact.get(lost.getString("sha256"));
            if(donor==null||donor.getLong("bytes")!=lost.getLong("bytes"))continue;
            copies++;
            if(localRepair){
                copyOriginal(donor,lost);repairedFromCopies++;
                if(!coverOK(lost.getString("id")))try{recreateCover(lost);}catch(Exception|OutOfMemoryError ignored){}
            }
        }
        if(localRepair)return audit(false,false).put("copied",repairedFromCopies);
        long size=0;File[] all=root.listFiles();if(all!=null)for(File f:all)if(f.isFile())size+=f.length();
        return new JSONObject().put("checked",count).put("bad",bad).put("storage",size)
            .put("repairable",repairable).put("rebuilt",fixed).put("copies",copies).put("damaged",damaged.size());
    }
    private LinkedHashMap<String,JSONObject> undoTags;
    void undoTag()throws Exception{
        if(undoTags==null)throw new IOException("所选档案已有变化，无法撤销");
        LinkedHashMap<String,JSONObject> next=new LinkedHashMap<>(rows);
        next.putAll(undoTags);
        commit(next);undoTags=null;
    }
    void tag(JSONArray ids,String category)throws Exception{
        if(category.length()>32||category.trim().isEmpty())throw new IOException("请输入标签");
        LinkedHashMap<String,JSONObject> data=new LinkedHashMap<>(rows);
        LinkedHashMap<String,JSONObject> before=new LinkedHashMap<>();
        for(int j=0;j<ids.length();j++){
            String id=ids.getString(j);JSONObject r=get(id);Word.check(r);
            if(r.has("writing"))throw new IOException("请先保存或放弃所选档案的编辑草稿");
            before.put(id,r);
            data.put(id,new JSONObject(r.toString()).put("category",category.trim()));
        }
        commit(data);undoTags=before;
    }

    void export(JSONObject part,OutputStream out)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=source(part.getString("id"))){transfer(in,out,FILE_LIMIT,md);}
        if(!digest(md).equals(part.getString("sha256")))throw new IOException("原件校验失败");
    }
    private static String path(JSONObject r)throws Exception{return "originals/"+r.getString("id")+"."+r.getString("ext");}
    interface BackupDestination{
        OutputStream write()throws Exception;
        InputStream read()throws Exception;
    }
    static final class PreparedBackup implements Closeable{
        private final File file;
        private final long length;
        private final String hash;
        private final JSONObject snapshot;
        boolean preferencesSkipped;
        private PreparedBackup(File file,String hash,JSONObject snapshot){
            this.file=file;this.length=file.length();this.hash=hash;this.snapshot=snapshot;
        }
        private void check(InputStream in,Progress progress,String label)throws Exception{
            if(in==null)throw new IOException("无法读取备份");
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            if(transfer(in,sink(),length,md,progress,label)!=length||!hash.equals(digest(md)))throw new IOException("备份校验失败");
        }
        private void copy(OutputStream out,Progress progress)throws Exception{
            if(out==null)throw new IOException("无法写入所选位置");
            try(InputStream input=new FileInputStream(file)){
                if(transfer(input,out,length,null,progress,"写入备份")!=length)throw new IOException("临时备份不完整，请重新导出");
            }
            out.flush();
        }
        public void close(){file.delete();}
    }
    PreparedBackup prepareBackup(char[] pass)throws Exception{
        File file=File.createTempFile("backup-",".tmp",temp);
        boolean ready=false;
        try{
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            JSONObject preferences;
            boolean skipped=false;
            try{preferences=portable(readSettings());}
            catch(Exception unreadable){preferences=new JSONObject();skipped=true;}
            try(OutputStream out=new DigestOutputStream(new FileOutputStream(file),md)){
                if(!writeArchive(out,pass,preferences)){skipped=true;preferences=new JSONObject();}
            }
            PreparedBackup result=new PreparedBackup(file,digest(md),snapshotForBackup(preferences));
            result.preferencesSkipped=skipped;
            try(InputStream in=new FileInputStream(file)){result.check(in,progress,"校验临时备份");}
            ready=true;return result;
        }finally{if(!ready)file.delete();}
    }
    void saveBackup(PreparedBackup ready,BackupDestination dest)throws Exception{
        try(PreparedBackup prepared=ready){
            if(!prepared.file.isFile()||prepared.file.length()!=prepared.length)
                throw new IOException("临时备份已失效，请重新导出");
            try(InputStream in=new FileInputStream(prepared.file)){prepared.check(in,progress,"检查待写入文件");}
            catch(IOException e){throw new IOException("临时备份校验失败，请重新导出",e);}
            try(OutputStream out=dest.write()){prepared.copy(out,progress);}
            try(InputStream in=dest.read()){prepared.check(in,progress,"回读校验");}
            catch(Exception e){throw new IOException("写入后未通过回读校验。请保留旧备份，另存到手机本地后重试",e);}
            // OCR or editing may have continued while Android's picker was open.
            markBackup(prepared.snapshot);
        }
    }
    void backup(OutputStream out,char[] pass)throws Exception{
        try(PreparedBackup prepared=prepareBackup(pass)){prepared.copy(out,progress);}
    }
    private boolean writeIndex(ZipOutputStream zip,Map<String,JSONObject> valid,JSONObject preferences)throws Exception{
        byte[] data;
        boolean complete=true;
        try{data=encode(valid,preferences);}
        catch(IOException full){
            // Existing catalogs at the legacy size limit can still be backed up.
            if(preferences.length()==0||!FULL_INDEX.equals(full.getMessage()))throw full;
            data=encode(valid);complete=false;
        }
        zip.putNextEntry(new ZipEntry("album.json"));zip.write(data);zip.closeEntry();
        return complete;
    }
    private boolean writeArchive(OutputStream out,char[] pass,JSONObject preferences)throws Exception{
        if(pass==null||pass.length<8)throw new IOException("请设置至少 8 位备份密码");
        LinkedHashMap<String,JSONObject> valid=new LinkedHashMap<>();
        for(JSONObject row:rows.values())if(row.optLong("trashed")==0)valid.put(row.getString("id"),row);
        if(valid.isEmpty())throw new IOException("没有可备份的档案");
        try(OutputStream enc=Seal.lock(out,null,"backup",pass);ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(enc))){
            zip.setLevel(1);
            boolean complete=writeIndex(zip,valid,preferences);
            int done=0;
            for(JSONObject r:valid.values()){
                progress.report("加密档案",++done,valid.size());
                for(JSONObject f:parts(r)){
                    zip.putNextEntry(new ZipEntry(path(f)));
                    try{export(f,zip);}catch(IOException problem){
                        if(!sourceOK(f)){
                            damaged.add(f.getString("id"));
                            throw new IOException("备份未完成，原件校验失败。请到「我的」检查本机文件",problem);
                        }
                        throw problem;
                    }
                    zip.closeEntry();
                }
            }
            zip.putNextEntry(new ZipEntry("complete"));zip.write(FORMAT.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            return complete;
        }
    }

    JSONArray packages(){return packs;}
    private static JSONObject bundle(String id,String name,JSONArray keys)throws Exception{
        if(name.isEmpty()||name.length()>40||keys.length()==0)throw new IOException("请填写材料包名称并选择档案");
        Set<String> seen=new LinkedHashSet<>();
        for(int i=0;i<keys.length();i++)seen.add(check(keys.getString(i)));
        return new JSONObject().put("id",check(id)).put("name",name).put("ids",new JSONArray(seen));
    }
    private void commitWithPacks(LinkedHashMap<String,JSONObject> next,JSONArray replacements)throws Exception{
        JSONArray old=packs;packs=replacements;
        try{commit(next);}catch(Exception|OutOfMemoryError e){packs=old;throw e;}
    }
    void pack(JSONObject data,boolean remove)throws Exception{
        String key=data.optString("id");JSONArray next=new JSONArray();
        for(int i=0;i<packs.length();i++)if(!packs.getJSONObject(i).getString("id").equals(key))next.put(packs.get(i));
        if(!remove){
            JSONArray a=data.getJSONArray("ids");
            for(int i=0;i<a.length();i++){
                JSONObject x=get(a.getString(i));Word.check(x);
                if(x.optBoolean("archived"))throw new IOException("请先取消归档");
            }
            next.put(bundle(key.isEmpty()?id():key,text(data,"name",40),a));
        }
        commitWithPacks(new LinkedHashMap<>(rows),next);
    }

    // Compare normalized contents. JSON property ordering may change on reopen.
    private static String stable(Object obj)throws Exception{
        if(obj instanceof JSONObject){
            JSONObject x=(JSONObject)obj;TreeSet<String> names=new TreeSet<>();
            for(Iterator<?> it=x.keys();it.hasNext();)names.add((String)it.next());
            StringBuilder b=new StringBuilder("{");
            for(String k:names)b.append(JSONObject.quote(k)).append(':').append(stable(x.get(k))).append(',');
            return b.append('}').toString();
        }
        if(obj instanceof JSONArray){
            JSONArray a=(JSONArray)obj;StringBuilder b=new StringBuilder("[");
            for(int i=0;i<a.length();i++)b.append(stable(a.get(i))).append(',');
            return b.append(']').toString();
        }
        return obj instanceof String?JSONObject.quote((String)obj):String.valueOf(obj);
    }
    private static String signature(Object value)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        md.update(stable(value).getBytes(StandardCharsets.UTF_8));return digest(md);
    }
    private static JSONObject comparable(JSONObject r)throws Exception{
        JSONObject x=new JSONObject(r.toString());
        x.put("scanned",x.optLong("scanned")).put("trashed",x.optLong("trashed"));
        for(JSONObject f:parts(x)){
            f.put("turn",f.optInt("turn"));f.remove("finger");f.remove("quality");
        }
        return x;
    }
    private static String normalized(JSONObject r)throws Exception{
        return signature(comparable(r));
    }
    private JSONObject snapshotForBackup(JSONObject preferences)throws Exception{
        JSONObject snapshot=new JSONObject().put("packs",signature(packs)).put("options",signature(preferences));
        JSONObject all=new JSONObject();
        for(JSONObject r:rows.values())if(r.optLong("trashed")==0)all.put(r.getString("id"),normalized(r));
        return snapshot.put("rows",all);
    }
    private void markBackup(JSONObject snapshot)throws Exception{
        snapshot.put("time",System.currentTimeMillis());
        Seal.write(marker,key,new ByteArrayInputStream(snapshot.toString().getBytes(StandardCharsets.UTF_8)),INDEX_LIMIT);
        checkpoint=snapshot;
    }
    JSONObject health()throws Exception{
        JSONObject all=checkpoint.optJSONObject("rows");
        int changed=0,matched=0,count=0;
        for(JSONObject r:rows.values())if(r.optLong("trashed")==0){
            count++;
            String id=r.getString("id");
            if(all!=null&&all.has(id))matched++;
            if(all==null||!all.has(id)||!normalized(r).equals(all.optString(id)))changed++;
        }
        JSONObject preferences=portable(settings());
        boolean settingsChanged=checkpoint.has("options")?!signature(preferences).equals(checkpoint.optString("options")):preferences.length()>0;
        return new JSONObject().put("mirrorUnavailable",mirrorUnavailable).put("damaged",damaged.size()).put("time",checkpoint.optLong("time")).put("dirty",changed)
            .put("count",count).put("removed",all==null?0:all.length()-matched)
            .put("options",count>0&&settingsChanged)
            .put("packages",all==null?packs.length()>0:!signature(packs).equals(checkpoint.optString("packs")));
    }

    // Verified candidates are held outside the live catalog until the user decides.
    private static final class Recovery {
        LinkedHashMap<String,JSONObject> base;
        final Map<String,JSONObject> add=new LinkedHashMap<>(),conflict=new LinkedHashMap<>();
        final List<String> staged=new ArrayList<>();
        final Map<File,File> fixes=new LinkedHashMap<>();
        final Set<String> affected=new HashSet<>();
        void stage(File dest,File input,SecretKey key,long max)throws Exception{
            File copy=File.createTempFile("seal-",".part",dest.getParentFile());
            fixes.put(copy,dest);
            try(InputStream in=new FileInputStream(input)){Seal.write(copy,key,in,max);}
        }
        void clean(){for(File tmp:fixes.keySet())tmp.delete();fixes.clear();}
        JSONArray mergedPacks;
        JSONObject preferences=new JSONObject();
    }
    private static String description(JSONObject pack)throws Exception{
        return pack.getString("name")+"|"+pack.getJSONArray("ids").toString();
    }
    private static JSONArray combinePacks(JSONArray a,JSONArray b)throws Exception{
        // Prefer exact ID matches, then match equivalent combinations one-to-one.
        // Repeating a restore must not collapse two separate packs in one backup.
        JSONArray out=new JSONArray();
        Map<String,String> ids=new HashMap<>();
        Map<String,Integer> remaining=new HashMap<>();
        for(int i=0;i<a.length();i++){
            JSONObject x=a.getJSONObject(i);
            String desc=description(x);
            ids.put(x.getString("id"),desc);
            remaining.put(desc,remaining.getOrDefault(desc,0)+1);
            out.put(x);
        }
        Set<String> exact=new HashSet<>();
        for(int i=0;i<b.length();i++){
            JSONObject x=b.getJSONObject(i);
            String key=x.getString("id"),desc=description(x);
            if(desc.equals(ids.get(key))){
                exact.add(key);
                remaining.put(desc,remaining.get(desc)-1);
            }
        }
        for(int i=0;i<b.length();i++){
            JSONObject x=b.getJSONObject(i);
            String key=x.getString("id"),desc=description(x);
            if(exact.contains(key))continue;
            int n=remaining.getOrDefault(desc,0);
            if(n>0){remaining.put(desc,n-1);continue;}
            while(ids.containsKey(key))key=id();
            ids.put(key,desc);
            out.put(bundle(key,x.getString("name"),x.getJSONArray("ids")));
        }
        return out;
    }
    private static JSONObject combine(JSONObject old,JSONObject candidate)throws Exception{
        JSONObject r=new JSONObject(candidate.toString());
        JSONArray extras=r.optJSONArray("extras"),more=new JSONArray();
        r.remove("extras");
        if(extras!=null)for(int i=0;i<extras.length();i++){
            JSONObject extra=extras.getJSONObject(i);
            if(!sameBack(r.optJSONObject("back"),extra))more.put(extra);
        }
        Set<String> have=new HashSet<>();
        for(JSONObject m:parts(r))have.add(m.getString("id"));
        for(int i=0;i<more.length();i++)have.add(more.getJSONObject(i).getString("id"));
        for(JSONObject f:parts(old))if(!have.contains(f.getString("id"))){
            if(old.has("back")&&old.getJSONObject("back")==f){
                if(!r.has("back")){r.put("back",f);continue;}
                f=new JSONObject(f.toString()).put("label","本机原背面");
                f.remove("revision");
            }
            more.put(f);
        }
        if(more.length()>0)r.put("extras",more);
        if(old.has("history")){
            JSONObject merged=new JSONObject(old.getJSONObject("history").toString());
            if(r.has("history")){
                JSONObject newer=r.getJSONObject("history");
                for(Iterator<?> keys=newer.keys();keys.hasNext();){String k=(String)keys.next();merged.put(k,newer.get(k));}
            }
            r.put("history",merged);
        }
        if(!old.optString("activeFile").equals(r.optString("activeFile"))){
            JSONObject hist=r.optJSONObject("history");if(hist==null)hist=new JSONObject();
            // The outgoing local version may have been corrected after the backup.
            String prev=effective(old).getString("id");hist.put(prev,snapshot(old));
            hist.remove(effective(r).getString("id"));r.put("history",hist);
        }
        if(r.has("history"))r.put("history",cleanHistory(r,r.getJSONObject("history")));
        if(old.optBoolean("privateImport"))r.put("privateImport",true);
        if(r.has("back")||r.optBoolean("privateImport")){
            if(!r.optString("activeFile").isEmpty())throw new IOException("请先切换到初始原件，再恢复个人证件");
            r.put("kind","id");r.remove("raw");
            if(r.has("writing"))r.getJSONObject("writing").put("kind","id");
        }
        return r;
    }
    private static Map<String,String[]> groups(JSONObject a,JSONObject b){
        Map<String,String[]> map=new LinkedHashMap<>();
        for(String k:FIELDS)map.put(k,new String[]{k});
        for(String k:new String[]{"kind","note","story","star","pinned","archived","review","trashed","writing","back","extras","number","history","checkedVersion"})
            map.put(k,new String[]{k});
        map.put("kind",new String[]{"kind","privateImport"});
        map.put("scan",new String[]{"scanned","scanPage","raw","turn","fix"});
        map.put("valid",new String[]{"expires","indefinite","remind"});map.remove("expires");
        if(!a.optString("activeFile").equals(b.optString("activeFile"))){
            for(String k:new String[]{"date","number","scan","valid","history","checkedVersion","extras","writing"})map.remove(k);
            map.put("version",new String[]{"activeFile","date","expires","indefinite","remind","number","turn","fix","raw","scanned","scanPage","history","checkedVersion","extras","writing"});
        }
        return map;
    }
    static boolean sensitiveOutput(JSONObject r){
        return privateRow(r)||r.optBoolean("review")||r.optLong("trashed")!=0;
    }
    static String visibleRaw(JSONObject r){
        return sensitiveOutput(r)?"":r.optString("raw");
    }
    // Separate editor-only access. No raw text is returned by the catalog or
    // normal detail action for an unreviewed, private, discarded or archived item.
    static String reviewText(JSONObject r){
        return r.optBoolean("review")&&!r.optBoolean("archived")&&!privateRow(r)&&r.optLong("trashed")==0
                ?r.optString("raw"):"";
    }
    private static boolean privateRow(JSONObject r){
        JSONObject d=r.optJSONObject("writing");
        return r.optString("kind").equals("id")||r.optBoolean("textOnly")||r.has("back")||
               r.optBoolean("privateImport")||(d!=null&&"id".equals(d.optString("kind")));
    }
    private static String summary(JSONObject r,String k,boolean hide)throws Exception{
        if(hide&&k.matches("date|valid|version|number"))return "已隐藏";
        if(k.equals("valid"))return r.optBoolean("indefinite")?"长期":r.optString("expires","")+(r.optInt("remind")>0?" · 提前 "+r.optInt("remind")+" 天":"");
        if(k.equals("version")){
            String validity=summary(r,"valid",false);
            return effective(r).optString("versionLabel","初始原件")+(validity.isEmpty()?"":" · "+validity);
        }
        if(k.equals("back"))return r.has("back")?"有背面":"无背面";
        if(k.equals("extras"))return (r.has(k)?r.getJSONArray(k).length():0)+" 个文件";
        if(k.equals("trashed"))return r.optLong(k)>0?"回收站":"未删除";
        if(k.equals("scan")||k.equals("history")||k.equals("writing"))return "";
        if(r.opt(k) instanceof Boolean)return r.optBoolean(k)?"是":"否";
        String v=r.optString(k);
        if(v.isEmpty())return "";
        if(k.equals("number"))return "••••"+(v.length()>6?v.substring(v.length()-4):"");
        if(hide&&!k.equals("date"))return "已隐藏";
        return v.length()>80?v.substring(0,80)+"…":v;
    }
    // Recovery can add an attachment or replace a back, but never deletes
    // local-only files or relaxes a mandatory personal-document label.
    private static boolean localOnly(String key,JSONObject local,JSONObject incoming)throws Exception{
        if(key.equals("back"))return !incoming.has("back");
        if(key.equals("kind"))return (local.optBoolean("privateImport")&&!incoming.optBoolean("privateImport"))||
                (local.has("back")&&!"id".equals(incoming.optString("kind")));
        if(key.equals("history")){
            JSONObject a=local.optJSONObject(key),b=incoming.optJSONObject(key);
            if(b!=null)for(Iterator<?> it=b.keys();it.hasNext();){
                String version=(String)it.next();
                if(a==null||!stable(a.opt(version)).equals(stable(b.get(version))))return false;
            }
            return true;
        }
        return false;
    }
    private static JSONObject diff(JSONObject local,JSONObject incoming)throws Exception{
        local=comparable(local);incoming=comparable(incoming);
        boolean hidden=privateRow(local)||privateRow(incoming)||local.optBoolean("review")||incoming.optBoolean("review")||
                local.optLong("trashed")!=0||incoming.optLong("trashed")!=0;
        JSONObject c=new JSONObject().put("id",local.getString("id")).put("name",hidden?"私密或待校对档案 · "+new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date(local.optLong("created"))):local.getString("name"));
        JSONArray changes=new JSONArray();JSONObject values=new JSONObject();
        for(Map.Entry<String,String[]> e:groups(local,incoming).entrySet()){
            for(String field:e.getValue()){
                if(stable(local.opt(field)).equals(stable(incoming.opt(field))))continue;
                String k=e.getKey();
                if(localOnly(k,local,incoming)){c.put("retained",true);break;}
                JSONObject preview=incoming;
                if(k.equals("extras")){
                    // Use the same union as a partial restore. A second
                    // inspection must not offer to drop files we kept.
                    JSONObject proposal=new JSONObject(local.toString());
                    proposal.put(k,incoming.opt(k));
                    preview=combine(local,proposal);
                    String after=stable(preview.opt(k));
                    if(!after.equals(stable(incoming.opt(k))))c.put("retained",true);
                    if(after.equals(stable(local.opt(k))))break;
                }
                changes.put(k);
                values.put(k,new JSONArray().put(summary(local,k,hidden)).put(summary(preview,k,hidden)));break;
            }
        }
        c.put("fields",changes).put("values",values);
        if(!hidden)c.put("from",local.optString("expires")).put("to",incoming.optString("expires"));
        return c;
    }
    // A draft is a full form. Carry forward only its real changes, so saving
    // the form later cannot silently undo fields restored from the other side.
    private static void alignDraft(JSONObject source,JSONObject result)throws Exception{
        if(!result.has("writing"))return;
        JSONObject original=draftFields(source),formal=draftFields(result);
        JSONObject draft=new JSONObject(result.getJSONObject("writing").toString());
        for(Iterator<?> it=formal.keys();it.hasNext();){
            String key=(String)it.next();
            if(key.matches("expires|indefinite|remind|turn|fix"))continue;
            if(stable(draft.opt(key)).equals(stable(original.opt(key))))draft.put(key,formal.get(key));
        }
        for(String[] group:new String[][]{{"expires","indefinite","remind"},{"turn","fix"}}){
            boolean changed=false;
            for(String k:group)if(!stable(draft.opt(k)).equals(stable(original.opt(k))))changed=true;
            if(!changed)for(String k:group)draft.put(k,formal.get(k));
        }
        if(result.optBoolean("textOnly")||result.optBoolean("privateImport")||result.has("back"))draft.put("kind","id");
        if(!result.optBoolean("review")&&stable(draft).equals(stable(formal)))result.remove("writing");
        else result.put("writing",draft);
    }
    private static JSONObject resolve(JSONObject current,JSONObject incoming,JSONArray picks)throws Exception{
        JSONObject proposal=new JSONObject(current.toString());
        Map<String,String[]> rules=groups(current,incoming);
        boolean pickedDraft=false;
        for(int j=0;j<picks.length();j++){
            String[] keys=rules.get(picks.getString(j));
            if(keys==null)throw new IOException("恢复字段无效");
            for(String key:keys){
                if(key.equals("writing"))pickedDraft=true;
                if(incoming.has(key))proposal.put(key,incoming.get(key));else proposal.remove(key);
            }
        }
        JSONObject result=combine(current,proposal);effective(result);
        result=edit(result,result);
        alignDraft(pickedDraft?incoming:current,result);
        return result;
    }
    void cancelRecovery(){
        if(recovery!=null){
            recovery.clean();
            for(String id:recovery.staged)clearFiles(id);
        }
        recovery=null;
    }
    JSONObject inspect(InputStream raw,char[] pass)throws Exception{
        cancelRecovery();
        boolean legacy=pass==null;Recovery plan=new Recovery();plan.base=rows;
        Map<String,JSONObject> existing=new HashMap<>();Map<String,String> owner=new HashMap<>();
        for(JSONObject item:rows.values())for(JSONObject f:parts(item)){
            existing.put(f.getString("id"),f);owner.put(f.getString("id"),item.getString("id"));
        }
        JSONArray changes=new JSONArray();int same=0,retained=0;
        try{
            try(InputStream source=legacy?raw:Seal.unlock(raw,null,"backup",pass);
                ZipInputStream zip=new ZipInputStream(source)){
                expect(zip,"album.json");Catalog cat=parse(zip,legacy,false);
                plan.mergedPacks=combinePacks(packs,cat.packs);
                plan.preferences=cat.preferences;
                int done=0;
                for(JSONObject r:cat.data){
                    progress.report("核对档案",++done,cat.data.size());
                    String id=r.getString("id");JSONObject local=rows.get(id);
                    if(local!=null&&(!local.optString("sha256").equals(r.optString("sha256"))||local.optBoolean("textOnly")!=r.optBoolean("textOnly")))
                        throw new IOException("档案原件冲突，未恢复");
                    if(owner.containsKey(id)&&!id.equals(owner.get(id)))throw new IOException("档案编号冲突");
                    for(JSONObject f:parts(r)){
                        String key=f.getString("id");expect(zip,path(f));
                        JSONObject have=existing.get(key);
                        if(have!=null&&(!id.equals(owner.get(key))||!have.getString("sha256").equals(f.getString("sha256"))))
                            throw new IOException("附件冲突，未恢复");
                        long size=f.getLong("bytes");
                        boolean fixSource=have!=null&&!sourceOK(have);
                        boolean fixCover=have!=null&&!coverOK(key);
                        boolean needsRepair=fixSource||fixCover;
                        if(needsRepair&&root.getUsableSpace()<size*2+8388608L)throw new IOException("剩余空间不足，无法暂存修复文件");
                        if(have==null){
                            if(original(key).exists()||thumb(key).exists()||rows.containsKey(key))throw new IOException("文件编号冲突");
                            if(root.getUsableSpace()<size*2+8388608L)throw new IOException("剩余空间不足");
                            plan.staged.add(key);
                        }
                        File tmp=File.createTempFile("restore-",".tmp",temp);
                        try{
                            MessageDigest md=MessageDigest.getInstance("SHA-256");
                            try(OutputStream out=have!=null&&!needsRepair?sink():new FileOutputStream(tmp)){
                                if(transfer(zip,out,size,md)!=size||!digest(md).equals(f.getString("sha256")))throw new IOException("备份校验失败");
                            }
                            if(needsRepair){
                                // The original must match both the verified archive and the local catalog.
                                if(!have.getString("ext").equals(f.getString("ext")))throw new IOException("原件类型不一致");
                                if(fixSource)plan.stage(original(key),tmp,this.key,FILE_LIMIT);
                                if(fixCover){
                                    File th=File.createTempFile("cover-",".tmp",temp);
                                    try{
                                        makePreview(tmp,th,have);plan.stage(thumb(key),th,this.key,4*1024*1024);
                                    }finally{th.delete();}
                                }
                                plan.affected.add(key);
                            }else if(have==null){
                                String ext=f.getString("ext");store(tmp,f);
                                if(!ext.equals(f.getString("ext")))throw new IOException("文件类型不匹配");
                            }
                        }finally{tmp.delete();}
                    }
                    if(local==null)plan.add.put(id,r);
                    else{
                        JSONObject delta=diff(local,r);
                        if(delta.optBoolean("retained"))retained++;
                        if(delta.getJSONArray("fields").length()==0)same++;
                        else {plan.conflict.put(id,r);changes.put(delta);}
                    }
                }
                expect(zip,"complete");
                ByteArrayOutputStream end=new ByteArrayOutputStream();transfer(zip,end,32,null);
                if(!cat.format.equals(end.toString("UTF-8"))||zip.getNextEntry()!=null)throw new IOException("备份不完整");
                if(!legacy)transfer(source,sink(),INDEX_LIMIT,null);
            }
            JSONObject result=new JSONObject().put("repairs",plan.affected.size()).put("added",plan.add.size()).put("same",same).put("changes",changes)
                .put("hasPreferences",plan.preferences.length()>0)
                .put("retained",retained).put("packs",Math.max(0,plan.mergedPacks.length()-packs.length()));
            recovery=plan;return result;
        }finally{if(recovery!=plan){plan.clean();for(String id:plan.staged)clearFiles(id);}}
    }
    int applyRecovery(JSONArray accept)throws Exception{return applyRecovery(accept,true);}
    int applyRecovery(JSONArray accept,boolean repair)throws Exception{return applyRecovery(accept,repair,false);}
    boolean preferencesApplied,preferencesFailed;
    int applyRecovery(JSONArray accept,boolean repair,boolean restorePreferences)throws Exception{
        repaired=0;preferencesApplied=false;preferencesFailed=false;
        Recovery plan=recovery;
        if(plan==null||plan.base!=rows){cancelRecovery();throw new IOException("档案已变化，请重新检查备份");}
        try{
            if(restorePreferences&&plan.preferences.length()==0)throw new IOException("此备份中没有可恢复的偏好");
            if(restorePreferences)progress.report("准备恢复个人偏好",0,0);
            LinkedHashMap<String,JSONObject> next=new LinkedHashMap<>(rows);next.putAll(plan.add);
            Set<String> chosen=new HashSet<>();
            for(int i=0;i<accept.length();i++){
                JSONObject choice=accept.optJSONObject(i);
                String id=choice==null?accept.getString(i):choice.getString("id");
                if(!plan.conflict.containsKey(id))throw new IOException("恢复选项无效");
                JSONObject incoming=plan.conflict.get(id);
                JSONObject merged=choice==null?combine(get(id),incoming):resolve(get(id),incoming,choice.getJSONArray("pick"));
                chosen.add(id);next.put(id,merged);
            }
            Set<String> kept=new HashSet<>();
            // Validate the final identity set before touching live files or either catalog.
            for(JSONObject r:next.values()){
                if(r.optBoolean("textOnly")&&!kept.add(r.getString("id")))throw new IOException("恢复后的档案编号重复");
                for(JSONObject f:parts(r))if(!kept.add(f.getString("id")))throw new IOException("恢复后的原件或附件编号重复");
            }
            int count=plan.add.size()+chosen.size();
            // Fully authenticate each temporary file before the atomic replacement.
            // Only damaged bytes with the exact same catalog digest can be replaced.
            if(repair&&!plan.fixes.isEmpty()){
                int fixed=0;
                for(Map.Entry<File,File> e:plan.fixes.entrySet()){
                    progress.report("修复文件",++fixed,plan.fixes.size());
                    long max=e.getValue().getName().endsWith(".ico")?4*1024*1024:FILE_LIMIT;
                    try(InputStream in=Seal.read(e.getKey(),key)){Seal.write(e.getValue(),key,in,max);}
                }
                repaired=plan.affected.size();damaged.removeAll(plan.affected);
            }
            progress.report("保存恢复结果",0,0);
            if(count>0||plan.mergedPacks.length()!=packs.length())commitWithPacks(next,plan.mergedPacks);
            plan.clean();
            recovery=null;
            for(String id:plan.staged)if(!kept.contains(id))clearFiles(id);
            // Options have their own atomic file. A settings error must not misreport
            // an already committed catalog or discard files that now belong to it.
            if(restorePreferences)try{
                settings(mergedPreferences(plan.preferences));preferencesApplied=true;
            }catch(Exception optionError){preferencesFailed=true;}
            return count;
        }finally{cancelRecovery();}
    }
    int restore(InputStream raw,char[] pass)throws Exception{
        inspect(raw,pass);return applyRecovery(new JSONArray());
    }
    private static void expect(ZipInputStream z,String name)throws IOException{
        ZipEntry e=z.getNextEntry();
        if(e==null||!name.equals(e.getName()))throw new IOException("请选择荣誉册备份或原版的 ZIP");
    }
}
