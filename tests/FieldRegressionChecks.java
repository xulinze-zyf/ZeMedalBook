package cn.local.medalbook;

import java.util.*;
import org.json.*;

public class FieldRegressionChecks {
    static int count;
    static List<String> failures=new ArrayList<>();
    static void value(String input,String key,String want)throws Exception{
        JSONObject actual=Suggest.parse(input,"");
        if(!want.equals(actual.optString(key)))failures.add(input.replace('\n',' ')+" "+key+": "+actual.optString(key)+" expected "+want);
        count++;
    }
    public static void main(String[] args)throws Exception{
        count=0;failures.clear();
        value("奖状\n张小和同学","holder","张小和");
        value("荣誉证书\n姓名：李𠮷","holder","李𠮷");
        value("职业资格证书\n技能等级：三级","grade","三级");
        for(String label:new String[]{"有效期止","有效期截止至","有效期截止到","有效期截至","有效期截至日期","有效期限至","有效期限届满日","失效日期","到期日","有效期至","有效期截止日期","有效期到","有效期：至"}){
            String s="职业资格证书\n"+label+"：2028年2月29日";
            value(s,"expires","2028-02-29");
            value(s,"date","");
        }
        value("普通高等学校毕业证书\n学生林小禾，性别女，1999年6月出生，于2017年9月至2021年6月在本校学习，准予毕业。","date","");
        value("毕业证书\n1999年3月6日出生\n2024年6月毕业","date","2024-06");
        value("培训证书\n培训日期：2026年3月5日\n2026年4月2日颁发","date","2026-04-02");
        value("证书编号：2026-05-01-0123","date","");
        value("证书编号：2026-05-01-0123","number","2026-05-01-0123");
        value("证书编号：2026-05-01-0123\n签发日期：2024-03-09","date","2024-03-09");
        String dates="资格证书\n2020年10月发证\n2030年9月30日到期";
        value(dates,"date","2020-10");
        value(dates,"expires","2030-09-30");
        value("签发日期：\n2025年10月1日\n有效期止：\n2026年10月1日","expires","2026-10-01");
        value("培训证书\n培训时间：2025年5月","date","");
        value("资格证书\n发证日期：2026/02/29","date","");
        value("职业资格证书\n有效期止：2025-12-31\n签发日期：2026-12-01","expires","");
        value("职业资格证书\n有效期止：2025-12-31\n签发日期：2026-12-01","date","2026-12-01");
        value("签发日期：2022年4月15日\n有效期自2023年7月3日起至长期","date","2022-04-15");
        value("出生于2001年10月1日，毕业日期2022年6月","date","2022-06");
        value("资格证书\n有效期：2025-01-01至2030-01-01","date","");
        value("资格证书\n有效期：2025-01-01至2030-01-01","expires","2030-01-01");
        value("荣誉证书\n姓名：林小禾 学号：2026","holder","林小禾");
        value("职业资格证书\n姓名：江小青（女）","holder","江小青");
        value("证书编号：008521\n持证人：林小禾 颁发单位：示例学校","holder","林小禾");
        value("职业资格证书\n发证机构：测试协会 发证时间：2020-01-01","issuer","测试协会");
        value("证书\n授予单位：示例大学 证书编号：AB-1007","issuer","示例大学");
        value("奖状\n颁发单位：示例学校（实验校区）","issuer","示例学校（实验校区）");
        for(String word:new String[]{"PIANO2026","Techno2026","NOVEMBER 2026","Notice","piano.ABCDEF","Piano:2026"})
            value("课程证书\n"+word,"number","");
        for(String word:new String[]{"Certificate No. AB-0007","No：AB-0007","编号：AB-0007","NO AB-0007","No．AB-0007"})
            value(word,"number","AB-0007");
        value("No000123","number","000123");
        value("编号：NO001926","number","NO001926");
        value("编号：NORTH2025","number","NORTH2025");
        value("居民身份证\n出生日期：2000-01-01\n有效期限 2018.11.30-2028.11.30","date","");
        value("居民身份证\n出生日期：2000-01-01\n有效期限 2018.11.30-2028.11.30","expires","2028-11-30");
        value("职业资格证书\n发证日期：\n2024年12月13日","date","2024-12-13");
        String transcript="大学英语六级考试成绩报告单\n姓名：张小禾\n准考证号：0000123456789\n总分：568\n报告单编号：00882211\n2025年12月";
        value(transcript,"number","00882211");
        value(transcript,"score","568");
        value("大学英语四级考试成绩单\n准考证号：0000123456789","number","");
        value("职业资格证书\n证号：ABC-0077","number","ABC-0077");
        value("技能等级证书","grade","");
        value("全国计算机等级考试","grade","");
        value("普通话水平测试等级证书\n考试成绩：92.5分\n等级：一级乙等","grade","一级乙等");
        value("职业技能等级证书\n职业技能等级：三级（高级工）","grade","三级（高级工）");
        String school="学历证书\n姓名：李小青 毕业院校：虚构大学 专业：汉语言文学 毕业时间：2024年6月";
        value(school,"holder","李小青");
        value(school,"issuer","虚构大学");
        value(school,"major","汉语言文学");
        value(school,"date","2024-06");
        String degree="本科毕业证书\n学生林小禾，性别女，2000年8月5日生，于2018年9月至2022年6月在本校学习。\n2022年6月30日";
        value(degree,"date","2022-06-30");
        value(degree,"holder","林小禾");
        value("学士学位证书\n李小禾，女，2001年9月8日生。\n现授予学士学位。\n2024年6月26日","date","2024-06-26");
        value("毕业证书\n学生林小禾，2000年8月5日生","date","");
        value("职业资格证书\n有效期起始日期：2024年8月31日\n有效期截止日期：2028年9月1日","date","");
        value("职业资格证书\n有效期自：2024-05-23\n有效期至：2027-05-23","date","");
        value("资格证书\n有效期至：长期","indefinite","true");
        value("培训证书\n姓名 张三 获证日期 2024-03-01","holder","张三");
        value("荣誉证书\n姓名：林小禾 单位：示例中学\n颁发单位：虚构中学 日期：2026年5月1日","holder","林小禾");
        value("荣誉证书\n颁发单位：虚构中学 日期：2026年5月1日","issuer","虚构中学");
        value("毕业证书\n专业：生物化学与分子生物学 学制：3年 学历：硕士研究生","major","生物化学与分子生物学");
        value("结业证书\n课程学时：32","hours","32");
        value("荣誉证书\n荣获2026年5月校级运动会第一名\n学校\n2026年6月6日","date","2026-06-06");
        value("荣誉证书\n获奖时间：2026年5月\n2026年6月6日","date","2026-05");
        value("荣誉证书\n二〇二六年五月十六日","date","2026-05-16");
        value("结业证书\n二零二五年十二月三十一日","date","2025-12-31");
        value("学位证书\n一九九九年六月","date","1999-06");
        value("资格证书\n有效期至二○二八年二月二十九日","expires","2028-02-29");
        value("荣誉证书\n二〇二六年二月二十九日","date","");
        value("荣誉证书\n二〇二六年十月十日","date","2026-10-10");
        for(String label:new String[]{"身份证号","身份证号码","公民身份号码","身份证编号","证件号","证件编号","准考证号","准考证编号"}){
            String s="职业资格证书\n姓名：陈小青 "+label+"：000000000000000000";
            value(s,"holder","陈小青");
            value(s,"number","");
            value(s+"\n证书编号：J-0007","number","J-0007");
        }
        value("居民身份证\n姓名：王小禾 民族：汉","holder","王小禾");
        value("居民身份证\n公民身份号码：000000000000000000","number","000000000000000000");
        value("居民身份证\n身份证号码：000000000000000000","number","000000000000000000");
        value("机动车驾驶证\n姓名：王小禾 国籍：中国\n证号：ABC0010","holder","王小禾");
        value("机动车驾驶证\n证号：ABC0010","number","ABC0010");
        for(String label:new String[]{"身份证号","身份证号码","身份证编号","公民身份号码","准考证号","准考证编号","证件号码","证件编号","学号"}){
            String input="职业资格证书\n姓名：王小禾 "+label+"： No. 000000000000000000";
            value(input,"number","");
            value(input+"\nCertificate No. AB-0077","number","AB-0077");
            value(input+"\n证书号码：J-0007","number","J-0007");
        }
        value("职业技能证书\n身份证号：\nNo. 000000000000000000","number","");
        value("职业技能证书\n准考证号：Ｎｏ．００１２３４５６","number","");
        value("居民身份证\n身份证号：No. 000000000000000000","number","000000000000000000");
        value("职业资格证书\n证书号码：ＡＢ０００７","number","AB0007");
        value("职业资格证书\n职业资格证号码：0004321","number","0004321");
        value("大学英语考试成绩单\n报告单号码：C0000222","number","C0000222");
        value("大学英语四级考试成绩报告单\n准考证号：No. 0000001\nNo：C0003333","number","C0003333");
        for(String label:new String[]{"Student","ID","Candidate","Admission Ticket"}){
            value("职业技能证书\n"+label+" No. A0001234","number","");
            value("职业技能证书\n"+label+" No. A0001234\nCertificate No. M-1234","number","M-1234");
        }
        value("结业证书\n学员姓名林小禾","holder","林小禾");
        for(String next:new String[]{"学校","发证日期","有效期","授予日期","颁发日期","发证单位","获奖时间","测试日期","考试成绩"})
            value("证书\n姓名：叶小禾 "+next+"：示例","holder","叶小禾");
        String wide="大学英语六级考试成绩报告单\n姓名：张小禾 学校：虚构大学\n总分：５６８\n报告单编号：Ａ０００３５６７８\n２０２５年１２月";
        value(wide,"holder","张小禾");
        value(wide,"score","568");
        value(wide,"number","A00035678");
        value(wide,"date","2025-12");
        value("培训证书\n共计12.5学时","hours","12.5");
        value("结业证书\n学时：１０．５","hours","10.5");
        value("结业证书\n学时：10.5","hours","10.5");
        value("职业资格证书\n编号：A05678.","number","A05678");
        value("职业资格证书\n证书编号：M000042 / 签发日期 2026年3月16日","number","M000042");
        value("证书编号：H.005-AB/02","number","H.005-AB/02");
        value("证书编号："+new String(new char[45]).replace('\0','A'),"number","");
        String multi="职业资格证书\n姓名：\n周小青\n发证机构：\n云帆中心\n编号：\nQX10027";
        value(multi,"holder","周小青");value(multi,"issuer","云帆中心");value(multi,"number","QX10027");
        value("职业资格证书\n姓名：\n发证日期：2024年1月5日","holder","");
        value("证书编号\nA-000012\n获奖日期\n2025年11月11日","number","A-000012");
        value("学历证书\n专业名称：教育学 毕业院校：示例大学","major","教育学");
        value("普通话水平测试等级证书\n等级：二级甲等 成绩：88.7分","grade","二级甲等");
        value("普通话水平测试等级证书\n等级：二级甲等　测试日期：2024-02-29","grade","二级甲等");
        value("大学英语四级考试成绩报告单\n成绩：129.333分","score","");
        for(String skip:new String[]{"复审日期","报名日期","缴费日期","出生日期","入学日期","打印日期","查询日期"}){
            String s="职业资格证书\n有效期：2024-01-01 至 2027-06-01\n"+skip+"：2025-04-01";
            value(s,"date","");value(s,"expires","2027-06-01");
        }
        for(String stop:new String[]{"有效期结束日期","有效期终止日期","有效期结束时间","有效期限届满时间","有效期限终止日"}){
            String s="职业资格证书\n有效期开始日期：2020-01-01\n"+stop+"：2026-12-31";
            value(s,"date","");value(s,"expires","2026-12-31");
        }
        if(!failures.isEmpty())throw new AssertionError(failures.size()+"/"+count+" failed\n"+String.join("\n",failures));
        System.out.println("Field regression PASS "+count);
    }
}
