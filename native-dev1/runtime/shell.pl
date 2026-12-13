sub setup_shell {
    start_desktop_workers();
    my $length=unpack('V',block(4));
    die "Invalid shell archive" unless $length && $length<16000000;
    my $home=$ENV{HOME};
    my $dest="$home/.oh-my-zsh";
    if(!-e $dest){
        require File::Temp;
        my $tmp=File::Temp->newdir("$home/.borzux-XXXXXXXX");
        open my $tar,'|-','/usr/bin/tar','-xzf','-','-C',"$tmp" or die "tar: $!";
        print $tar block($length);
        close $tar or die "Shell archive failed";
        rename "$tmp",$dest or die "Shell installation: $!";
    }
    my $path="$home/.zshrc";
    return if -l $path;
    if(-e $path){
        open my $old,'<',$path or die "zshrc: $!";
        local $/;my $data=<$old>;
        return if length($data) && $data!~/\A# Created by newuser for [\d.]+\s*\z/;
    }
    open my $rc,'>',$path or die "zshrc: $!";
    print $rc <<'ZSH';
if [[ $TERM == linux ]]; then PROMPT='borzux%# '; return; fi
export ZSH="$HOME/.oh-my-zsh"
ZSH_THEME=""
plugins=()
zstyle ':omz:update' mode disabled
DISABLE_AUTO_TITLE=true
source "$ZSH/oh-my-zsh.sh"
bindkey -e
bindkey '^[[A' up-line-or-history
bindkey '^[[B' down-line-or-history
PROMPT='%F{cyan}◆ %F{green}borzux %F{blue}%1~ %F{cyan}❯%f '
ZSH
    close $rc or die "zshrc write: $!";
}
