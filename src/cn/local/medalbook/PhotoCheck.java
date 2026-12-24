package cn.local.medalbook;
import org.json.*;

// Heuristics only. Never reject a photo or delete a possibly matching record.
final class PhotoCheck {
    static void inspect(int[] rgb,int w,int h,JSONObject result)throws Exception{
        if(w<24||h<24){result.put("quality","图片尺寸太小，请检查文字是否清晰");return;}
        int[] gray=new int[w*h];
        for(int i=0;i<gray.length;i++){
            int a=rgb[i];gray[i]=((a>>16&255)*77+(a>>8&255)*150+(a&255)*29)>>8;
        }
        int edges=0,glare=0,contrast=0,clip=0;
        double detail=0;
        for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
            int i=y*w+x,l=gray[i];
            int d=4*l-gray[i-1]-gray[i+1]-gray[i-w]-gray[i+w];detail+=(double)d*d;
            if(l>251)glare++;
            if(l<130)contrast++;
            if(Math.abs(gray[i+1]-gray[i-1])+Math.abs(gray[i+w]-gray[i-w])>100){
                edges++;
                if(x<4||x>w-5||y<4||y>h-5)clip++;
            }
        }
        StringBuilder note=new StringBuilder();
        if(Math.max(w,h)<470||detail/gray.length<65||edges<gray.length/160)note.append("可能偏糊，请放大核对小字。");
        if(glare>gray.length*.28&&contrast<gray.length*.025)note.append("亮区较多，请检查反光。");
        if(clip>Math.min(w,h)/3)note.append("边缘有内容，请检查四角。");
        if(note.length()>0)result.put("quality",note.toString());
        StringBuilder bits=new StringBuilder();int dark=0;
        for(int y=0;y<8;y++){
            int last=0;
            for(int x=0;x<9;x++){
                long sum=0,n=0;
                for(int v=y*h/8;v<(y+1)*h/8;v++)for(int u=x*w/9;u<(x+1)*w/9;u++){sum+=gray[v*w+u];n++;}
                int mean=(int)(sum/n);
                if(x>0){bits.append(last>mean?'1':'0');if(last>mean)dark++;}
                last=mean;
            }
        }
        if(dark>8&&dark<56)result.put("finger",bits.toString());
    }
}
