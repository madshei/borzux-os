# User-owned transaction snapshots are atomically replaced in the guest overlay.
our ($transaction_dir,$transaction,$transaction_file);
sub transaction_files {
    opendir my $dh,$transaction_dir or die "Cannot open transaction history";
    return sort {$b cmp $a} grep {/\Atxn-\d{10,16}-[A-Za-z0-9_]+\z/ && !-l "$transaction_dir/$_" && -f "$transaction_dir/$_"} readdir $dh;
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
    my ($file,$path)=File::Temp::tempfile('txn-'.int(Time::HiRes::time()*1000000).'-XXXXXXXX',DIR=>$transaction_dir);
    close $file;local $transaction_file=$path;
    my ($id)=$path=~m{([^/]+)$};
    local $transaction={id=>$id,package=>$package,operation=>$operation,phase=>'Preparing',log=>''};
    save_transaction();
    my $ok=eval {$work->();1};my $error=$@;
    $transaction->{phase}=$ok?'Completed':'Failed';
    $transaction->{error}=substr($error,0,500) unless $ok;
    save_transaction();
    return $ok?{done=>1,id=>$id}:{error=>$transaction->{error},id=>$id};
}
sub apt_output {
    my (@cmd)=@_;my ($tail,$first_error)=('','');my $context='';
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
        if(time()>$last_write){save_transaction();$last_write=time()}
    }
    my $ok=close $reader;my $status=$?;
    $transaction->{exitStatus}=$status & 127 ? 128+($status & 127) : $status>>8 if $transaction;
    return ($ok,$first_error || substr($tail,-400));
}
1;
