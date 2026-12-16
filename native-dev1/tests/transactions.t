use strict;
use warnings;
use Test::More;
use File::Temp qw(tempdir);
use POSIX ();
use JSON::PP;
use FindBin;
require "$FindBin::Bin/../runtime/transactions.pl";
our $transaction_dir=tempdir(CLEANUP=>1);
my $result=transact('fixture','install',sub{
    my ($ok,$error)=apt_output($^X,'-e','print "dpkg: error: fixture first failure\n";print "more detail\n" x 1500; exit 9');
    die $error unless $ok;
});
like($result->{error},qr/fixture first failure/,'first error survives rolling output');
my $record=transaction_history()->[0];
is($record->{exitStatus},9,'exit status retained');
is($record->{phase},'Failed','failure recorded');
ok(length($record->{log})<18000,'bounded log');
my $success=transact('fixture-success','install',sub{});
is($success->{done},1,'successful transaction returns done');
ok($success->{id},'successful transaction returns id');
my ($completed)=grep {$_->{id} eq $success->{id}} @{transaction_history()};
is($completed->{phase},'Completed','success persisted before reply');
ok(!exists $success->{error},'success has no error');
ok($result->{id},'failed transaction returns id');
ok(!exists $result->{done},'failure never reports done');
for(1..20){transact('fixture','install',sub{});}
is(scalar @{transaction_history()},16,'bounded history');
done_testing();
