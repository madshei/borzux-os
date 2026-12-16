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
    async function shell(script,marker){
        bx.send(script+" && echo BX_'"+marker+"'\r");
        let text='';
        await until(()=>{text=(text+bx.drain()).slice(-8000);return text.includes('\r\nBX_'+marker)&&bx.idle;});
    }
    await shell("mkdir -p ~/.local/share/applications && printf '%s\\n' '[Desktop Entry]' Type=Application Name=BorzuxProbe 'Exec=xmessage -default okay -title BorzuxProbe Probe' > ~/.local/share/applications/ci-probe.desktop","ENTRY");
    const apps=(await command('apps')).entries;
    const find=exe=>apps.find(entry=>entry.executable.toLowerCase()===exe).id;
    const probe=apps.find(entry=>entry.name==='BorzuxProbe');
    assert.equal(probe.id,'ci-probe.desktop');
    async function windows(predicate){
        for(let i=0;i<45;i++){
            const list=(await command('xlist')).windows;
            if(predicate(list))return list;
        }
        assert.fail('Unexpected EWMH window list');
    }
    await command('xlaunch',find('mousepad'),800);
    const [editor]=await windows(list=>list.length===1);
    await until(()=>bx.frame().length>100);
    await command('xfocus',editor.id);
    await command('xkey','Borzux editor');
    await command('xlaunch',find('xterm'),800);
    const term=(await windows(list=>list.length===2)).find(w=>w.id!==editor.id);
    await command('xfocus',term.id);
    await command('xkey','echo yes > /tmp/borzux-x11-check\n');
    await shell("grep -qx yes /tmp/borzux-x11-check","INPUT");
    await command('xlaunch',probe.id,800);
    const dialog=(await windows(list=>list.some(w=>w.title==='BorzuxProbe'))).find(w=>w.title==='BorzuxProbe');
    await command('xfocus',dialog.id);
    await command('xkey','\n');
    await windows(list=>list.every(w=>w.id!==dialog.id));
    await command('xfocus',term.id);
    await command('xkey','exit\n');
    assert.equal((await windows(list=>list.length===1))[0].id,editor.id);
    bx.send('sync && sudo -n poweroff\r');
    for(let i=0;i<1200&&!bx.ended;i++)await wait(50);
    assert.ok(bx.clean,'Shared session shutdown');
    console.log('PASS two Debian X11 clients, focus, independent interactive shell, clean shutdown');
}
