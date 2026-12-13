use strict;
use warnings;
die "Run as your Linux account\n" unless $>;
# kwfb is exclusive. Pass the original descriptors across xvfb-run rather
# than opening a second framebuffer and racing the desktop for its tablet.
my ($fb,$pad);
{
local $^F=32;
open $fb,'>','/dev/fb0' or die "fb0: $!";
open $pad,'<','/dev/input/event2' or die "tablet: $!";
}
sub block {
    my ($n)=@_; my $s='';
    while(length($s)<$n){ read(DATA,$s,$n-length($s),length($s)) or die "Incomplete desktop image" }
    return $s;
}
my $font=block(95*12*25);
my @pages=map {block(480*800*4)} 1..6;
my @badges=(block(2704),block(2704));
my $bar=block(480*80*4);
my $bridge=block(unpack('V',block(4)));
my @xpkgs=qw(xvfb xauth xdotool x11-apps xfonts-base);
my $xready=!grep { !-x "/usr/bin/$_" } qw(Xvfb xvfb-run xauth xdotool xcalc);
my $xerror=0;
sub launch_x {
    require File::Temp;
    my $tmp=File::Temp->newdir('/tmp/bx-x11-XXXXXXXX');
    my $dir="$tmp";
    open my $script,'>',"$dir/bridge.pl" or die "X11 session: $!";
    print $script $bridge;
    close $script or die "X11 write: $!";
    sysseek($fb,0,0) or die "fb seek: $!";
    my $blank=("\0" x (480*720*4)).$bar;
    syswrite($fb,$blank)==length($blank) or die "fb write: $!";
    print "X11 opening private display\n";
    my $rc=system('/usr/bin/xvfb-run','-a','-e','/dev/stderr','-s',
        "-screen 0 480x720x24 -fbdir $dir -nolisten tcp -noreset -extension GLX",
        '/usr/bin/perl',"$dir/bridge.pl",$dir,'xcalc',fileno($fb),fileno($pad));
    $xerror=$rc!=0;
    print "X11 closed status=$rc\n";
}
my @pkg=qw(PACKAGES);
my @exe=qw(BINARIES);
my @installed=map { -x "/usr/bin/$_" ? 1:0 } @exe;
my $selected;
my $online=-e '/sys/class/net/eth0';
my $current=0;
my $frame;
sub label {
    my ($x,$y,$s)=@_;
    $s=substr($s,0,29).'...' if length($s)>32;
    $s=~s/[^ -~]/?/g;
    for my $ch(split //,$s){
        my $glyph=(ord($ch)-32)*300;
        # Blend the glyph mask over the pane without an opaque text rectangle.
        for my $i(0..24){
            for my $j(0..11){
                my $a=ord(substr($font,$glyph+$i*12+$j,1));
                next unless $a;
                my $k=(($y+$i)*480+$x+$j)*4;
                substr($frame,$k,3)=pack('C3',map {$_+int((255-$_)*$a/255)} unpack('C3',substr($frame,$k,3)));
            }
        }
        $x+=12;
    }
}
sub firstline {
    open my $f,'<',shift or return '-';
    my $s=<$f>;chomp $s;return $s;
}
sub draw {
    my ($page)=@_;
    $current=$page; $frame=$pages[$page];
    $frame=$pages[5] if $page==4 && !$installed[$selected] && $online;
    my @rows;
    if(!$page){
        my $ram=firstline('/proc/meminfo'); $ram=~s/\D//g;
        @rows=('Debian '.firstline('/etc/debian_version').'   /   arm64',
            'Kernel   '.firstline('/proc/sys/kernel/osrelease'),
            'CPUs     '.firstline('/sys/devices/system/cpu/online'),
            'Memory   '.int($ram/1024).' MiB',
            'User     '.getpwuid($>),'Home     '.$ENV{HOME},
            $xerror?'X11 failed - check Terminal':'Host     '.firstline('/proc/sys/kernel/hostname'),
            $xready?'Open X11 Calculator':$online?'Set up X11 Calculator':'X11 needs network for setup');
    }elsif($page==1){
        for my $i(0..11){
            my $x=100+104*($i%4);
            my $y=226+130*int($i/4);
            for my $r(0..25){
                for my $j(0..25){
                    my $pixel=substr($badges[$installed[$i]],104*$r+4*$j,4);
                    substr($frame,(($y+$r)*480+$x+$j)*4,4)=$pixel if ord(substr($pixel,3,1));
                }
            }
        }
    }elsif($page==4){
        @rows=($pkg[$selected],$installed[$selected]?'Installed':'Not installed',
            $selected<2?'Needs a full terminal':'Needs a window server',
            'Launch support pending');
        unless($installed[$selected]){
            push @rows,'','Confirm in Terminal to install.','',
                $online?'Install in Terminal':'Enable network before boot';
        }
    }elsif($page==2){
        opendir my $dh,$ENV{HOME} or die "$!";
        @rows=sort grep {!/^\./} readdir $dh;
        @rows=map {(-d "$ENV{HOME}/$_" ? '+  ':'   ').$_} @rows;
        @rows=('No visible files') unless @rows;
    }else{
        setpwent();
        while(my @u=getpwent()){
            next if $u[2]<1000 || $u[2]>=60000 || $u[8]=~m{/(false|nologin)$};
            push @rows,($u[2]==$>?'* ':'  ').$u[0].'   uid '.$u[2];
        }
        endpwent();
    }
    @rows=(@rows[0..6],'+ '.(@rows-7).' more in Terminal') if @rows>8;
    for my $i(0..$#rows){label($page==0 && $i==7 ? 240-length($rows[$i])*6 : $page==4 && $i==7 && $online ? 126:48,237+45*$i,$rows[$i])}
    sysseek($fb,0,0) or die "seek: $!";
    for(my $i=0;$i<length $frame;){
        $i+=syswrite($fb,$frame,length($frame)-$i,$i) || die "draw: $!";
    }
    print "Borzux desktop page $page\n";
}
$|=1;
draw(0);
my ($x,$y)=(0,0);
while(1){
    my $event;sysread($pad,$event,24)==24 or last;
    my ($type,$code,$v)=unpack('x16 v v l<',$event);
    $x=int($v*480/32768) if $type==3 && $code==0;
    $y=int($v*800/32768) if $type==3 && $code==1;
    next unless $type==1 && $code==272 && $v==1;
    if($current==0 && $y>=532 && $y<=592 && $x>=43 && $x<=437){
        if($xready){eval{launch_x()};if($@){warn $@;$xerror=1}draw(0)}
        elsif($online){
            close $fb;close $pad;
            open STDIN,'<','/dev/tty' or die "No interactive terminal";
            print "Install @xpkgs from Debian? Type yes to update APT and install: ";
            my $answer=<STDIN>;
            if(defined $answer && $answer eq "yes\n"){
                system('sudo','-n','apt-get','update')==0 or die "APT update failed";
                system('sudo','-n','apt-get','install','--no-install-recommends',@xpkgs)==0 or die "Installation stopped";
                print "Reopen Desktop and tap Open X11 Calculator.\n";
            }
            last;
        }
    }elsif($y>=674 && $y<=782){
        my $tab=int($x/96);
        last if $tab==4;
        draw($tab);
    }elsif($current==1 && $x>=32 && $x<448 && $y>=212 && $y<602){
        $selected=int(($y-212)/130)*4+int(($x-32)/104);
        draw(4);
    }elsif($current==4 && !$installed[$selected] && $online && $y>=530 && $y<602 && $x>=43 && $x<438){
        close $fb; close $pad;
        open STDIN,'<','/dev/tty' or die "No interactive terminal";
        print "Install $pkg[$selected]? Type yes to update APT and install: ";
        my $answer=<STDIN>;
        if(defined $answer && $answer eq "yes\n"){
            system('sudo','-n','apt-get','update')==0 or die "APT update failed";
            system('sudo','-n','apt-get','install',$pkg[$selected])==0 or die "Installation stopped";
        }
        last;
    }
}
close $fb if defined fileno($fb);
close $pad if defined fileno($pad);
print "Desktop closed\n";
__DATA__
