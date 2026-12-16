sub home_target {
    my $hex=shift//'';
    die "Invalid path" unless $hex=~/\A(?:[a-f0-9]{2})*\z/;
    my $rel=pack('H*',$hex);
    my $path=$ENV{HOME};
    for my $name(split '/',$rel){
        die "Invalid home entry" if $name eq '' || $name=~/^[.]|[\x00-\x1f]/;
        $path.="/$name";
        die "Symbolic links are omitted" if -l $path;
    }
    return $path;
}
sub proc_line {
    my $path=shift;open my $f,'<',$path or return '';my $s=<$f>//'';chomp $s;return $s;
}
sub guest_metrics {
    my %m;
    if(open my $f,'<','/proc/meminfo'){while(<$f>){$m{$1}=0+$2 if /^(MemTotal|MemAvailable|Cached|SwapTotal|SwapFree):\s+(\d+)/}}
    my $load=proc_line('/proc/loadavg');my $cpu=proc_line('/proc/stat');
    my @j=split /\s+/,$cpu;shift @j;my $total=0;$total+=$_ for @j[0..7];
    my $net='';my $netbytes=0;
    if(open my $f,'<','/proc/net/dev'){while(<$f>){if(/^\s*eth0:\s*(.*)/){my @n=split /\s+/,$1;$netbytes=$n[0]+$n[8];$net="RX $n[0] B   ·   TX $n[8] B";last}}}
    my $disk='';my $disk_percent=-1;
    if(open my $f,'-|','df','-hP','/data'){my @lines=<$f>;my @n=split /\s+/,$lines[-1]//'';$disk="$n[2] used of $n[1]  ·  $n[3] available" if @n>=6;$disk_percent=0+$1 if @n>=6 && $n[4]=~/^(\d+)%$/}
    my @procs;
    for my $p(glob '/proc/[0-9]*/status'){
        open my $f,'<',$p or next;my($pid,$name,$rss);
        while(<$f>){$name=$1 if /^Name:\s*(\S+)/;$pid=$1 if /^Pid:\s*(\d+)/;$rss=$1 if /^VmRSS:\s*(\d+)/}
        push @procs,[$name,$pid,0+$rss] if defined $rss;
    }
    @procs=sort {$b->[2]<=>$a->[2]} @procs;splice(@procs,8) if @procs>8;
    my @io=split ' ',proc_line('/sys/block/wdb/stat');
    return {netBytes=>$netbytes,diskBytes=>(($io[2]//0)+($io[6]//0))*512,cpuTotal=>$total,cpuIdle=>($j[3]//0)+($j[4]//0),load=>$load,
        memory=>\%m,diskPercent=>$disk_percent,disk=>$disk,net=>$net,processes=>\@procs,kernel=>proc_line('/proc/sys/kernel/osrelease')};
}
# Both workers inherit a private /tmp directory, so the UI can read a bounded
# progress snapshot without touching the console or locking the APT worker.
our $desktop_log_dir;
sub apt_output {
    my (@cmd)=@_;my $out='';
    my $pid=open my $reader,'-|';die "APT unavailable" unless defined $pid;
    unless($pid){open STDERR,'>&',\*STDOUT;exec @cmd or POSIX::_exit(127)}
    while(<$reader>){
        $out=substr($out.$_,-4096);
        if(defined $desktop_log_dir){
            my $tmp="$desktop_log_dir/log.new";
            if(open my $f,'>',$tmp){print $f $out;close $f;rename $tmp,"$desktop_log_dir/log";}
        }
    }
    my $ok=close $reader;return ($ok,$out);
}
sub package_states {
    my @names=@_;
    open my $f,'-|','dpkg-query','-W','-f=${Package}\t${Status}\n','--',@names or die "Package database unavailable";
    my %state;
    while(<$f>){chomp;my ($name,$status)=split /\t/,$_,2;$state{$name}=$status}
    close $f;
    die "Package query failed" if $? && $? != 256;
    return %state;
}
sub launcher_result {
    require JSON::PP;
    my ($action,$arg,$page)=@_;
    my @pkg=qw(PACKAGES); my @exe=qw(BINARIES);
    my $result={};
    eval {
        if($action eq 'progress'){
            if(defined $desktop_log_dir && open my $f,'<',"$desktop_log_dir/log"){local $/;$result->{log}=<$f>}
        }elsif($action eq 'metrics'){$result=guest_metrics()}elsif($action=~/^x(?:launch|tap|key|close|focus|list)$/){
            $result=x_command($action,$arg,$page);
        }elsif($action eq 'apps'){
            my %state=package_states(@pkg);
            $result->{installed}=[map {($state{$_}//'') eq 'install ok installed'?1:0} @pkg];
            $result->{states}=[map {$state{$_}//'unknown'} @pkg];
            $result->{entries}=desktop_entries();
            $result->{xready}=(grep {!-x "/usr/bin/$_"} qw(Xvfb xauth xdotool wmctrl openbox dbus-daemon))?0:1;
        }elsif($action eq 'files'){
            my $dir=home_target($arg);
            opendir my $dh,$dir or die "Folder unavailable";
            my @entry=sort grep {!/^[.]|[\x00-\x1f]/ && !-l "$dir/$_" && (-d "$dir/$_" || -f "$dir/$_")} readdir $dh;
            my $size=24;
            $page=0 unless defined $page && $page=~/^\d+$/ && $page*$size<@entry;
            my $end=($page+1)*$size-1;$end=$#entry if $end>$#entry;
            $result->{page}=0+$page;$result->{total}=scalar @entry;
            $result->{items}=[map {[unpack('H*',$entry[$_]),-d "$dir/$entry[$_]"?1:0]} $page*$size..$end];
        }elsif($action eq 'plan'||$action eq 'install'){
            if(defined $arg && $arg=~/^a([0-9a-f]+)$/){
                my ($id,$secret)=split /\0/,pack('H*',$1),2;
                die "Invalid authorization" unless defined $secret && $secret!~/[\x00\r\n]/ && length($secret)<=512;
                open my $verify,'|-','sudo','-S','-p','','-v' or die "sudo unavailable";
                {local $SIG{PIPE}='IGNORE';print $verify $secret,"\n";}
                my $ok=close $verify;$secret='';$arg=$id;
                return {authorize=>1,retry=>1} unless $ok;
            }
            die "Invalid package" unless defined $arg && $arg=~/^\d+$/ && $arg<@pkg;
            my @want=($pkg[$arg]);my @gui=qw(GUI_FLAGS);
            push @want,qw(xvfb xauth xdotool x11-apps xfonts-base openbox wmctrl python3-gi dbus-daemon) if $gui[$arg];
            local $ENV{LC_ALL}='C';
            if($action eq 'plan'){
                print "Updating Debian package lists...\n";
                my ($ok,$out)=apt_output(qw(sudo -n apt-get update));
                return {authorize=>1} if !$ok && $out=~/password is required/i;
                die "APT update failed: ".substr($out,-300) unless $ok;
                open my $f,'-|',qw(sudo -n apt-get --assume-no --no-install-recommends install),@want or die "APT unavailable";
                my @summary;$out='';
                while(<$f>){$out.=$_;push @summary,$_ if /^(Need to get|After this operation|Space needed:|Download size:|\d+ upgraded,)/}
                close $f;
                die "Cannot plan installation: ".substr($out,-300) unless @summary || $out=~/already the newest/;
                $result->{plan}=join('',@summary)||'Already installed';
            }else{
                my ($ok,$out)=apt_output(qw(sudo -n apt-get -o APT::Status-Fd=1 -y --no-install-recommends install),@want);
                return {authorize=>1} if !$ok && $out=~/password is required/i;
                die "Installation stopped: ".substr($out,-300) unless $ok;
                my %state=package_states(@want);
                die "Package configuration incomplete" if grep {($state{$_}//'') ne 'install ok installed'} @want;
                $result->{done}=1;
            }
        }else{die "Unknown action"}
        1;
    }or $result={error=>substr("$@",0,400)};
    return $result;
}
sub launcher {
    my $result=launcher_result(@_);
    print "\nBXDESK ",unpack('H*',JSON::PP->new->ascii->encode($result)),"\n";
}

# Read commands from the volatile guest control disk. Neither worker inherits
# the console's stdin, output, or foreground process group.
sub desktop_worker {
    my ($disk,$slot)=@_;
    my $base=32*$slot;
    my $last=0;
    require JSON::PP;
    while(1){
        select undef,undef,undef,0.65;
        open my $reader,'-|','dd',"if=$disk",'iflag=direct','bs=4096',"skip=$base",'count=1','status=none' or die "control disk: $!";
        my $line=<$reader>//'';close $reader;
        next unless $line=~/^(\d+) (apps|files|plan|install|progress|metrics|xlaunch|xtap|xkey|xclose|xfocus|xlist) ([a-f0-9]+|-) (\d+)\n/;
        my ($id,$op,$arg,$page)=($1,$2,$3,$4);
        next if $id==$last || ($op=~/^(plan|install)$/?1:0)!=$slot;
        $last=$id;
        my $result=eval{launcher_result($op,$arg eq '-'?'':$arg,$page)};
        $result={error=>'Desktop operation failed'} unless ref $result eq 'HASH';
        my $bytes=JSON::PP->new->ascii->encode($result);
        $bytes='{"error":"Reply exceeds desktop limit"}' if length($bytes)>30*4096;
        for my $record ([$base+2,$bytes],[$base+1,"$id ".length($bytes)."\n"]){
            my ($at,$buf)=@$record;
            open my $out,'|-','dd',"of=$disk",'oflag=direct','iflag=fullblock','bs=4096',"seek=$at",'conv=notrunc','status=none' or die "control output: $!";
            print $out $buf, "\0"x((-length($buf))%4096);
            close $out or die "control write failed";
        }
    }
}
sub start_desktop_workers {
    my $disk='/dev/wdd';
    return unless -b $disk;
    system('sudo','-n','chown',"$>",$disk)==0 or die "Desktop device unavailable";
    require File::Temp;
    $desktop_log_dir=File::Temp->newdir('/tmp/bx-package-XXXXXXXX',CLEANUP=>0);
    for my $slot(0,1){
        my $pid=fork();die "Desktop fork: $!" unless defined $pid;
        next if $pid;
        require POSIX;POSIX::setsid();
        close DATA;
        open STDIN,'<','/dev/null' or POSIX::_exit(1);
        open STDOUT,'>','/dev/null' or POSIX::_exit(1);
        open STDERR,'>&',\*STDOUT or POSIX::_exit(1);
        desktop_worker($disk,$slot);POSIX::_exit(0);
    }
}

1;
