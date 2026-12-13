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
sub launcher {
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
    print "\nBXDESK ",unpack('H*',JSON::PP->new->ascii->encode($result)),"\n";
}
