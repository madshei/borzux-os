# Executed as the logged-in user on a private local display, never as root.
use strict;
use warnings;
$|=1;
die "Unprivileged X11 session required" unless $>;
my ($dir,$app,$fbfd,$padfd,$height,$file)=@ARGV;
die "Unknown X11 app" unless $app=~/^(xterm|mousepad|xcalc|nano|vim)$/;
die "Invalid display height" unless $height>=800 && $height<=1120;
my ($w,$h)=(480,$height-80);
my $size=$w*$h*4;
open my $fb,'>&=',$fbfd or die "fb0: $!";
open my $tablet,'<&=',$padfd or die "tablet: $!";
sub read_exact {
    my ($fd,$bytes)=@_;
    my $out='';
    while(length($out)<$bytes){
        my $n=sysread($fd,$out,$bytes-length($out),length($out));
        die "X11 incomplete frame" unless $n;
    }
    return $out;
}
sub stop_child {
    my $id=shift;
    return unless $id && waitpid($id,1)==0;
    kill 'TERM',$id;
    for(1..40){return if waitpid($id,1)!=0;select undef,undef,undef,.05}
    kill 'KILL',$id;waitpid($id,0);
}
my ($server,$pid);
END {local $?;stop_child($pid);stop_child($server)}
local $SIG{TERM}=local $SIG{INT}=sub{die "X11 stopped\n"};
# Seed a private authority file before opening the local X socket.
umask 0077;
$ENV{DISPLAY}=':'.(100+$$%800);
$ENV{XAUTHORITY}="$dir/auth";
open my $random,'<','/dev/urandom' or die "No entropy";
my $cookie=unpack('H*',read_exact($random,16));
close $random;
open my $auth,'|-','/usr/bin/xauth','-q','-f',$ENV{XAUTHORITY} or die "xauth: $!";
print $auth "add $ENV{DISPLAY} . $cookie\n";
close $auth or die "X11 authorization failed";
undef $cookie;
pipe(my $ready,my $notify) or die "X11 pipe: $!";
$server=fork();
die "fork: $!" unless defined $server;
if(!$server){
    close $ready;
    open STDOUT,'>&',$notify or die "display channel: $!";
    close $notify;
    exec '/usr/bin/Xvfb',$ENV{DISPLAY},'-screen','0',"480x${h}x24",'-fbdir',$dir,
         '-displayfd','1','-auth',$ENV{XAUTHORITY},'-nolisten','tcp','-noreset','-extension','GLX'
         or die "Xvfb: $!";
}
close $notify;
my $readybits='';vec($readybits,fileno($ready),1)=1;
die "Xvfb startup timeout" unless select($readybits,undef,undef,40)>0;
my $display=<$ready>;
die "Xvfb startup failed" unless defined($display) && $display=~/^\d+$/;
close $ready;
print "X11 server ready\n";
open my $src,'<',"$dir/Xvfb_screen0" or die "X11 frame file: $!";
my @hdr=unpack('N25',read_exact($src,100));
my $offset=$hdr[0]+12*$hdr[19];
die "Unexpected XWD header: @hdr" unless $hdr[1]==7 && $hdr[2]==2 &&
    $hdr[4]==$w && $hdr[5]==$h && $hdr[7]==0 && $hdr[11]==32 &&
    $hdr[12]==$w*4 && $hdr[14]==0xff0000 && $hdr[15]==0xff00 && $hdr[16]==255
    && $offset>=100 && $offset+$size<=-s $src;
my @cmd=('/usr/bin/xcalc','-geometry','478x'.($h-2).'+0+0','-bw','0',
    '-xrm','*font: 9x15','-xrm','*international: false');
my $terminal=$app=~/^(xterm|nano|vim)$/;
if($terminal){
    @cmd=('/usr/bin/xterm','-fn','9x15','-bg','#0a1125','-fg','#d7ecff',
         '-geometry','52x'.int(($h-8)/15).'+0+0','-e');
    if($app eq 'xterm'){push @cmd,qw(/bin/bash --noprofile --norc)}
    else{push @cmd,"/usr/bin/$app"}
}elsif($app eq 'mousepad'){
    $ENV{GDK_BACKEND}='x11';
    $ENV{GSETTINGS_BACKEND}='memory';
    $ENV{NO_AT_BRIDGE}=1;
    @cmd=('/usr/bin/mousepad','--disable-server');
    push @cmd,'--',$file if defined $file;
}
$pid=fork();
die "fork: $!" unless defined $pid;
if(!$pid){
    $server=0;exec @cmd or die "X11 app: $!";
}
print "X11 starting $app\n";
my ($x,$y,$last,$started,$count)=(0,0,'',time,0);
my $mask='';vec($mask,fileno($tablet),1)=1;
my ($kbd,$ctrl,$shift);
my %keys=(1=>'Escape',14=>'BackSpace',15=>'Tab',28=>'Return',57=>'space',
    12=>'minus',13=>'equal',26=>'bracketleft',27=>'bracketright',39=>'semicolon',
    40=>'apostrophe',41=>'grave',43=>'backslash',51=>'comma',52=>'period',53=>'slash');
