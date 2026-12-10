import {test} from 'node:test';import assert from 'node:assert/strict';import {studentEmail,adminEmail,strongPassword,statusLabel} from './validation.js';
test('student and admin email prefixes',()=>{assert(studentEmail('123@college.edu'));assert(!studentEmail('abc@college.edu'));assert(adminEmail('admin@college.edu'));assert(!adminEmail('123@college.edu'))});
test('password rules',()=>{assert(strongPassword('Campus123'));assert(!strongPassword('password'));assert(!strongPassword('A1'))});
test('status labels',()=>assert.equal(statusLabel('EXPIRED'),'Expired'));
