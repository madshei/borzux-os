    protected int cellX(float x) {
        return Math.max(0, Math.min(mColumns-1,(int)(x/mCharacterWidth)+mLeftColumn));
    }
    protected int cellY(float y) {
        return mTopRow+Math.max(0,Math.min(mVisibleRows-1,(int)((y-mTopOfScreenMargin)/mCharacterHeight)));
    }
    protected android.graphics.Rect cellRect(int x,int y) {
        int left=(int)((x-mLeftColumn)*mCharacterWidth);
        int top=(y-mTopRow)*mCharacterHeight+mTopOfScreenMargin;
        return new android.graphics.Rect(left,top,left+(int)Math.ceil(mCharacterWidth),top+mCharacterHeight);
    }
    protected String cellText(int x,int y){return mEmulator.getSelectedText(x,y,x,y);}
    protected void selectCells(int a,int b,int c,int d){
        mSelX1=a;mSelY1=b;mSelX2=c;mSelY2=d;invalidate();
    }
