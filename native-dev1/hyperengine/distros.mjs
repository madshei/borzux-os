export const DISTROS=Object.freeze(['debian','alpine','kali','ubuntu']);
export function requireDistro(id){if(!DISTROS.includes(id))throw RangeError('Unsupported distro');return id;}
export function diskName(id){requireDistro(id);return id==='debian'?'data.ext4':'data-'+id+'.ext4';}
