package com.example.smartshopping;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import java.util.List;

/** Small canvas plot of DEMO-ONLY price history and a synthetic target line. */
public final class DemoPriceChart extends View {
    private final List<Integer> prices;private final int target;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    DemoPriceChart(Context ctx,List<Integer> prices,int target){super(ctx);this.prices=prices;this.target=target;
        setMinimumHeight((int)(175*getResources().getDisplayMetrics().density));}
    @Override protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),(int)(185*getResources().getDisplayMetrics().density));}
    @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);
        float d=getResources().getDisplayMetrics().density, left=16*d,right=getWidth()-16*d,top=15*d,bottom=getHeight()-28*d;
        if(prices==null||prices.isEmpty())return;
        int low=Math.max(1,target),high=target;for(int v:prices){low=Math.min(low,v);high=Math.max(high,v);}
        int padding=Math.max(10,(high-low)/6);low=Math.max(0,low-padding);high+=padding;
        float scale=Math.max(1,high-low);
        paint.setStrokeWidth(1*d);paint.setColor(Color.rgb(210,222,237));
        for(int i=0;i<=3;i++){float y=top+(bottom-top)*i/3;canvas.drawLine(left,y,right,y,paint);}
        float yt=bottom-(target-low)/scale*(bottom-top);
        paint.setColor(Color.rgb(210,125,55));paint.setStrokeWidth(2*d);canvas.drawLine(left,yt,right,yt,paint);
        paint.setColor(Color.rgb(38,106,190));paint.setStrokeWidth(2.7f*d);
        for(int i=1;i<prices.size();i++){
            float x1=left+(right-left)*(i-1)/Math.max(1,prices.size()-1),x2=left+(right-left)*i/Math.max(1,prices.size()-1);
            float y1=bottom-(prices.get(i-1)-low)/scale*(bottom-top),y2=bottom-(prices.get(i)-low)/scale*(bottom-top);
            canvas.drawLine(x1,y1,x2,y2,paint);
        }
        paint.setTextSize(11*d);paint.setColor(Color.DKGRAY);
        canvas.drawText("가상 최고 "+high+"원",left,11*d,paint);
        canvas.drawText("주황선 = 가상 목표가",left,bottom+18*d,paint);
    }
}
