"""Build the read-only guest desktop disk. No downloaded artwork."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import sys,math
root=Path(__file__).parent
apps=[row.split('\t') for row in (root/'apps.tsv').read_text().splitlines()]
assert len(apps)>=117 and len({a[1] for a in apps})==len(apps)
import re
assert all(re.fullmatch('[A-Za-z0-9.+-]+',v) for app in apps for v in app[1:3])
disk=bytearray((root/'desktop.pl').read_text().replace('__DATA__',(root/'shell.pl').read_text()+'\n'+(root/'transactions.pl').read_text()+'\n'+(root/'launcher.pl').read_text()+'\n'+(root/'windows.pl').read_text()+'\n__DATA__').replace('BORZUX_GIO_SOURCE',(root/'desktop-entries.py').read_text()).replace('PACKAGES',' '.join(a[1] for a in apps)).replace('GUI_FLAGS',' '.join('1' if a[6]=='gui' else '0' for a in apps)).replace('BINARIES',' '.join(a[2] for a in apps)).encode())
archive=Path(sys.argv[2]).read_bytes() if len(sys.argv)>2 else b''
disk.extend(len(archive).to_bytes(4,'little')+archive)
def font(size,kind=''):
    return ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans'+kind+'.ttf',size)
from glass import glass,wallpaper
mono=font(19,'Mono')
for c in range(32,127):
    glyph=Image.new('L',(12,25))
    ImageDraw.Draw(glyph).text((0,0),chr(c),font=mono,fill=255)
    disk.extend(glyph.tobytes())
wall=wallpaper()
wall.save(Path(sys.argv[1]).with_name('aurora.png'))
for page,title in enumerate(['System','Apps','Home files','Accounts','App details','App details']):
    im=wall.copy()
    d=ImageDraw.Draw(im,'RGBA')
    def text(x,y,s,size,b=False,color='white',anchor='la'):
        d.text((x,y),s,font=font(size,'-Bold' if b else ''),fill=color,anchor=anchor)
    for i in range(3):
        d.rounded_rectangle((34+9*i,38-i*4,39+9*i,53-i*4),3,fill=['#abf9ff','white','#cfbcff'][i])
    text(70,32,'B O R Z U X',17,True)
    text(30,86,title,48,True)
    text(33,154,['Debian   /   Machine overview','12 essentials   ·   ↓  Available to install','Browse folders   /   Edit in Mousepad','*  Current Linux session','Debian packages   /   arm64','Debian packages   /   arm64'][page],19)
    glass(im,(20,204,460,614),38,'#07152f',.55 if page!=1 else .36,12,.85)
    if page==0:
        glass(im,(43,532,437,592),30,'#155ab0',.67,4)
    if page==2:
        for i,name in enumerate(['Up','Previous','Next']):
            x=94+i*146
            glass(im,(x-65,535,x+65,592),26,'#155ab0',.63,4)
            text(x,563,name,17,True,'white','mm')
    if page==5:
        glass(im,(43,532,437,592),30,'#155ab0',.67,4)
    if page==1:
        for j,(name,pkg,exe,color,kind) in enumerate(a[:5] for a in apps[:12]):
            x=84+104*(j%4)
            y=264+130*(j//4)
            glass(im,(x-32,y-32,x+32,y+32),20,color,.81,4,1.15)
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
    text(240,634,'Tap a folder or a small text file' if page==2 else 'Tap an icon for details' if page==1 else 'Tap Apps to go back' if page>=4 else 'Tap a tab to refresh',16,False,'#ccedff','ma')
    glass(im,(6,679,474,780),44,'#122347',.44,9)
    active=1 if page>=4 else page
    for i,name in enumerate(['System','Apps','Files','Users','Terminal']):
        x=54+i*93
        if i==active:glass(im,(x-41,687,x+41,772),36,'#98e6ff',.26,3,1.23)
        col='#baf5ff' if i==active else 'white'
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
        text(x,734,name,15,False,col,'ma')
    disk.extend(im.tobytes('raw','BGRX'))
for sym,color in [('↓','#afe5ff'),('✓','#81ffcb')]:
    icon=Image.new('RGBA',(26,26))
    dc=ImageDraw.Draw(icon)
    dc.ellipse((1,1,24,24),fill=color)
    dc.text((13,12),sym,font=font(17,'-Bold'),fill='#0a1c38',anchor='mm')
    disk.extend(icon.tobytes('raw','BGRA'))
for title in ['Calculator','XTerm','Mousepad','Nano','Vim']:
    bar=wall.crop((0,720,480,800))
    glass(bar,(334,10,470,70),28,'#192956',.73,5)
    if title!='Calculator':glass(bar,(166,10,322,70),28,'#155ab0',.67,4)
    d=ImageDraw.Draw(bar)
    d.text((16 if title=='Calculator' else 88,40),title,font=font(19 if title=='Calculator' else 13,'-Bold'),fill='white',anchor='lm')
    if title!='Calculator':d.text((244,40),'Keyboard',font=font(18,'-Bold'),fill='white',anchor='mm')
    d.text((402,40),'Close   ×',font=font(19,'-Bold'),fill='white',anchor='mm')
    disk.extend(bar.tobytes('raw','BGRX'))
script=(root/'x11.pl').read_bytes()
disk.extend(len(script).to_bytes(4,'little'))
disk.extend(script)
disk.extend(bytes(-len(disk)%4096))
Path(sys.argv[1]).write_bytes(disk)
