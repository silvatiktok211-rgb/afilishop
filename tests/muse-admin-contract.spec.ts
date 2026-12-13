import {test} from 'node:test';
import assert from 'node:assert/strict';
import {matchRoute,museKey,hashKey,safeBody,isOwnerOp} from '../src/lib/muse-admin-contract.ts';
test('strict route allowlist',()=>{assert.equal(matchRoute('GET','/gifts')?.op,'gifts.list');assert.equal(matchRoute('POST','/gifts'),null);assert.equal(matchRoute('GET','/users/../../secret'),null);assert.equal(matchRoute('POST','/pending-actions/00000000-0000-0000-0000-000000000001/approve')?.op,'pending.approve');});
test('key format and SHA-256',async()=>{const key='muse_v1_'+'a'.repeat(64);assert.ok(museKey.test(key));assert.ok(!museKey.test('password'));assert.match(await hashKey(key),/^[0-9a-f]{64}$/);assert.notEqual(await hashKey(key),key);});
test('owner-only operations and strict payload',()=>{assert.ok(isOwnerOp('pending.approve'));assert.ok(!safeBody('pending.approve',{approvedBy:'fake'}));assert.ok(!safeBody('visual.publish',{revision:1,force:true}));assert.ok(safeBody('visual.publish',{revision:1}));assert.ok(!safeBody('visual.patch',{config:{}}));});
