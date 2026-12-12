import {test} from 'node:test';import assert from 'node:assert/strict';import {userEmail,adminEmail,strongPassword,statusLabel,normalizeMobileNumber,validMobileNumber} from './validation.js';
test('user and admin email prefixes',()=>{assert(userEmail('abc@college.edu'));assert(userEmail('abc123@college.edu'));assert(!userEmail('123@college.edu'));assert(adminEmail('admin@college.edu'));assert(!adminEmail('123@college.edu'))});
test('password rules',()=>{assert(strongPassword('Campus123'));assert(!strongPassword('password'));assert(!strongPassword('A1'))});
test('mobile number validation',()=>{assert(validMobileNumber('+1 (555) 123-4567'));assert.equal(normalizeMobileNumber('+1 (555) 123-4567'),'+15551234567');assert(!validMobileNumber('12345'));assert(!validMobileNumber('555-abc-1234'))});
test('status labels',()=>assert.equal(statusLabel('EXPIRED'),'Expired'));
