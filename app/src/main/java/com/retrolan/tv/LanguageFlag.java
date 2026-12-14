// SPDX-License-Identifier: GPL-2.0-or-later
package com.retrolan.tv;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** Draws small flags on KitKat, which need not have a flag-emoji font. */
final class LanguageFlag extends Drawable {
    private final AppLanguage language;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    LanguageFlag(AppLanguage language) { this.language = language; }

    private void rect(Canvas c, int color, float l, float t, float r, float b) {
        p.setColor(color); c.drawRect(l,t,r,b,p);
    }
    private void circle(Canvas c,int color,float x,float y,float r) {
        p.setColor(color); c.drawCircle(x,y,r,p);
    }
    private void star(Canvas c, int color, float x, float y, float outer, float inner, int rays, float turn) {
        Path path=new Path();
        for(int i=0;i<rays*2;i++) {
            double a=turn+i*Math.PI/rays;
            float radius=(i&1)==0?outer:inner;
            float px=x+(float)Math.cos(a)*radius, py=y+(float)Math.sin(a)*radius;
            if(i==0)path.moveTo(px,py);else path.lineTo(px,py);
        }
        path.close();p.setColor(color);c.drawPath(path,p);
    }
    @Override public void draw(Canvas c) {
        Rect b=getBounds();
        c.save();
        c.translate(b.left,b.top);c.scale(b.width()/30f,b.height()/20f);
        final int white=0xfff7f7f7, red=0xffd92735, blue=0xff134990;
        rect(c,white,0,0,30,20);
        if(language==null) {
            rect(c,0xff244541,0,0,30,20);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(0.85f);p.setColor(white);
            c.drawCircle(15,10,7,p);c.drawOval(new RectF(11.5f,3,18.5f,17),p);
            c.drawLine(8.2f,10,21.8f,10,p);p.setStyle(Paint.Style.FILL);
        } else switch(language) {
            case EN:
                for(int i=0;i<13;i+=2)rect(c,0xffb83249,0,i*20/13f,30,(i+1)*20/13f);
                rect(c,0xff263f74,0,0,12,10.8f);
                for(int y=0;y<4;y++)for(int x=0;x<5;x++)circle(c,white,1.2f+x*2.4f,1.4f+y*2.65f,.48f);
                break;
            case ZH_CN:
                rect(c,0xffdf2626,0,0,30,20);
                star(c,0xffffdb40,5,5,3,1.17f,5,(float)-Math.PI/2);
                for(int i=0;i<4;i++) {
                    float[] xs={10,12,12,10}, ys={2,4,7,9};
                    star(c,0xffffdb40,xs[i],ys[i],1,.39f,5,(float)Math.atan2(5-ys[i],5-xs[i]));
                }
                break;
            case ZH_TW:
                rect(c,0xffdf233a,0,0,30,20);
                rect(c,0xff143881,0,0,15,10);
                star(c,white,7.5f,5,3.7f,2.55f,12,(float)-Math.PI/2);
                circle(c,0xff143881,7.5f,5,2.48f);
                circle(c,white,7.5f,5,2.17f);
                break;
            case JA: circle(c,0xffba1543,15,10,5.8f); break;
            case KO:
                c.save();c.rotate(25,15,10);
                circle(c,blue,15,10,5.2f);p.setColor(red);
                c.drawArc(new RectF(9.8f,4.8f,20.2f,15.2f),180,180,true,p);
                circle(c,red,12.4f,10,2.6f);circle(c,blue,17.6f,10,2.6f);
                c.restore();
                trigram(c,6,5,-52,0);trigram(c,24,15,-52,7);
                trigram(c,24,5,52,5);trigram(c,6,15,52,2);
                break;
        }
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.55f);p.setColor(0xff556873);
        c.drawRect(.28f,.28f,29.72f,19.72f,p);p.setStyle(Paint.Style.FILL);
        c.restore();
    }
    private void trigram(Canvas c,float x,float y,float angle,int breaks) {
        c.save();c.translate(x,y);c.rotate(angle);
        for(int i=0;i<3;i++){float t=-2f+i*1.5f;
            if((breaks&(1<<i))==0) rect(c,0xff20232b,-2.3f,t,2.3f,t+.85f);
            else{rect(c,0xff20232b,-2.3f,t,-.35f,t+.85f);rect(c,0xff20232b,.35f,t,2.3f,t+.85f);}
        }
        c.restore();
    }
    @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
