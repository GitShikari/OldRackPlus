package com.oldrack;

import android.graphics.*;
import android.view.*;
import android.content.Context;
import java.util.function.IntConsumer;

final class PageView extends View {
    private Bitmap page;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private float zoom=1, x,y;
    private boolean multi;
    private final GestureDetector gestures;
    private final ScaleGestureDetector pinch;

    PageView(Context context, IntConsumer turn, Runnable controls) {
        super(context);
        setBackgroundColor(Color.BLACK);
        pinch = new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector d) {
                scale(zoom*d.getScaleFactor(),d.getFocusX(),d.getFocusY());
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        gestures = new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            public boolean onDown(MotionEvent e) { return true; }
            public boolean onDoubleTap(MotionEvent e) {
                scale(zoom>1 ? 1 : 2.7f,e.getX(),e.getY());
                return true;
            }
            public boolean onSingleTapConfirmed(MotionEvent e) { controls.run(); return true; }
            public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy) {
                if (!pinch.isInProgress()) { x-=dx; y-=dy; constrain(); }
                return true;
            }
            public boolean onFling(MotionEvent a,MotionEvent b,float vx,float vy) {
                if (a!=null && !multi && zoom==1 && Math.abs(vx)>Math.abs(vy)
                        && Math.abs(b.getX()-a.getX())>getWidth()*.08) turn.accept(vx<0?1:-1);
                return true;
            }
        });
    }
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked()==MotionEvent.ACTION_DOWN) multi=false;
        if (e.getPointerCount()>1) multi=true;
        pinch.onTouchEvent(e);
        gestures.onTouchEvent(e);
        return true;
    }
    void show(Bitmap b) { page=b; zoom=1; x=y=0; invalidate(); }
    private void scale(float value,float fx,float fy) {
        float next=Math.max(1,Math.min(6,value)), ratio=next/zoom;
        x=x*ratio+(fx-getWidth()/2f)*(1-ratio);
        y=y*ratio+(fy-getHeight()/2f)*(1-ratio);
        zoom=next;
        constrain();
    }
    private float factor() {
        return zoom*Math.min((float)getWidth()/page.getWidth(),(float)getHeight()/page.getHeight());
    }
    private void constrain() {
        if (page==null) return;
        float mx=Math.max(0,(page.getWidth()*factor()-getWidth())/2);
        float my=Math.max(0,(page.getHeight()*factor()-getHeight())/2);
        x=Math.max(-mx,Math.min(mx,x)); y=Math.max(-my,Math.min(my,y));
        invalidate();
    }
    protected void onSizeChanged(int w,int h,int oldW,int oldH) { constrain(); }
    protected void onDraw(Canvas c) {
        if (page==null) return;
        c.translate(getWidth()/2f+x,getHeight()/2f+y);
        c.scale(factor(),factor());
        c.drawBitmap(page,-page.getWidth()/2f,-page.getHeight()/2f,paint);
    }
}
