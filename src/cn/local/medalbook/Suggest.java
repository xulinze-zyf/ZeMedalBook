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
    private static final String DIGITS="〇一二三四五六七八九";
    private static final String CHINESE_DAY="(?:[一二三]?十[一二三四五六七八九]?|[一二三四五六七八九])";
    private static final Pattern WRITTEN_DATE=Pattern.compile(
        "((?:一九|二[〇零○])[〇零○一二三四五六七八九]{2})年("+CHINESE_DAY+")月(?:("+CHINESE_DAY+")日)?");
    private static int chineseNumber(String value){
        int tens=value.indexOf('十');
        if(tens<0)return DIGITS.indexOf(value.charAt(0));
        return (tens==0?1:DIGITS.indexOf(value.charAt(0)))*10+
            (tens+1==value.length()?0:DIGITS.indexOf(value.charAt(tens+1)));
    }
    private static String writtenDates(String input){
        // Only normalize dates for the date matcher. Keep names, levels, original text and IDs intact.
        Matcher m=WRITTEN_DATE.matcher(input);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            String year=m.group(1).replace('零','〇').replace('○','〇');
            int n=0;
            for(int i=0;i<4;i++)n=n*10+DIGITS.indexOf(year.charAt(i));
            String date=n+"年"+chineseNumber(m.group(2))+"月";
            if(m.group(3)!=null)date+=chineseNumber(m.group(3))+"日";
            m.appendReplacement(out,date);
        }
        return m.appendTail(out).toString();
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
    private static String narrowDigitsAndLetters(String raw){
        StringBuilder out=new StringBuilder(raw.length());
        for(int i=0;i<raw.length();i++){
            char c=raw.charAt(i);
            if(c>='０'&&c<='９'||c>='Ａ'&&c<='Ｚ'||c>='ａ'&&c<='ｚ')c-=0xfee0;
            out.append(c);
        }
        return out.toString();
    }
    private static final Pattern OTHER_NUMBER=Pattern.compile(
        "(?:准考证(?:号(?:码)?|编号)?|学号|考生号|(?:^|[^a-z])(?:student|candidate|admissionticket))$",Pattern.CASE_INSENSITIVE);
    private static final Pattern PERSONAL_NUMBER=Pattern.compile(
        "(?:公民身份号码|(?:身份证|证件)(?:号(?:码)?|编号)?|(?:^|[^a-z])(?:id|passport))$",Pattern.CASE_INSENSITIVE);
    private static String noLabel(String text,String code,boolean personal){
        Matcher m=Pattern.compile("(?<![a-zA-Z0-9])No(?:[.．:：][ \\t　]*[:：]?|[ \\t　]+|(?=[0-9]))[ \\t　]*"+code,
            Pattern.CASE_INSENSITIVE).matcher(text);
        while(m.find()){
            String before=text.substring(Math.max(0,m.start()-64),m.start()).replaceAll("[\\s　:：]+","");
            if(OTHER_NUMBER.matcher(before).find()||!personal&&PERSONAL_NUMBER.matcher(before).find())continue;
            return m.group(1);
        }
        return "";
    }
    static JSONObject parse(String raw,String file)throws Exception{
        String normalized=narrowDigitsAndLetters(raw);
        String clean=normalized.replaceAll("[\\t 　]+","").replace('：',':').replace('／','/').replace('－','-').replace('–','-').replace('．','.').replace("\r","");
        String k=kind(clean);if(k.isEmpty())k=kind(file);
        JSONObject o=new JSONObject();add(o,"kind",k);
        String title=find(clean,"(?m)^([^\\n:]{0,26}(?:证书|奖状|证明|身份证|学生证|驾驶证|护照|成绩报告单|成绩单))$");
        add(o,"title",title);
        // Both Java and older Android ICU accept the explicit script property.
        // IsHan throws PatternSyntaxException on Android 8, even for Latin text.
        String holder=find(clean,"(?:姓名|(?:持证人|获奖人|学员)(?:姓名)?):?\\n?"+
            "(?!姓名|发证|签发|证书|证件|有效期|编号|身份证|公民身份)([\\p{sc=Han}·]{2,6}?)"+
            "(?=同学|性别|民族|国籍|学号|编号|证书|证件|身份证|公民身份|证号|颁发|发证|签发|授予|有效期|出生|获证|获奖时间|准考证|毕业院校|学校:|专业:|单位:|工作单位|测试日期|考试成绩|[（(][男女]|[\\n,，。;；]|$)");
        if(holder.isEmpty())holder=find(clean,"(?m)^([\\p{sc=Han}·]{2,5})同学");
        if(holder.isEmpty()&&"school".equals(k))holder=find(clean,"(?m)^学生([\\p{sc=Han}·]{2,6})[,，](?:性别|[男女][,，])");
        add(o,"holder",holder);
        String code="([A-Z0-9][A-Z0-9\\-./]{2,42}[A-Z0-9])(?![A-Z0-9]|[.\\-/]+[A-Z0-9])";
        String idValue=":?\\n?(?:No(?:[.．]:?|:))?"+code;
        String number=find(clean,"(?:证书|报告单)(?:编号|号码?)"+idValue);
        // Personal ID and admission ticket numbers printed next to a
        // certificate number must not be used as a fallback for it.
        if(number.isEmpty()&&k.equals("id"))
            number=find(clean,"(?:公民身份号码|身份证(?:号码|编号|号)|证件(?:号码|编号|号))"+idValue);
        if(number.isEmpty())number=find(clean,"(?:注册号|(?<!准考)(?<!身份)证号码?|(?<!准考证)(?<!身份证)(?<!证件)编号)"+idValue);
        // Keep English label boundaries: "November" and "Notice" are not serial numbers.
        if(number.isEmpty())number=noLabel(normalized,code,k.equals("id"));
        if(number.isEmpty()&&!clean.equals(normalized))number=noLabel(clean,code,k.equals("id"));
        add(o,"number",number);
        String issuer=find(clean,"(?:发证机构|颁发单位|发证单位|签发机关|授予单位|发证机关|发证学校|颁发机构|主办单位|毕业院校):?\\n?([^\\n:，。,;；]{2,48}?)(?=[\\n,，。;；]|$|(?:签发|发证|颁发|授予|毕业)(?:日期|时间|日)|有效期|证书编号|编号:|姓名:|日期:|时间:|专业:|学制:|学历:)");
        if(issuer.isEmpty())issuer=find(clean,"(?m)^([^\\n:，。]{2,32}(?:大学|学院|学校|组委会|协会|中学|教育局|委员会|人力资源和社会保障局))$");
        add(o,"issuer",issuer);
        add(o,"major",find(clean,"(?:专业名称|专业):\\n?([^\\n:,，。;；]{2,30}?)(?=[\\n,，。;；]|$|(?:学制|毕业时间|毕业日期|毕业院校|学校|学历|学位|证书编号|姓名|发证日期):)"));
        String hours=find(clean,"(?<![0-9.])([0-9]{1,4}(?:[.][0-9]{1,2})?)学时");
        if(hours.isEmpty())hours=find(clean,"学时:\\n?([0-9]{1,4}(?:[.][0-9]{1,2})?)(?![0-9]|[.]\\d)");
        add(o,"hours",hours);
        String original=clean;
        clean=writtenDates(clean);
        Matcher dates=Pattern.compile("(?<!\\d)((?:19|20)\\d{2})(?:年|[./-])(\\d{1,2})(?:(?:月|[./-])(\\d{1,2})日?|月|(?![./-]\\d))(?!\\d)").matcher(clean);
        String joiner="\\s*(?:起\\s*[,，]?\\s*)?(?:至|到|—|~|～|-){1,2}\\s*";
        Pattern toLong=Pattern.compile(joiner+"(?:长期|永久|终身)");
        Pattern startsPeriod=Pattern.compile(joiner+"(?:19|20)\\d{2}");
        String issued="",expires="";int previousEnd=-1,best=0;boolean followsPeriod=false;
        boolean forever=Pattern.compile("(?:有效(?:期(?:限)?)?|期限)[:为至]{0,3}(?:长期|永久|终身)|(?:长期|永久|终身)有效").matcher(clean).find();
        if(forever)o.put("indefinite",true);
        while(dates.find()){
            // Keep line boundaries. A date followed by 发证 on the previous
            // line must not turn the next line's expiry into the issue date.
            String before=clean.substring(Math.max(0,dates.start()-24),dates.start()).trim();
            String prefix=before.substring(before.lastIndexOf('\n')+1);
            String suffix=clean.substring(dates.end(),Math.min(clean.length(),dates.end()+8));
            boolean explicitIssue=prefix.matches(".*(?:发证|签发|颁发|授予|获奖|获证|毕业|颁证|制证|颁授)(?:日期|时间|日)?[:为]?$")
                    ||suffix.matches("(?s)^(?:发证|签发|颁发|颁证|毕业)(?!日期|时间|日).*");
            boolean joined=previousEnd>=0&&clean.substring(previousEnd,dates.start()).matches(joiner);
            previousEnd=dates.end();
            boolean startsRange=startsPeriod.matcher(clean).region(dates.end(),clean.length()).lookingAt();
            boolean validPeriod=prefix.matches(".*(?:有效期(?:限)?|有效时间|有效日期|有效期限自)[:为自从]{0,3}$");
            if(toLong.matcher(clean).region(dates.end(),clean.length()).lookingAt()&&(validPeriod||k.equals("id")||k.equals("career"))){
                o.put("indefinite",true);
                followsPeriod=false;
                if(!explicitIssue)continue;
            }
            boolean deadline=prefix.matches(".*(?:有效(?:期(?:限)?)?:?(?:截至|截止[至到]?|结束|终止|止|至|到)|有效期(?:限)?|到期|截止[至到]?|截至|失效|届满)(?:日期|时间|日)?[:为]?$")
                    ||suffix.matches("(?s)^(?:到期|失效|届满)(?!日期|时间|日).*");
            boolean endOfValidity=joined&&followsPeriod;
            followsPeriod=startsRange&&validPeriod;
            if(joined&&!endOfValidity)continue;
            if(!explicitIssue&&!endOfValidity&&prefix.matches(".*有效(?:期(?:限)?|时间|日期)?:?(?:起始|开始|生效|自|从|起)(?:日期|时间|日)?[:为]?$"))continue;
            if(startsRange&&!followsPeriod&&!explicitIssue)continue;
            if(prefix.matches("(?i).*(?:编号|证号|学号|注册号|\\bNo[.]?):?$"))continue;
            if(!explicitIssue&&!deadline&&!endOfValidity&&
                (prefix.matches(".*(?:出生|生日|生于|入学|入校|课程起始|在校学习|培训(?:期间|日期|时间)|(?:复审|报名|缴费|打印|查询)(?:日期|时间|日))[^:]{0,4}:?$")
                    ||suffix.startsWith("出生")||suffix.startsWith("生于")||suffix.matches("(?s)^生(?:[,，。;；（(\\n]|$).*")))continue;
            try{
                int y=Integer.parseInt(dates.group(1)),m=Integer.parseInt(dates.group(2));
                String d=dates.group(3)==null?YearMonth.of(y,m).toString():LocalDate.of(y,m,Integer.parseInt(dates.group(3))).toString();
                if(endOfValidity||(!startsRange&&deadline)){
                    if(d.length()==10)expires=d;
                }else if(!startsRange||explicitIssue){
                    boolean alone=(dates.start()==0||clean.charAt(dates.start()-1)=='\n')&&
                        (suffix.isEmpty()||suffix.startsWith("\n"));
                    int rank=explicitIssue?4:alone?3:d.length()==10?2:1;
                    if(rank>best||explicitIssue){issued=d;best=rank;}
                }
            }catch(DateTimeException ignored){}
        }
        clean=original;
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
            add(o,"score",find(clean,"(?:总分|总成绩|考试成绩|成绩|分数):?\\n?([0-9]{1,3}(?:[.][0-9]{1,2})?)(?![0-9]|[.]\\d)"));
            add(o,"grade",find(clean,"(?:技能等级|证书等级|考试等级|等级):?(?!证书|考试|测试|认定|资格)([\\p{sc=Han}A-Za-z0-9()（）-]{1,15}?)(?=[\\n,，。;；]|$|(?:成绩|考试成绩|测试日期|考试日期|发证日期|证书编号|总分):)"));
            String exam=find(clean,"((?:大学)?英语[四六46]级|CET[-—]?[46]|普通话水平测试|全国计算机等级考试)");
            if(!exam.isEmpty()&&!o.has("name"))o.put("name",exam);
        }
        return o;
    }
}
