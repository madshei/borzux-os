"""Generate layered ribbon wallpaper and refracting glass surfaces at build time."""
import numpy as np
from PIL import Image, ImageFilter, ImageColor

def rgb(a):
    return Image.fromarray(np.uint8(np.clip(a,0,255)))

def wallpaper():
    y,x=np.mgrid[:800,:480].astype('f')
    sky=np.zeros((800,480,3),'f')+[8,16,35]
    def glow(cx,cy,w,h,c):
        sky[:]+=np.exp(-(((x-cx)/w)**2+((y-cy)/h)**2))[...,None]*c
    glow(465,100,260,235,[65,45,144])
    glow(30,405,240,230,[0,88,133])
    glow(400,663,255,190,[88,29,100])
    for mid,amp,phase,shade,edge in [
        (245,147,1.3,[23,68,185],[128,222,255]),
        (384,174,2.1,[11,142,201],[97,252,239]),
        (570,132,-1.7,[71,36,178],[183,142,255]),
        (655,90,-1.1,[129,43,123],[255,157,189])]:
        z=y-mid-amp*np.sin(x/170+phase)
        body=np.exp(-np.abs(z)/77)*np.clip(z/3+.5,0,1)
        rim=np.exp(-np.abs(z)/13)*.45 + np.exp(-np.abs(z)/3.1)*.54
        sky[:]=sky*(1-.64*body[...,None])+body[...,None]*shade+rim[...,None]*edge
    sky*=1-.44*np.exp(-((y-643)/32)**2)[...,None]-.39*np.exp(-((y-164)/33)**2)[...,None]
    fade=np.clip(np.minimum(y,799-y)/105,0,1)
    return rgb([8,16,35]+(sky-[8,16,35])*fade[...,None])

def glass(im,box,r,tint,opacity=.44,blur=6,shine=1):
    x0,y0,x1,y1=box
    margin=14
    l,t=max(0,x0-margin),max(0,y0-margin)
    h,w=(y1-y0)/2,(x1-x0)/2
    b=min(im.height,y1+margin)
    a=min(im.width,x1+margin)
    base=im.crop((l,t,a,b))
    y,x=np.mgrid[t:b,l:a].astype('f')
    u,v=x-x0-w,y-y0-h
    p,q=np.abs(u)-w+r,np.abs(v)-h+r
    depth=r-np.hypot(np.maximum(p,0),np.maximum(q,0))-np.minimum(np.maximum(p,q),0)
    dy,dx=np.gradient(depth)
    bend=np.exp(-np.maximum(depth,0)/6)*min(12,r*.45)
    sx=np.clip(np.rint(x-l+dx*bend),0,a-l-1).astype(int)
    sy=np.clip(np.rint(y-t+dy*bend),0,b-t-1).astype(int)
    ref=np.asarray(base.filter(ImageFilter.GaussianBlur(blur)))[sy,sx]
    surface=ref*(1-opacity)+np.array(ImageColor.getrgb(tint))*opacity
    light=np.clip((dy+dx*.6)*.8,-1,1)
    refl=shine*(.13*(1-v/h)**3/8+.17*np.exp(-np.abs(depth-3)/4)
          +(.25+.49*np.abs(light))*np.clip(1.42-np.abs(depth-.52),0,1))
    surface+=(255-surface)*np.clip(refl[...,None],0,.94)
    shadow=np.asarray(base)*(1-.33*np.exp(-np.abs(depth+2)/6)[...,None])
    mask=np.clip((depth+1.05)/2.1,0,1)[...,None]
    im.paste(rgb(shadow*(1-mask)+surface*mask),(l,t))
