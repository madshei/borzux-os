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
for(1..20){transact('fixture','install',sub{});}
is(scalar @{transaction_history()},16,'bounded history');
done_testing();
