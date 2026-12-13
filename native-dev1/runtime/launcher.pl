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
sub launcher_result {
    require JSON::PP;
    my ($action,$arg,$page)=@_;
    my @pkg=qw(PACKAGES); my @exe=qw(BINARIES);
    my $result={};
    eval {
        if($action eq 'apps'){
            $result->{installed}=[map {-x "/usr/bin/$_"?1:0} @exe];
            $result->{xready}=(-x '/usr/bin/Xvfb' && -x '/usr/bin/xauth' && -x '/usr/bin/xdotool' && -x '/usr/bin/xcalc')?1:0;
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
            die "Invalid package" unless defined $arg && $arg=~/^\d+$/ && $arg<@pkg;
            my @want=($pkg[$arg]);
            push @want,qw(xvfb xauth xdotool x11-apps xfonts-base) if $exe[$arg]=~/^(xterm|mousepad)$/;
            local $ENV{LC_ALL}='C';
            if($action eq 'plan'){
                print "Updating Debian package lists...\n";
                system(qw(sudo -n apt-get update))==0 or die "APT update failed";
                open my $f,'-|',qw(sudo -n apt-get --assume-no --no-install-recommends install),@want or die "APT unavailable";
                my @summary;my $out='';
                while(<$f>){$out.=$_;push @summary,$_ if /^(Need to get|After this operation|Space needed:|Download size:|\d+ upgraded,)/}
                close $f;
                die "Cannot plan installation: ".substr($out,-300) unless @summary || $out=~/already the newest/;
                $result->{plan}=join('',@summary)||'Already installed';
            }else{
                system(qw(sudo -n apt-get -y --no-install-recommends install),@want)==0 or die "Installation stopped";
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
        next unless $line=~/^(\d+) (apps|files|plan|install) ([a-f0-9]+|-) (\d+)\n/;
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
