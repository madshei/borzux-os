# A private X server per Debian session. Its root framebuffer is presented to
# Android, while each application remains a separate, unprivileged X11 client.
our ($xdir,$xserver,$xpainter,$xdisplay,$xheight);
our ($xwm,$xbus);
sub entry_command {
    return ('/usr/bin/python3','-c',<<'PYTHON');
BORZUX_GIO_SOURCE
PYTHON
}
sub desktop_entries {
    return [] unless -x '/usr/bin/python3';
    open my $reader,'-|',entry_command(),'list' or die "Desktop inventory unavailable";
    local $/;my $json=<$reader>;return [] unless close $reader;
    return JSON::PP->new->decode($json);
}
sub window_list {
    open my $reader,'-|','wmctrl','-l' or die "Window manager unavailable";
    my @windows;
    while(<$reader>){
        if(/^(0x[0-9a-f]+)\s+-?\d+\s+\S+\s*(.*?)\s*$/i){
            my ($id,$title)=($1,$2);require Encode;
            push @windows,{id=>$id,title=>Encode::decode('UTF-8',$title)};
        }
    }
    close $reader or die "Window inventory unavailable";
    return \@windows;
}
sub x_spawn {
    my $pid=fork();die "Cannot fork X11 process" unless defined $pid;
    if(!$pid){exec @_ or POSIX::_exit(127)}
    return $pid;
}
sub x_alive {
    my ($pid)=@_;return $pid && waitpid($pid,1)==0;
}
sub x_paint {
    my ($source,$height)=@_;
    open my $src,'<:raw',$source or return;
    read($src,my $hdr,100)==100 or return;
    my @h=unpack('N25',$hdr);
    return unless $h[1]==7 && $h[4]==480 && $h[5]==$height && $h[7]==0 && $h[11]==32 && $h[12]==1920;
    my $offset=$h[0]+12*$h[19];
    open my $out,'>:raw','/dev/fb0' or return;
    my $last='';
    while(1){
        sysseek($src,$offset,0) or last;
        my $length=1920*$height;
        last unless sysread($src,my $pixels,$length)==$length;
        if($pixels ne $last){
            sysseek($out,0,0) or last;
            my $pos=0;while($pos<$length){my $n=syswrite($out,$pixels,$length-$pos,$pos);return unless $n;$pos+=$n}
            $last=$pixels;
        }
        select undef,undef,undef,.12;
    }
}
sub x_stop {
    for my $pid ($xpainter, $xwm,$xbus, $xserver){
        next unless $pid && waitpid($pid,1)==0;kill 'TERM',$pid;
    }
    undef $xwm;undef $xbus;undef $xpainter;undef $xserver;undef $xdir;
}
sub x_start {
    my ($height)=@_;
    if(x_alive($xserver)&&x_alive($xpainter)&&x_alive($xwm)&&x_alive($xbus)){return}
    x_stop();
    require File::Temp;require POSIX;
    $xdir=File::Temp->newdir('/tmp/borzux-windows-XXXXXXXX');
    $xheight=$height;
    my $num=85;
    $xdisplay=$ENV{DISPLAY};
    die "Invalid session environment" unless defined $xdisplay && $xdisplay eq ":$num" && -d $ENV{BX_SESSION_DIR};
    open my $random,'<:raw','/dev/urandom' or die "No randomness";
    read($random,my $key,16)==16 or die "No X cookie";close $random;
    local $ENV{XAUTHORITY}="$ENV{BX_SESSION_DIR}/auth";
    open my $auth,'|-','xauth','-q','-f',$ENV{XAUTHORITY} or die "xauth unavailable";
    print $auth "add $xdisplay . ",unpack('H*',$key),"\n";close $auth or die "X authorization failed";
    $xserver=x_spawn('Xvfb',$xdisplay,'-screen','0',"480x${height}x24",'-noreset','-nolisten','tcp','-auth',$ENV{XAUTHORITY},'-fbdir',"$xdir");
    local $ENV{DISPLAY}=$xdisplay;
    for(1..60){
        if(-e "$xdir/Xvfb_screen0" && -S "/tmp/.X11-unix/X$num" && system('xdotool','getdisplaygeometry')==0){
            $xpainter=fork();die "Cannot start display renderer" unless defined $xpainter;
            if(!$xpainter){x_paint("$xdir/Xvfb_screen0",$height);POSIX::_exit(1)}
            $xbus=x_spawn('dbus-daemon','--session','--nofork','--nopidfile',"--address=$ENV{DBUS_SESSION_BUS_ADDRESS}");
            $xwm=x_spawn('openbox','--sm-disable');
            for(1..80){
                return if -S "$ENV{BX_SESSION_DIR}/bus" && system('wmctrl','-m')==0;
                select undef,undef,undef,.1;
            }
            x_stop();die "Session services unavailable";
        }
        last unless x_alive($xserver);select undef,undef,undef,.08;
    }
    x_stop();die "Xvfb failed to start";
}
sub x_command {
    my ($op,$hex,$page)=@_;
    my $arg=pack('H*',$hex);
    if($op eq 'xsession'){
        die "Invalid display height" unless $page>=800 && $page<=1120;
        x_start($page);return {launched=>1};
    }
    if($op eq 'xlaunch'){
        my ($entry,$file)=split /\x00/,$arg,2;
        die "Invalid display height" unless $page>=800 && $page<=1120;
        x_start($page);
        my @cmd=(entry_command(),'launch','--',$entry);
        if(defined $file){
            my $path=home_target($file);
            die "Document unavailable" unless -f $path && -r $path;
            push @cmd,$path;
        }
        system(@cmd)==0 or die "Desktop entry launch failed";
        return {launched=>1};
    }
    return {windows=>[]} if $op eq 'xlist' && !$xserver;
    die "No active X11 session" unless $xserver;
    if($op eq 'xtap'){
        die "Invalid location" unless $arg=~/^(\d+),(\d+)$/ && $1<480 && $2<$xheight;
        system('xdotool','mousemove',$1,$2,'click','1')==0 or die "Pointer unavailable";
    }elsif($op eq 'xstroke'){
        die "Unknown key" unless $arg=~/\A(?:ctrl\+)?(?:alt\+)?(?:shift\+)?(?:[a-z0-9]|F(?:[1-9]|1[0-2])|Left|Right|Up|Down|Tab|Escape|Return|Delete|BackSpace|Home|End|Page_Up|Page_Down)\z/;
        system('xdotool','key','--clearmodifiers',$arg)==0 or die "Key unavailable";
    }elsif($op eq 'xkey'){
        require Encode;
        die "Input too long" if length($arg)>1800;
        $arg=Encode::decode('UTF-8',$arg,Encode::FB_CROAK());
        die "Invalid input" if $arg=~/[\x00\x02\x04-\x07\x0b-\x0e\x10-\x12\x14-\x17\x19\x1c-\x1f\x7f]/;
        my %keys=("\n"=>'Return',"\t"=>'Tab',"\x08"=>'BackSpace',"\x1b"=>'Escape',"\x01"=>'ctrl+a',"\x03"=>'ctrl+c',"\x13"=>'ctrl+s',"\x1a"=>'ctrl+z',"\x18"=>'ctrl+x',"\x0f"=>'ctrl+o');
        for my $part ($arg=~/([^\x00-\x1f]+|.)/gs){
            my @op=$keys{$part}?('key',$keys{$part}):('type','--clearmodifiers','--',Encode::encode('UTF-8',$part));
            system('xdotool',@op)==0 or die "Keyboard unavailable";
        }
    }elsif($op eq 'xclose'){
        die "Unknown window" unless grep {$_->{id} eq $arg} @{window_list()};
        system('wmctrl','-ic',$arg)==0 or die "Window close request failed";
    }elsif($op eq 'xcopy'){
        open my $reader,'-|','timeout','2','xclip','-selection','clipboard','-o','-target','UTF8_STRING' or die "Clipboard unavailable";
        local $/;my $bytes='';read($reader,$bytes,16385);
        close $reader or die "No text clipboard available";
        die "Selection exceeds 16 KiB" if length($bytes)>16384;
        require Encode;return {clipboard=>Encode::decode('UTF-8',$bytes,Encode::FB_CROAK())};
    }elsif($op eq 'xfocus'){
        die "Unknown window" unless grep {$_->{id} eq $arg} @{window_list()};
        system('wmctrl','-ia',$arg)==0 or die "Window activation failed";
    }
    return $op eq 'xlist'?{windows=>window_list()}:{done=>1};
}

1;
