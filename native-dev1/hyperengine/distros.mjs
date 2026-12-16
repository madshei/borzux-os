export const DISTROS=Object.freeze(['debian','alpine','kali','ubuntu','archlinux','fedora','void']);
export function requireDistro(id){if(!DISTROS.includes(id))throw RangeError('Unsupported distro');return id;}
export function diskName(id){requireDistro(id);return id==='debian'?'data.ext4':'data-'+id+'.ext4';}

// Session strategy is an explicit capability, independent of distro name checks.
export function sessionStrategy(id){requireDistro(id);return id==='debian'?'debian-bootstrap':'native-console';}
