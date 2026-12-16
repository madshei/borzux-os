"""Build the small read-only shell initialization disk; no desktop data."""
from pathlib import Path
import sys
root=Path(__file__).parent
script="""use strict;
use warnings;
die "Run as your Linux account\\n" unless $>;
die "Shell mode only\\n" unless ($ARGV[0]//'') eq 'shell';
sub block {
    my ($n)=@_; my $s='';
    while(length($s)<$n){ read(DATA,$s,$n-length($s),length($s)) or die "Incomplete shell image" }
    return $s;
}
setup_shell();exit;
"""+(root/'shell.pl').read_text()+"\n__DATA__\n"
archive=Path(sys.argv[2]).read_bytes()
assert 0<len(archive)<16000000
disk=bytearray(script.encode())
disk.extend(len(archive).to_bytes(4,'little')+archive)
disk.extend(bytes(-len(disk)%4096))
Path(sys.argv[1]).write_bytes(disk)
print('Headless shell bootstrap:',len(disk),'bytes')
