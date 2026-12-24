package cn.local.medalbook;
import ai.onnxruntime.*;
import java.nio.*;
import java.util.*;

// Text detection and CTC decoding share the same Java code on Android and in tests.
final class ReaderEngine implements AutoCloseable {
    private final OrtEnvironment env;
    private final OrtSession detect,read;
    private final String[] labels;
    interface Model {byte[] load(String name)throws Exception;}
    ReaderEngine(Model source)throws Exception{
        env=OrtEnvironment.getEnvironment();
        try(OrtSession.SessionOptions o=new OrtSession.SessionOptions()){
            o.setIntraOpNumThreads(2);o.setInterOpNumThreads(1);
            o.setMemoryPatternOptimization(false);o.setCPUArenaAllocator(false);
            detect=env.createSession(source.load("det.onnx"),o);
            read=env.createSession(source.load("rec.onnx"),o);
        }
        String dict=new String(source.load("characters.txt"),java.nio.charset.StandardCharsets.UTF_8);
        labels=("\n"+dict+"\n ").split("\n",-1);
    }
    public void close()throws OrtException{detect.close();read.close();}
    private static final class Box{
        int l,t,r,b;
        Box(int l,int t,int r,int b){this.l=l;this.t=t;this.r=r;this.b=b;}
    }
    private static float[] resize(int[] px,int w,int h,Box b,int tw,int th,int stride){
        float[] out=new float[3*stride*th];
        double sx=(double)(b.r-b.l)/tw,sy=(double)(b.b-b.t)/th;
        int plane=stride*th;
        for(int j=0;j<th;j++){
            double y=Math.max(0,b.t+(j+.5)*sy-.5);
            int y0=(int)y,y1=Math.min(y0+1,h-1);
            float fy=(float)y-y0;
            for(int i=0;i<tw;i++){
                double x=Math.max(0,b.l+(i+.5)*sx-.5);
                int x0=(int)x,x1=Math.min(x0+1,w-1);
                float fx=(float)x-x0;
                int a=px[y0*w+x0],c=px[y0*w+x1],d=px[y1*w+x0],e=px[y1*w+x1];
                for(int k=0;k<3;k++){
                    int s=k*8;
                    float up=((a>>s)&255)*(1-fx)+((c>>s)&255)*fx;
                    float dn=((d>>s)&255)*(1-fx)+((e>>s)&255)*fx;
                    out[k*plane+j*stride+i]=(up*(1-fy)+dn*fy)/127.5f-1;
                }
            }
        }
        return out;
    }
    private float[] run(OrtSession session,float[] input,int w,int h)throws Exception{
        try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(input),new long[]{1,3,h,w});
            OrtSession.Result result=session.run(Collections.singletonMap(session.getInputNames().iterator().next(),t))){
            FloatBuffer out=((OnnxTensor)result.get(0)).getFloatBuffer();
            float[] a=new float[out.remaining()];out.get(a);return a;
        }
    }
    private ArrayList<Box> boxes(float[] prob,int w,int h,int ow,int oh){
        int[] q=new int[w*h];
        ArrayList<Box> boxes=new ArrayList<>();
        for(int k=0;k<w*h&&boxes.size()<130;k++){
            if(prob[k]<0.35f)continue;
            int l=k%w,r=l,t=k/w,b=t,n=1;
            float sum=prob[k];q[0]=k;prob[k]=0;
            for(int i=0;i<n;i++){
                int x=q[i]%w,y=q[i]/w;l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y);
                for(int yy=Math.max(0,y-1);yy<=Math.min(h-1,y+1);yy++)
                    for(int xx=Math.max(0,x-1);xx<=Math.min(w-1,x+1);xx++){
                        int off=yy*w+xx;
                        if(prob[off]>.3f){sum+=prob[off];q[n++]=off;prob[off]=0;}
                    }
            }
            if(n<12||r-l<3||b-t<3||sum/n<.49f)continue;
            int pad=Math.max(3,(int)Math.round(.63*(b-t+1)));
            boxes.add(new Box(Math.max(0,(l-pad)*ow/w),Math.max(0,(t-pad)*oh/h),
                    Math.min(ow,(r+pad+1)*ow/w),Math.min(oh,(b+pad+1)*oh/h)));
        }
        boxes.sort(Comparator.comparingInt(a->a.t+a.b));
        for(int i=0;i<boxes.size();){
            Box first=boxes.get(i);int j=i+1;
            while(j<boxes.size()&&Math.abs(boxes.get(j).t+boxes.get(j).b-first.t-first.b)<(first.b-first.t)*.85)j++;
            boxes.subList(i,j).sort(Comparator.comparingInt(a->a.l));i=j;
        }
        return boxes;
    }
    String scan(int[] pixels,int width,int height)throws Exception{
        double factor=Math.min(1.5,1024.0/Math.max(width,height));
        int w=32*Math.max(1,(int)Math.round(width*factor/32)),h=32*Math.max(1,(int)Math.round(height*factor/32));
        float[] scores=run(detect,resize(pixels,width,height,new Box(0,0,width,height),w,h,w),w,h);
        if(scores.length!=w*h)throw new IllegalStateException();
        List<Box> lines=boxes(scores,w,h,width,height);
        StringBuilder text=new StringBuilder();int lastY=-10000;
        for(Box line:lines){
            int rw=Math.min(1280,Math.max(24,(int)Math.ceil(48.0*(line.r-line.l)/(line.b-line.t))));
            int stride=Math.max(320,(rw+7)/8*8);
            float[] p=run(read,resize(pixels,width,height,line,rw,48,stride),stride,48);
            if(p.length%labels.length!=0)throw new IllegalStateException("dictionary "+labels.length+" output "+p.length);
            int previous=-1,n=0;
            float score=0;
            StringBuilder part=new StringBuilder();
            for(int start=0;start<p.length;start+=labels.length){
                int best=0;
                for(int j=1;j<labels.length;j++)if(p[start+j]>p[start+best])best=j;
                if(best>0&&best!=previous){part.append(labels[best]);score+=p[start+best];n++;}
                previous=best;
            }
            if(n>0&&score/n>.53f){
                int y=(line.t+line.b)/2;
                if(text.length()>0)text.append(Math.abs(y-lastY)<(line.b-line.t)*.42?' ':'\n');
                text.append(part.toString().trim());lastY=y;
            }
        }
        return text.toString().trim();
    }
}
