import type { VM } from './kw.ts';
export declare function readPaths(vm:VM, paths:readonly string[]):Promise<{name:string;blob:Blob}>;
