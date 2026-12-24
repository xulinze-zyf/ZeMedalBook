package cn.local.medalbook;
import org.json.*;
import java.util.*;
import java.util.regex.*;
import java.time.*;

final class Suggest {
    private static String find(String s,String pattern){
        Matcher m=Pattern.compile(pattern,Pattern.CASE_INSENSITIVE).matcher(s);
        return m.find()?m.group(1):"";
    }
    private static void add(JSONObject o,String k,String s)throws Exception{
        if(!s.isEmpty()&&s.length()<=120)o.put(k,s);
    }
    static String kind(String text){
        String s=text.replaceAll("\\s+","");
        if(s.matches("(?i).*(居民身份证|护照|通行证|驾驶证|学生证(?!书)|居住证|社保卡|社会保障卡|出生医学证明|passport).*"))return "id";
        if(s.startsWith("身份证")||s.contains("公民身份号码")&&s.matches(".*(民族|住址|出生).*"))return "id";
        if(s.matches(".*(学位证|毕业证|学历证|毕业证明|学士学位|硕士学位|博士学位).*"))return "school";
        if(s.matches("(?i).*(资格证|职业技能|专业技术|等级考试|执业证|普通话|CET[-—]?[46]|大学英语|英语[四六46]级|能力考试|技能等级).*"))return "career";
        if(s.matches(".*(研修|培训|结业|学时|课程证书).*"))return "course";
        if(s.matches(".*(奖状|荣誉证书|大赛|比赛|竞赛|获奖|等奖|优秀|表彰|冠军|亚军|季军).*"))return "award";
        if(s.matches(".*(身份证|公民身份号码|签发机关|住址|国籍[:：]|民族[:：]).*"))return "id";
        return "";
    }
    static JSONObject parse(String raw,String file)throws Exception{
        String clean=raw.replaceAll("[\\t 　]+","").replace('：',':').replace('／','/').replace('－','-').replace('–','-').replace('．','.').replace("\r","");
        String k=kind(clean);if(k.isEmpty())k=kind(file);
        JSONObject o=new JSONObject();add(o,"kind",k);
        String title=find(clean,"(?m)^([^\\n:]{0,26}(?:证书|奖状|证明|身份证|学生证|驾驶证|护照|成绩报告单|成绩单))$");
        add(o,"title",title);
        String holder=find(clean,"(?:姓[名]|持证人|获奖人|学员)[:]?([\\p{IsHan}·]{2,6}?)(?=同学|性别|编号|证|[\\n,，。]|$)");
        if(holder.isEmpty())holder=find(clean,"(?m)^([\\p{IsHan}·]{2,5})同学");
        add(o,"holder",holder);
        String code="([A-Z0-9][A-Z0-9\\-./]{3,43})";
        String number=find(clean,"(?:证书编号|证件编号|公民身份号码|证书号|证件号|注册号|证号|编号):?(?:No(?:[.．]:?|:))?"+code);
        // Keep English label boundaries: "November" and "Notice" are not serial numbers.
        if(number.isEmpty())number=find(raw,"(?:^|[^a-zA-Z0-9])No(?:[.．:：][ \\t　]*[:：]?|[ \\t　]+|(?=[0-9]))[ \\t　]*"+code);
        if(number.isEmpty())number=find(clean,"No(?:[.:]:?|(?=[0-9]))"+code);
        add(o,"number",number);
        String issuer=find(clean,"(?:发证机构|颁发单位|发证单位|签发机关|授予单位|发证机关|发证学校|颁发机构|主办单位):?([^\\n,，。]{2,48})");
        if(issuer.isEmpty())issuer=find(clean,"(?m)^([^\\n:，。]{2,32}(?:大学|学院|学校|组委会|协会|中学|教育局|委员会|人力资源和社会保障局))$");
        add(o,"issuer",issuer);
        add(o,"major",find(clean,"(?:专业名称|专业):([^\\n，。]{2,30})"));
        add(o,"hours",find(clean,"([0-9]{1,4})学时"));
        Matcher dates=Pattern.compile("(?<!\\d)((?:19|20)\\d{2})(?:年|[./-])(\\d{1,2})(?:(?:月|[./-])(\\d{1,2})日?|月|(?![./-]\\d))(?!\\d)").matcher(clean);
        String joiner="\\s*(?:起\\s*[,，]?\\s*)?(?:至|到|—|~|～|-){1,2}\\s*";
        Pattern toLong=Pattern.compile(joiner+"(?:长期|永久|终身)");
        Pattern startsPeriod=Pattern.compile(joiner+"(?:19|20)\\d{2}");
        String issued="",expires="";int previousEnd=-1;boolean followsPeriod=false;
        boolean forever=Pattern.compile("(?:有效(?:期(?:限)?)?|期限):?(?:为|至)?(?:长期|永久|终身)|(?:长期|永久|终身)有效").matcher(clean).find();
        if(forever)o.put("indefinite",true);
        while(dates.find()){
            String prefix=clean.substring(Math.max(0,dates.start()-18),dates.start()).replaceAll("\\s+","");
            boolean explicitIssue=prefix.matches(".*(?:发证|签发|颁发|授予|获奖|毕业|颁证|制证|颁授)(?:日期|时间|日)?[:为]?$");
            boolean joined=previousEnd>=0&&clean.substring(previousEnd,dates.start()).matches(joiner);
            previousEnd=dates.end();
            boolean startsRange=startsPeriod.matcher(clean).region(dates.end(),clean.length()).lookingAt();
            boolean validPeriod=prefix.matches(".*(?:有效期(?:限)?|有效时间|有效日期|有效期限自)[:为自从]{0,3}$");
            if(toLong.matcher(clean).region(dates.end(),clean.length()).lookingAt()&&(validPeriod||k.equals("id")||k.equals("career"))){
                o.put("indefinite",true);
                followsPeriod=false;
                if(!explicitIssue)continue;
            }
            boolean deadline=prefix.matches(".*(?:有效(?:期(?:限)?)?:?(?:截至|截止|至|到)|有效期(?:限)?|到期|截止|截至|失效|届满)(?:日期|时间|日)?[:为]?$");
            boolean endOfValidity=joined&&followsPeriod;
            followsPeriod=startsRange&&validPeriod;
            if(joined&&!endOfValidity)continue;
            if(validPeriod&&!explicitIssue&&prefix.matches(".*[自从]$")&&!endOfValidity)continue;
            if(startsRange&&!followsPeriod&&!explicitIssue)continue;
            if(!explicitIssue&&prefix.matches(".*(?:出生|生日|生于|入学|入校|课程起始|在校学习|培训期间)[^:]{0,4}:?$"))continue;
            try{
                int y=Integer.parseInt(dates.group(1)),m=Integer.parseInt(dates.group(2));
                String d=dates.group(3)==null?YearMonth.of(y,m).toString():LocalDate.of(y,m,Integer.parseInt(dates.group(3))).toString();
                if(endOfValidity||(!startsRange&&deadline)){
                    if(d.length()==10)expires=d;
                }else if(explicitIssue||issued.isEmpty()&&!startsRange)issued=d;
            }catch(DateTimeException ignored){}
        }
        add(o,"date",issued);
        if(expires.compareTo(issued)>=0&&!expires.isEmpty()){o.remove("indefinite");add(o,"expires",expires);}
        if(k.equals("award")){
            String prize=find(clean,"(特等奖|一等奖|二等奖|三等奖|金奖|银奖|铜奖|优秀奖|[冠亚季]军|第[一二三]名|优秀学生干部|三好学生)");
            String level=find(clean,"(国际级|国家级|省级|市级|区县级|区级|县级|校级|院级|班级)");
            String project=find(clean,"(?:参加|在|于|项目:|比赛名称:)([^\\n，。]{2,48}?(?:大赛|比赛|竞赛|运动会|挑战赛|锦标赛|联赛))");
            add(o,"level",level);add(o,"prize",prize);add(o,"project",project);
            if(!project.isEmpty())add(o,"name",project+(project.contains(level)?"":level)+prize);
            else if(!file.isEmpty())add(o,"name",file);
            else if(!prize.isEmpty())add(o,"name",(title.isEmpty()?"荣誉证书":title)+" "+prize);
        }
        if(!o.has("name"))add(o,"name",!file.isEmpty()&&!k.equals("id")?file:title);
        if(k.equals("career")){
            add(o,"score",find(clean,"(?:总分|总成绩|考试成绩|成绩|分数):?([0-9]{1,3}(?:[.][0-9]{1,2})?)(?![0-9])"));
            add(o,"grade",find(clean,"(?:技能等级|证书等级|考试等级|等级):?([\\p{IsHan}A-Za-z0-9()（）-]{1,15})(?=[\\n,，。]|$)"));
            String exam=find(clean,"((?:大学)?英语[四六46]级|CET[-—]?[46]|普通话水平测试|全国计算机等级考试)");
            if(!exam.isEmpty()&&!o.has("name"))o.put("name",exam);
        }
        return o;
    }
}
