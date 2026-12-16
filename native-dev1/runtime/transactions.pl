# User-owned transaction snapshots are atomically replaced in the guest overlay.
our ($transaction_dir,$transaction,$transaction_file);
sub transaction_files {
    opendir my $dh,$transaction_dir or die "Cannot open transaction history";
    return sort {$b cmp $a} grep {/\Atxn-\d{1,20}-[A-Za-z0-9_]+\z/ && !-l "$transaction_dir/$_" && -f "$transaction_dir/$_"} readdir $dh;
}
sub save_transaction {
    require File::Temp;
    my ($f,$tmp)=File::Temp::tempfile('.new-XXXXXXXX',DIR=>$transaction_dir);
    print $f JSON::PP->new->ascii->encode($transaction) or die "Cannot save transaction";
    close $f && rename($tmp,$transaction_file) or die "Cannot publish transaction";
}
sub transaction_history {
    my @history;
    for my $name(transaction_files()){
        open my $f,'<',"$transaction_dir/$name" or next;
        local $/;my $record=eval {JSON::PP->new->decode(<$f>)};
        next unless ref $record eq 'HASH';
        my %summary=%$record;
        delete $summary{log} if @history;
        push @history,\%summary;
        last if @history==16;
    }
    return \@history;
}
sub transact {
    my ($package,$operation,$work)=@_;
    require Fcntl;require File::Temp;
    # A directory descriptor provides a common lock across desktop sessions.
    open my $lock,'<',$transaction_dir or die "Transaction history unavailable";
    flock($lock,Fcntl::LOCK_EX()|Fcntl::LOCK_NB()) or die "Another package transaction is active";
    my @previous=transaction_files();
    while(@previous>=16){my $name=pop @previous;unlink "$transaction_dir/$name" or die "Cannot rotate history";}
    require Time::HiRes;
    my ($file,$path)=File::Temp::tempfile('txn-'.sprintf('%020.0f',Time::HiRes::time()*1000000).'-XXXXXXXX',DIR=>$transaction_dir);
    close $file;local $transaction_file=$path;
    my ($id)=$path=~m{([^/]+)$};
    local $transaction={id=>$id,package=>$package,operation=>$operation,phase=>'Preparing',log=>''};
    save_transaction();
    my $ok=eval {$work->();1};my $error=$@;
    $transaction->{phase}=$ok?'Completed':'Failed';
    $transaction->{error}=substr($error,0,500) unless $ok;
    save_transaction();
    # Build the response from explicit fields, not from the localized record
    # after leaving this scope. The persisted record is diagnostic evidence.
    my %reply=(id=>$id);
    if($ok){$reply{done}=1}else{$reply{error}=$transaction->{error}||'Package transaction failed without an error message'}
    return \%reply;
}
sub download_plan {
    my (@packages)=@_;
    open my $reader,'-|',qw(sudo -n apt-get --print-uris --yes --no-install-recommends install),@packages or die "Cannot query archive sizes";
    my %archives;my $extra=0;
    while(<$reader>){
        if(/^'[^']+' (\S+) (\d+) /){
            my ($file,$size)=($1,$2);
            die "Unexpected archive name" if $file=~m{[/\x00-\x1f]} || $file!~/\.deb$/;
            $archives{$file}=0+$size;
        }elsif(/(?:Space needed: |After this operation, )([0-9.,]+) (B|kB|MB|GB|TB)(?: of additional disk space will be used| \/)/){
            my ($number,$unit)=($1,$2);$number=~s/,//g;
            my %factor=(B=>1,kB=>1000,MB=>1000000,GB=>1000000000,TB=>1000000000000);
            $extra=int($number*$factor{$unit});
        }
    }
    close $reader or die "APT dependency resolution failed";
    return (\%archives,$extra);
}
sub completed_archives {
    my ($archives)=@_;my $bytes=0;
    for my $file(keys %$archives){
        my $size=-s "/var/cache/apt/archives/$file";
        $bytes+=$size if defined $size && $size==$archives->{$file};
    }
    return $bytes;
}
sub fetch_packages {
    my ($archives,@packages)=@_;
    require Time::HiRes;
    my $total=0;$total+=$_ for values %$archives;
    return unless $total;
    my $start=Time::HiRes::time();my $initial=completed_archives($archives);
    $transaction->{phase}='Downloading';$transaction->{totalBytes}=$total;
    $transaction->{completedBytes}=$initial;save_transaction();
    my $sample=sub {
        my $now=Time::HiRes::time();
        my $count=completed_archives($archives);
        $transaction->{completedBytes}=$count;
        if($count>$initial && $now>$start){
            $transaction->{averageBps}=int(($count-$initial)/($now-$start));
        }
    };
    my ($ok,$error)=apt_output($sample,qw(sudo -n apt-get -y --download-only --no-install-recommends install),@packages);
    $sample->();
    die "Download failed: $error" unless $ok;
    $transaction->{phase}='Installing';delete $transaction->{percent};save_transaction();
}
sub apt_output {
    my (@cmd)=@_;my $sample=ref($cmd[0]) eq 'CODE'?shift @cmd:undef;my ($tail,$first_error)=('','');my $context='';
    my $pid=open my $reader,'-|';die "APT unavailable" unless defined $pid;
    unless($pid){open STDERR,'>&',\*STDOUT;exec @cmd or POSIX::_exit(127)}
    my $last_write=0;
    while(<$reader>){
        my $line=$_;
        $tail=substr($tail.$line,-8192);
        if(!$first_error && $line=~/^(?:dpkg: error|E: |Traceback |.*?: (?:fatal )?error:)|returned error exit status/i){
            $first_error=substr($line,0,400);
            $context=$tail;
        }
        next unless $transaction;
        if($line=~/^(dlstatus|pmstatus):[^:]*:(\d+(?:\.\d+)?):(.*)/){
            my ($type,$pct,$message)=($1,$2,$3);
            $transaction->{phase}=$type eq 'dlstatus'?'Downloading':$message=~/configur|setting up/i?'Configuring':'Installing';
            $transaction->{percent}=0+$pct if $pct>=0 && $pct<=100;
            $transaction->{detail}=substr($message,0,200);
        }
        $transaction->{log}=($context?"$context\n…\n":'').$tail;
        $transaction->{firstError}=$first_error if $first_error;
        if(time()>$last_write){$sample->() if $sample;save_transaction();$last_write=time()}
    }
    my $ok=close $reader;my $status=$?;
    $transaction->{exitStatus}=$status & 127 ? 128+($status & 127) : $status>>8 if $transaction;
    return ($ok,$first_error || substr($tail,-400));
}
1;
