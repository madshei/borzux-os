import test from 'node:test';
import assert from 'node:assert/strict';
import {lineDisplay} from './console.mjs';
test('Alpine prompt visible through split ANSI and OSC controls',()=>{
 const s=lineDisplay();
 for(const part of ['Welcome to Alpine\r\n','\x1b[32','m~ ','⇒','\x1b[0m',' ','\x1b]0;title','\x07','\x1b[?25h'])s.feed(part);
 assert.equal(s.currentLine(),'~ ⇒ ');
 assert.match(s.currentLine(),/(?:⇒|#|\$)\s*$/);
 s.drain();assert.equal(s.currentLine(),'~ ⇒ ');
});
