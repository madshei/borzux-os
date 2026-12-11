export interface Result { stdout:string; stderr:string; exitCode:number }
export interface Process { stdin:{close():Promise<void>}; stdout:ReadableStream<Uint8Array>; stderr:ReadableStream<Uint8Array>; ended:Promise<{type:"exit";code:number}|{type:"lost"|"closed"}|{type:"signal";signal:number}>; close():Promise<void> }
export interface VM { exec(file:string,args:string[],options?:{timeout?:number}):Promise<Result>; spawn(file:string,args:string[],options?:{pty?:boolean}):Promise<Process> }
export declare const KW:{config:{guest:string};ready?:()=>Promise<VM>;ui?:{toast(s:string):void};windows?:{open(opts:{name?:string;window?:string;file?:string;args?:string[]}):Promise<unknown>}};
