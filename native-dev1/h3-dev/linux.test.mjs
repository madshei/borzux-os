// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
import test from 'node:test';
import assert from 'node:assert/strict';
import {createSmokeRegistry} from './smoke.mjs';
test('QEMU TCG boots a real ARM64 Linux kernel and diskless PID 1',async()=>{
    assert.equal(process.arch,'arm64');
    const r=createSmokeRegistry({qemu:process.env.BX_H3_QEMU,linuxKernel:process.env.BX_H3_LINUX,initrd:process.env.BX_H3_INITRD,timeoutMs:100000});
    const p=(await r.list()).find(x=>x.id==='qemu-linux-smoke');
    assert.equal(p?.available,true,'Linux kernel and initramfs required');
    const vm=await r.start('qemu-linux-smoke',{online:false});
    const result=await vm.wait();
    const consoleOutput=vm.read();
    console.log(consoleOutput);
    assert.equal(result.clean,true,JSON.stringify(result));
    assert.match(consoleOutput,/BORZUX_H3_LINUX_OK/);
    console.log('QEMU_LINUX_BOOT_AND_POWEROFF_PASS');
});