@keys{2..11}=split //,'1234567890';
@keys{16..25}=split //,'qwertyuiop';
@keys{30..38}=split //,'asdfghjkl';
@keys{44..50}=split //,'zxcvbnm';
if($app ne 'xcalc'){
    my $window;
    my $class=$terminal?'xterm':$app;
    for(1..90){
        open my $list,'-|','/usr/bin/xdotool','search','--onlyvisible','--class',"^$class\$" or die "Window lookup: $!";
        my @ids=<$list>;close $list;
        if(@ids){chomp($window=$ids[-1]);last}
        if(waitpid($pid,1)!=0){$pid=0;die "X11 $app startup failed ($?)"}
        select undef,undef,undef,.23;
    }
    die "No $app window" unless defined($window) && $window=~/^\d+$/;
    system('/usr/bin/xdotool','windowmove',$window,'0','0','windowsize',$window,$w,$h,
        'windowfocus',$window)==0 or die "X11 window focus failed";
    open $kbd,'<','/dev/input/event0' or die "Keyboard: $!";
    vec($mask,fileno($kbd),1)=1;
    print "X11 input ready $app\n";
}
sub send_keys {
    return unless @_;
    system('/usr/bin/xdotool','key','--delay','8',@_)==0 or die "Key delivery failed";
    print "X11 key batch delivered\n";
}
my $refresh=1;
while(1){
    if(waitpid($pid,1)!=0){$pid=0;die "X11 client exited ($?)" unless $count;last}
    if($refresh){
        sysseek($src,$offset,0) or die "X11 read seek: $!";
        my $pixels=read_exact($src,$size);
        if($pixels ne $last && ($count || $pixels =~ /[^\0]/)){
            sysseek($fb,0,0) or die "X11 output seek: $!";
            for(my $i=0;$i<$size;){
                my $n=syswrite($fb,$pixels,$size-$i,$i);
                die "X11 output failed: $!" unless $n;
                $i+=$n;
            }
            $last=$pixels;
            print "X11 first frame\n" unless $count++;
        }
        die "X11 no pixels" if !$count && time-$started>60;
    }
    my $fds=$mask;
    my $available=select($fds,undef,undef,.14);
    die "tablet wait: $!" if $available<0;
    $refresh=!$available;
    next unless $available;
    if($kbd && vec($fds,fileno($kbd),1)){
        my $batch;
        sysread($kbd,$batch,24*128) or die "Keyboard unavailable";
        my @out;
        for(my $i=0;$i+24<=length($batch);$i+=24){
            my ($t,$k,$v)=unpack('x16 v v l<',substr($batch,$i,24));
            next unless $t==1;
            if($k==42){$shift=$v;next}
            if($k==29){$ctrl=$v;next}
            push @out,($ctrl?'ctrl+':'').($shift?'shift+':'').$keys{$k} if $v==1 && exists $keys{$k};
        }
        send_keys(@out);
        $refresh=1;
        next;
    }
    my ($type,$code,$v)=unpack('x16 v v l<',read_exact($tablet,24));
    $x=int($v*480/32768) if $type==3 && $code==0;
    $y=int($v*$height/32768) if $type==3 && $code==1;
    next unless $type==1 && $code==272 && $v==1;
    if($y>=$h){
        if($x>=334){
            if($app eq 'mousepad'){send_keys('ctrl+q')}
            elsif($app eq 'nano'){send_keys('ctrl+x')}
            elsif($app eq 'vim'){send_keys('Escape','colon','q','Return')}
            else{last}
        }
        next;
    }
    # Use one XTEST connection for motion, button down and button up.
    system('/usr/bin/xdotool','mousemove',$x,$y,'click','1')==0 or die "X11 click failed";
    print "X11 pointer delivered\n";
    $refresh=1;
}
print "X11 returning\n";
