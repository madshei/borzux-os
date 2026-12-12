"""Build the read-only guest desktop disk. No downloaded artwork."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import sys,math
root=Path(__file__).parent
apps=[row.split('\t') for row in (root/'apps.tsv').read_text().splitlines()]
assert len(apps)==12 and len({a[1] for a in apps})==12
import re
assert all(re.fullmatch('[a-z0-9-]+',v) for app in apps for v in app[1:3])
disk=bytearray((root/'desktop.pl').read_text().replace('PACKAGES',' '.join(a[1] for a in apps)).replace('BINARIES',' '.join(a[2] for a in apps)).encode())
def font(size,kind=''):
    return ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans'+kind+'.ttf',size)
ink='#14233a'
mono=font(19,'Mono')
for c in range(32,127):
    glyph=Image.new('RGB',(12,25),ink)
    ImageDraw.Draw(glyph).text((0,0),chr(c),font=mono,fill='#ebf5ff')
    disk.extend(glyph.tobytes('raw','BGRX'))
wall=Image.new('RGB',(480,800),'#090f27')
d=ImageDraw.Draw(wall)
for x,y,r,color in [(470,40,300,'#344ab5'),(80,460,255,'#096d90'),(430,740,190,'#563699')]:
    d.ellipse((x-r,y-r,x+r,y+r),fill=color)
wall=wall.filter(ImageFilter.GaussianBlur(85))
d=ImageDraw.Draw(wall,'RGBA')
for i in range(90):
    d.line([(x,140+5*i+103*math.sin(x/135+i*.026)) for x in range(480)],fill=(130,231,255,36),width=1)
for page,title in enumerate(['System','Apps','Home files','Accounts','App details']):
    im=wall.copy()
    d=ImageDraw.Draw(im,'RGBA')
    def panel(box,r,fill):
        d.rounded_rectangle(box,r,fill,outline=(215,246,255,119),width=1)
    def text(x,y,s,size,b=False,color='white',anchor='la'):
        d.text((x,y),s,font=font(size,'-Bold' if b else ''),fill=color,anchor=anchor)
    text(32,34,'B O R Z U X',19,True)
    text(446,35,'DEV  6 + 5',16,False,'#c7ebff','ra')
    text(30,93,title,45,True)
    text(33,158,['Debian  /  Machine overview','12 essentials   /   ↓  Available to install','Visible items in your home folder','*  Current Linux session','Debian packages   /   arm64'][page],19)
    panel((22,208,458,614),32,ink)
    if page==1:
        for j,(name,pkg,exe,color,kind) in enumerate(apps):
            x=84+104*(j%4)
            y=264+130*(j//4)
            panel((x-30,y-30,x+30,y+30),17,color)
            if kind=='editor':
                d.rounded_rectangle((x-13,y-17,x+13,y+17),4,outline='white',width=2)
                for k in (-8,0,8):d.line((x-7,y+k,x+7,y+k),fill='white',width=2)
            elif kind=='globe':
                for w in (16,7):d.ellipse((x-w,y-16,x+w,y+16),outline='white',width=2)
                d.line((x-16,y,x+16,y),fill='white',width=2)
            elif kind=='folder':
                d.rounded_rectangle((x-18,y-9,x+18,y+13),4,fill='white')
                d.rectangle((x-15,y-13,x-4,y-8),fill='white')
            elif kind=='cone':
                d.polygon([(x-14,y+16),(x,y-18),(x+14,y+16)],fill='white')
                d.line((x-10,y+5,x+10,y+5),fill=color,width=4)
            elif kind=='play':
                d.polygon([(x-9,y-14),(x+15,y),(x-9,y+14)],fill='white')
            elif kind=='zip':
                for k in range(7):d.rectangle((x-6+6*(k%2),y-17+k*5,x+6*(k%2),y-13+k*5),fill='white')
            else:text(x,y-18,'♫' if kind=='music' else kind,26,True,'white','ma')
            text(x,y+39,name,16,False,'white','ma')
    text(240,634,'Tap an icon for details' if page==1 else 'Tap Apps to go back' if page==4 else 'Tap a tab to refresh',16,False,'#ccedff','ma')
    panel((10,681,470,776),42,(12,25,48,180))
    for i,name in enumerate(['System','Apps','Files','Users','Terminal']):
        x=48+i*96
        if i==(1 if page==4 else page):panel((x-37,689,x+37,768),34,(137,223,252,65))
        col='#baf5ff' if i==page else 'white'
        if i==0:
            d.rounded_rectangle((x-13,702,x+13,720),4,outline=col,width=2)
            d.line((x-8,725,x+8,725),fill=col,width=2)
        elif i==1:
            for a in (-12,2):
                for b in (701,715):d.rounded_rectangle((x+a,b,x+a+10,b+10),3,fill=col)
        elif i==2:
            d.rounded_rectangle((x-14,705,x+14,724),4,outline=col,width=2)
            d.line((x-11,702,x-2,702),fill=col,width=3)
        elif i==3:
            d.ellipse((x-6,700,x+6,712),outline=col,width=2)
            d.arc((x-13,715,x+13,734),180,360,fill=col,width=2)
        else:text(x,694,'>_',23,True,col,'ma')
        text(x,736,name,16,False,col,'ma')
    disk.extend(im.tobytes('raw','BGRX'))
for sym,color in [('↓','#afe5ff'),('✓','#81ffcb')]:
    icon=Image.new('RGB',(26,26),ink)
    dc=ImageDraw.Draw(icon)
    dc.ellipse((1,1,24,24),fill=color)
    dc.text((13,12),sym,font=font(17,'-Bold'),fill=ink,anchor='mm')
    disk.extend(icon.tobytes('raw','BGRX'))
disk.extend(bytes(-len(disk)%4096))
Path(sys.argv[1]).write_bytes(disk)
