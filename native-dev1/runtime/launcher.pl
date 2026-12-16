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
our (%process_ticks,$previous_cpu_total);
sub guest_metrics {
    my %m;
    if(open my $f,'<','/proc/meminfo'){while(<$f>){$m{$1}=0+$2 if /^(MemTotal|MemAvailable|Cached|SwapTotal|SwapFree):\s+(\d+)/}}
    my $load=proc_line('/proc/loadavg');my $cpu=proc_line('/proc/stat');
    my @j=split /\s+/,$cpu;shift @j;my $total=0;$total+=$_ for @j[0..7];
    my $net='';my $netbytes=0;
    if(open my $f,'<','/proc/net/dev'){while(<$f>){if(/^\s*eth0:\s*(.*)/){my @n=split /\s+/,$1;$netbytes=$n[0]+$n[8];$net="RX $n[0] B   ·   TX $n[8] B";last}}}
    my $disk='';my $disk_percent=-1;
    if(open my $f,'-|','df','-hP','/data'){my @lines=<$f>;my @n=split /\s+/,$lines[-1]//'';$disk="$n[2] used of $n[1]  ·  $n[3] available" if @n>=6;$disk_percent=0+$1 if @n>=6 && $n[4]=~/^(\d+)%$/}
    my (@procs,@cpu_rows,%current_ticks);
    my $delta=$total-($previous_cpu_total//$total);
    my $cpu_count=0;
    if(open my $f,'<','/proc/stat'){while(<$f>){$cpu_count++ if /^cpu\d+ /}}
    for my $stat(glob '/proc/[0-9]*/stat'){
        my $line=proc_line($stat);
        next unless $line=~/^(\d+) \((.*)\) (.*)$/;
        my ($pid,$name,$rest)=($1,$2,$3);
        my @fields=split / /,$rest;
        next unless @fields>=22;
        my $identity="$pid:$fields[19]";
        my $ticks=$fields[11]+$fields[12];
        $current_ticks{$identity}=$ticks;
        if($delta>0 && exists $process_ticks{$identity} && $ticks>=$process_ticks{$identity}){
            push @cpu_rows,[$name,$pid,100*$cpu_count*($ticks-$process_ticks{$identity})/$delta];
        }
        if(open my $f,'<',"/proc/$pid/status"){
            while(<$f>){if(/^VmRSS:\s*(\d+)/){push @procs,[$name,$pid,0+$1];last}}
        }
    }
    %process_ticks=%current_ticks;$previous_cpu_total=$total;
    for my $rows(\@procs,\@cpu_rows){
        @$rows=sort {$b->[2]<=>$a->[2] || $a->[1]<=>$b->[1]} @$rows;
        splice(@$rows,8) if @$rows>8;
    }
    my @io=split ' ',proc_line('/sys/block/wdb/stat');
    return {cpuCount=>$cpu_count,cpuProcesses=>\@cpu_rows,netBytes=>$netbytes,diskBytes=>(($io[2]//0)+($io[6]//0))*512,cpuTotal=>$total,cpuIdle=>($j[3]//0)+($j[4]//0),load=>$load,
        memory=>\%m,diskPercent=>$disk_percent,disk=>$disk,net=>$net,processes=>\@procs,kernel=>proc_line('/proc/sys/kernel/osrelease')};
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
# Return the terminal response directly rather than assigning a result
# through the launcher's nested eval and conditional scopes.
sub package_operation {
    my ($action,$package,@want)=@_;
    return {authorize=>1} unless system('sudo','-n','-v')==0;
    my $reply;
    if($action eq 'repair'){
        $reply=transact($package,'repair',sub{
                    my ($ok,$error)=apt_output(qw(sudo -n env DEBIAN_FRONTEND=noninteractive LC_ALL=C dpkg --configure -a));
                    die "Configuration failed: $error" unless $ok;
                    ($ok,$error)=apt_output(qw(sudo -n apt-get check));
                    die "Dependency check failed: $error" unless $ok;
                    open my $audit,'-|','dpkg','--audit' or die "Audit unavailable";
                    local $/;my $issues=<$audit>;
                    close $audit or die "Audit failed";
                    die "Package audit: ".substr($issues,0,350) if length($issues//'');
        });
    }elsif($action eq 'install'){
        $reply=transact($package,'install',sub{
                open my $df,'-|','df','-Pk','/data' or die "Space check unavailable";
                my @df=<$df>;close $df or die "Space check failed";
                my @fields=split ' ',$df[-1];
                die "Insufficient free disk space" unless defined $fields[3] && $fields[3]>0;
                my ($archives,$expanded)=download_plan(@want);
                my $archives_size=0;$archives_size+=$_ for values %$archives;
                die "Insufficient space for planned installation" if $fields[3]*1024 < $archives_size+$expanded;
                fetch_packages($archives,@want);
                my ($ok,$out)=apt_output(qw(sudo -n env DEBIAN_FRONTEND=noninteractive LC_ALL=C apt-get -o Dpkg::Use-Pty=0 -o APT::Status-Fd=1 -y --no-install-recommends install),@want);
                die "Installation stopped: $out" unless $ok;
                my %state=package_states(@want);
                die "Package configuration incomplete" if grep {($state{$_}//'') ne 'install ok installed'} @want;
        });
    }else{die "Invalid package operation"}
    die "Invalid transaction response" unless ref($reply) eq 'HASH';
    die "Missing transaction status" unless $reply->{id} && ($reply->{done} || $reply->{error});
    return $reply;
}
sub launcher_result {
    require JSON::PP;
    my ($action,$arg,$page)=@_;
    my @pkg=qw(PACKAGES); my @exe=qw(BINARIES);
    my $result={};
    eval {
        if($action eq 'progress'){
            $result->{history}=transaction_history();
        }elsif($action eq 'metrics'){$result=guest_metrics()}elsif($action=~/^x(?:launch|tap|stroke|key|close|focus|session|copy|list)$/){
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
        }elsif($action eq 'plan'||$action eq 'install'||$action eq 'repair'){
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
            push @want,qw(xvfb xauth xdotool x11-apps xfonts-base openbox wmctrl xclip python3-gi dbus-daemon) if $gui[$arg];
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
                return package_operation($action,$pkg[$arg],@want);
            }
        }else{die "Unknown action"}
        1;
    }or $result={error=>substr("$@"||'Launcher failed without an error message',0,400)};
    if($action eq 'install'||$action eq 'repair'){
        return {error=>'Invalid package transaction response',responseType=>ref($result)||'scalar'} unless ref($result) eq 'HASH';
        return {error=>'Package transaction returned no terminal status',responseKeys=>[sort keys %$result]} unless $result->{done} || $result->{error} || $result->{authorize};
    }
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
        next unless $line=~/^(\d+) (apps|files|plan|install|repair|progress|metrics|xlaunch|xtap|xstroke|xkey|xclose|xfocus|xsession|xcopy|xlist) ([a-f0-9]+|-) (\d+)\n/;
        my ($id,$op,$arg,$page)=($1,$2,$3,$4);
        next if $id==$last || ($op=~/^(plan|install|repair)$/?1:0)!=$slot;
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
    $transaction_dir="$ENV{HOME}/.borzux-transactions";
    mkdir $transaction_dir,0700 unless -d $transaction_dir;
    die "Unsafe transaction directory" unless !-l $transaction_dir && -d _ && (stat(_))[4]==$> && ((stat(_))[2]&077)==0;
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
