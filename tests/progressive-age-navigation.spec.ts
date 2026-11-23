import test from 'node:test';
import assert from 'node:assert/strict';
import {ageGateBlocksNavigation, ageSnapshotMatchesAccount, type AgeSnapshot} from '../src/lib/progressive-age.ts';

const allowed: AgeSnapshot = {
  user_id: 'account-a', contract_version: 1, enabled: true,
  age_verification_status: 'self_declared', suspicion_score: 0,
  read_allowed: true, social_allowed: true, adult_allowed: false,
};

test('disabled rollout never blocks navigation even without an assurance row', () => {
  const disabled = {...allowed, enabled: false, read_allowed: false};
  delete disabled.user_id;
  assert.equal(ageSnapshotMatchesAccount(disabled, 'account-a'), true);
  assert.equal(ageGateBlocksNavigation(disabled, true), false);
});
test('missing first snapshot does not lock the entire app', () => {
  assert.equal(ageGateBlocksNavigation(null, true), false);
});
test('retaining an allowed snapshot after a failed poll keeps navigation available without adult access', () => {
  assert.equal(ageGateBlocksNavigation(allowed, true), false);
  assert.equal(allowed.adult_allowed, false);
});
test('an enabled denied snapshot remains blocking even after a failed refresh', () => {
  assert.equal(ageGateBlocksNavigation({...allowed, read_allowed: false, age_verification_status: 'banned_underage'}, false), true);
});
test('review permits read-only navigation only when read_allowed is true', () => {
  const review = {...allowed, social_allowed: false, age_verification_status: 'under_review' as const};
  assert.equal(ageGateBlocksNavigation(review, true), true);
  assert.equal(ageGateBlocksNavigation(review, false), false);
  assert.equal(ageGateBlocksNavigation({...review, read_allowed: false}, false), true);
});
test('another account and invalid contracts cannot replace the current decision', () => {
  assert.equal(ageSnapshotMatchesAccount(allowed, 'account-b'), false);
  assert.equal(ageSnapshotMatchesAccount({...allowed, enabled: false}, 'account-b'), false);
  assert.equal(ageSnapshotMatchesAccount({...allowed, contract_version: 2}, 'account-a'), false);
  const withoutAccount = {...allowed};
  delete withoutAccount.user_id;
  assert.equal(ageSnapshotMatchesAccount(withoutAccount, 'account-a'), false);
});