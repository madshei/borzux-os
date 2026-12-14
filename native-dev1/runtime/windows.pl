# A private X server per Debian session. Its root framebuffer is presented to
# Android, while each application remains a separate, unprivileged X11 client.
our ($xdir,$xserver,$xpainter,$xdisplay,$xheight);
our %xchildren;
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
    for my $pid ($xpainter, values %xchildren, $xserver){
        next unless $pid && waitpid($pid,1)==0;kill 'TERM',$pid;
    }
    %xchildren=();undef $xpainter;undef $xserver;undef $xdir;
}
sub x_start {
    my ($height)=@_;
    if(x_alive($xserver)&&x_alive($xpainter)){return}
    x_stop();
    require File::Temp;require POSIX;
    $xdir=File::Temp->newdir('/tmp/borzux-windows-XXXXXXXX');
    $xheight=$height;
    my ($num)=grep {!-e "/tmp/.X$_-lock" && !-S "/tmp/.X11-unix/X$_"} 85..115;
    die "No free X display" unless defined $num;
    $xdisplay=":$num";
    open my $random,'<:raw','/dev/urandom' or die "No randomness";
    read($random,my $key,16)==16 or die "No X cookie";close $random;
    local $ENV{XAUTHORITY}="$xdir/auth";
    open my $auth,'|-','xauth','-q','-f',$ENV{XAUTHORITY} or die "xauth unavailable";
    print $auth "add $xdisplay . ",unpack('H*',$key),"\n";close $auth or die "X authorization failed";
    $xserver=x_spawn('Xvfb',$xdisplay,'-screen','0',"480x${height}x24",'-nolisten','tcp','-auth',$ENV{XAUTHORITY},'-fbdir',"$xdir");
    local $ENV{DISPLAY}=$xdisplay;
    for(1..60){
        if(-e "$xdir/Xvfb_screen0" && -S "/tmp/.X11-unix/X$num" && system('xdotool','getdisplaygeometry')==0){
            $xpainter=fork();die "Cannot start display renderer" unless defined $xpainter;
            if(!$xpainter){x_paint("$xdir/Xvfb_screen0",$height);POSIX::_exit(1)}
            return;
        }
        last unless x_alive($xserver);select undef,undef,undef,.08;
    }
    x_stop();die "Xvfb failed to start";
}
sub x_id {
    my ($app)=@_;my $pid=$xchildren{$app} or return;
    open my $ids,'-|','xdotool','search','--onlyvisible','--pid',"$pid" or return;
    my @ids=grep {/^\d+$/} <$ids>;close $ids;
    if(!@ids){
        my $class=$app eq 'xterm'?'^XTerm$':'^Mousepad$';
        open my $fallback,'-|','xdotool','search','--onlyvisible','--class',$class or return;
        @ids=grep {/^\d+$/} <$fallback>;close $fallback;
    }
    chomp @ids;return $ids[-1];
}
sub x_command {
    my ($op,$hex,$page)=@_;
    my $arg=pack('H*',$hex);
    if($op eq 'xlaunch'){
        my ($app,$file)=split /\x00/,$arg,2;
        die "Unsupported X11 client" unless $app eq 'mousepad'||$app eq 'xterm';
        die "Invalid display height" unless $page>=800&&$page<=1120;
        die "Install $app first" unless -x "/usr/bin/$app";
        my @args=$app eq 'mousepad'?('--disable-server'):();
        if(defined $file && length $file){
            die "Unsupported document" unless $app eq 'mousepad';
            my $path=home_target($file);die "Select a readable text file up to 1 MiB" unless -f $path && -r $path && -s $path<=1048576 && (-z $path || -T $path);
            push @args,$path;
        }
        x_start($page);local $ENV{DISPLAY}=$xdisplay;local $ENV{XAUTHORITY}="$xdir/auth";
        if(!x_alive($xchildren{$app})){
            $xchildren{$app}=x_spawn("/usr/bin/$app",@args);
        }elsif(@args>1){
            die "Close the current Mousepad window before opening another document";
        }
        for(1..70){
            if(my $win=x_id($app)){
                system('xdotool','windowsize',$win,480,$xheight,'windowmove',$win,0,0,'windowraise',$win,'windowfocus',$win)==0 or die "Cannot focus window";
                return {window=>$app};
            }
            last unless x_alive($xchildren{$app});select undef,undef,undef,.1;
        }
        die "$app did not open a window";
    }
    die "No active X11 session" unless $xdir&&$xserver;
    local $ENV{DISPLAY}=$xdisplay;local $ENV{XAUTHORITY}="$xdir/auth";
    if($op eq 'xtap'){
        die "Invalid location" unless $arg=~/^(\d+),(\d+)$/ && $1<480 && $2<$xheight;
        system('xdotool','mousemove',$1,$2,'click','1')==0 or die "Pointer unavailable";
    }elsif($op eq 'xkey'){
        die "Invalid input" if length($arg)>192 || $arg=~/[^\x20-\x7e\n\t\x08\x01\x03\x13\x1a\x1b\x18\x0f]/;
        my %keys=("\n"=>'Return',"\t"=>'Tab',"\x08"=>'BackSpace',"\x1b"=>'Escape',"\x01"=>'ctrl+a',"\x03"=>'ctrl+c',"\x13"=>'ctrl+s',"\x1a"=>'ctrl+z',"\x18"=>'ctrl+x',"\x0f"=>'ctrl+o');
        for my $part ($arg=~/([\x20-\x7e]+|.)/gs){
            my @op=$keys{$part}?('key',$keys{$part}):('type','--clearmodifiers','--',$part);
            system('xdotool',@op)==0 or die "Keyboard unavailable";
        }
    }elsif($op eq 'xclose'){
        die "Unknown window" unless exists $xchildren{$arg};
        my $win=x_id($arg);system('xdotool','windowclose',$win) if $win;
    }
    my @open=sort grep {x_alive($xchildren{$_})} keys %xchildren;
    x_stop() unless @open;
    return {windows=>\@open};
}

1;
