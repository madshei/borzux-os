import test from 'node:test';
import assert from 'node:assert/strict';
import {lineDisplay,nativePrompt} from './console.mjs';
test('Alpine prompt visible through split ANSI and OSC controls',()=>{
 const s=lineDisplay();
 for(const part of ['Welcome to Alpine\r\n','\x1b[32','m~ ','⇒','\x1b[0m',' ','\x1b]0;title','\x07','\x1b[?25h'])s.feed(part);
 assert.equal(s.currentLine(),'~ ⇒ ');
 assert.match(s.currentLine(),/(?:⇒|#|\$)\s*$/);
 s.drain();assert.equal(s.currentLine(),'~ ⇒ ');
});

test('native Alpine idle survives split charset and terminal control output',()=>{
 const p=nativePrompt('alpine');
 for(const s of ['Welcome\r\n','\x1b(','B','\x1b[36m~',' \x1b[35m','⇒','\x1b[0m ','\x1b[?25h'])p.feed(s);
 assert.equal(p.idle,true);
 p.feed('\x1b[?25l');assert.equal(p.idle,true);
 p.sent('echo');p.feed('echo');assert.equal(p.idle,false);
 p.feed('\r\n~ ⇒ ');assert.equal(p.idle,false,'partial user input cannot authorize shutdown');
 p.sent('\x03');p.feed('^C\r\n\x1b[32m~ ⇒\x1b[0m ');assert.equal(p.idle,true);
 p.sent('echo hello\r');assert.equal(p.idle,false);
 p.feed('echo hello\r\nhello\r\n');assert.equal(p.idle,false);
 p.feed('~ ⇒ ');assert.equal(p.idle,true);
});
test('native prompt rejects ordinary output before Alpine prompt',()=>{
 const p=nativePrompt('alpine');p.feed('package progress ⇒ ');assert.equal(p.idle,false);
 p.feed('\r\n/home/user ⇒ ');assert.equal(p.idle,true);
});

test('raw Kali bracketed paste controls do not obscure a success marker',()=>{
 const s=lineDisplay();
 s.feed('echo WRITE_\'PASS\'\r\n\x1b[?2004lWRITE_PASS\r\n\x1b[?2004h');
 assert.ok(s.drain().includes('\nWRITE_PASS\n'));
});
