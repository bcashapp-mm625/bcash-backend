const assert=require('node:assert/strict');
const {canAccess}=require('../pairing-policy-draft');
const base={protectedMode:true,legacyHistory:false,validSession:true,installation:'A',sourceInstallation:'B',approved:false,operation:'read'};
assert.equal(canAccess(base),false);
assert.equal(canAccess({...base,installation:null}),false);
assert.equal(canAccess({...base,approved:true}),true);
assert.equal(canAccess({...base,approved:true,operation:'delete'}),false);
assert.equal(canAccess({...base,approved:true,operation:'write'}),false);
assert.equal(canAccess({...base,installation:'B',operation:'write'}),true);
assert.equal(canAccess({...base,approved:true,validSession:false}),false);
assert.equal(canAccess({...base,legacyHistory:true,installation:null}),true);
assert.equal(canAccess({...base,legacyHistory:true,operation:'delete'}),false);
// A token's claimed age is never an input to access decisions.
assert.equal(canAccess({...base,sessionIssuedBeforeMigration:true}),false);
assert.equal(canAccess({...base,sessionIssuedBeforeMigration:false}),false);
console.log('Draft migration policy tests pass: no legacy-session bypass of protected data, legacy read only, explicit read grants, owner writes only.');
