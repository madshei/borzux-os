import assert from 'node:assert/strict';
import {setTimeout as wait} from 'node:timers/promises';

export async function checkWindows(dir){
    bootBorzux(dir,768,2,false,4,800,48,18);
    async function until(fn,seconds=75){
        const end=Date.now()+1000*seconds;
        while(Date.now()<end){
            assert.ok(!bx.ended,'Guest stopped');
            const value=fn();if(value)return value;
            await wait(50);
        }
        throw Error('Timed out waiting for shared X11 session');
    }
    await until(()=>bx.idle);
    async function command(op,value='',page=0){
        assert.ok(bx.task(op,Buffer.from(value).toString('hex'),page));
        const result=JSON.parse(await until(()=>bx.taskReply()));
        assert.equal(result.op,op);
        assert.ok(!result.data.error,result.data.error);
        return result.data;
    }
    assert.equal((await command('xlaunch','mousepad',800)).window,'mousepad');
    await until(()=>bx.frame().length>100);
    await command('xkey','Borzux editor');
    assert.equal((await command('xlaunch','xterm',800)).window,'xterm');
    assert.deepEqual((await command('xlist')).windows,['mousepad','xterm']);
    await command('xkey','echo yes > /tmp/borzux-x11-check\n');
    bx.send("for i in 1 2 3 4 5; do test -s /tmp/borzux-x11-check && break; sleep 1; done; grep -qx yes /tmp/borzux-x11-check && echo SHARED_'X11_PASS'\r");
    let text='';
    await until(()=>{text=(text+bx.drain()).slice(-4000);return text.includes('\r\nSHARED_X11_PASS')&&bx.idle;});
    await command('xlaunch','mousepad',800);
    await command('xlaunch','xterm',800);
    await command('xkey','exit\n');
    let open=[];
    for(let i=0;i<15;i++){
        open=(await command('xlist')).windows;
        if(!open.includes('xterm'))break;
    }
    assert.deepEqual(open,['mousepad']);
    bx.send('sync && sudo -n poweroff\r');
    for(let i=0;i<1200&&!bx.ended;i++)await wait(50);
    assert.ok(bx.clean,'Shared session shutdown');
    console.log('PASS two Debian X11 clients, focus, independent interactive shell, clean shutdown');
}
