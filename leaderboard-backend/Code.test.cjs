const {createHash} = require('node:crypto');
const {readFileSync} = require('node:fs');
const {join} = require('node:path');
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {createContext, runInContext} = require('node:vm');

const id = index => '00000000-0000-4000-8000-' + String(index).padStart(12, '0');
const token = 'a'.repeat(64);
const originalToken = 'm'.repeat(43);
const device = index => index.toString(16);
const digest = value => createHash('sha256').update(value).digest();
const headers = ['Player ID', 'Token hash', 'Username', 'Levels completed'];
const legacy = (index, levels, binding = '') =>
  [id(index), digest(id(index) + ':' + originalToken).toString('base64url'),
    'Legacy_' + index, levels, binding];

function backend(seed = [], tab = 'rope-escape', legacyTab = false) {
  const rows = seed.map(row => row.slice());
  let nextId = rows.length;
  const sheet = {
    getLastRow: () => rows.length,
    getMaxRows: () => 1000,
    appendRow: row => rows.push([...row]),
    getRange(row, col, height = 1, width = 1) {
      const range = {
        setNumberFormat: () => range,
        setValue: value => range.setValues([[value]]),
        setValues(values) {
          values.forEach((items, r) => items.forEach((value, c) => {
            rows[row + r - 1] ??= [];
            rows[row + r - 1][col + c - 1] = value;
          }));
          return range;
        },
        getValue: () => rows[row - 1]?.[col - 1] ?? '',
        getValues: () => Array.from({length: height}, (_, r) =>
          Array.from({length: width}, (_, c) => rows[row + r - 1]?.[col + c - 1] ?? '')),
        createTextFinder(input) {
          return {
            matchCase() { return this; },
            matchEntireCell() { return this; },
            findNext() {
              for (let index = row - 1; index < row - 1 + height; index++) {
                if (rows[index]?.[col - 1] === input) return {getRow: () => index + 1};
              }
              return null;
            }
          };
        }
      };
      return range;
    }
  };
  const context = createContext({
    LockService: {getScriptLock: () => ({waitLock() {}, releaseLock() {}})},
    PropertiesService: {getScriptProperties: () => ({getProperty: () => 'test'})},
    SpreadsheetApp: {
      openById: () => ({getSheetByName: name =>
        name === tab || (legacyTab && name === 'LeaderboardPlayers') ? sheet : null}),
      flush() {}
    },
    Utilities: {DigestAlgorithm: {SHA_256: 'sha256'}, Charset: {UTF_8: 'UTF-8'},
      getUuid: () => id(++nextId), computeDigest: (_algorithm, value) => digest(value),
      base64Encode: bytes => bytes.toString('base64'),
      base64EncodeWebSafe: bytes => bytes.toString('base64url')},
    ContentService: {MimeType: {JSON: 'json'}, createTextOutput: text => ({setMimeType: () => text})}
  });
  runInContext(readFileSync(join(__dirname, 'Code.gs'), 'utf8'), context);
  const send = request => JSON.parse(context.doPost({postData: {
    contents: JSON.stringify({sheetName: 'rope-escape', ...request})
  }}));
  return {send, rows};
}

const register = (index, extra = {}) => ({
  action: 'register', deviceId: device(index), playerToken: token,
  username: 'Rope_' + index, ...extra
});
const read = index => ({action: 'leaderboard', deviceId: device(index)});
const progress = (index, levelsCompleted, playerToken = token) => ({
  action: 'updateProgress', deviceId: device(index), playerToken, levelsCompleted
});

test('requires the exact sheet and a valid hexadecimal device ID', () => {
  const {send} = backend();
  assert.equal(send({...read(1), sheetName: 'arrow-puzzle'}).error, 'invalidRequest');
  assert.equal(send({...read(1), sheetName: undefined}).error, 'invalidRequest');
  assert.equal(send({...read(1), deviceId: 'not-a-device'}).error, 'invalidPlayer');
  assert.equal(send({...read(1), deviceId: '1'.repeat(17)}).error, 'invalidPlayer');
  assert.equal(send({...read(1), deviceId: '0'}).success, true);
  assert.equal(backend([], 'LeaderboardPlayers').send(read(1)).error, 'sheetUnavailable');
  assert.equal(backend([], 'rope-escape', true).send(read(1)).error, 'sheetUnavailable');
});

test('registration is idempotent and restores the confirmed username and highest progress', () => {
  const {send, rows} = backend();
  assert.equal(send(register(10, {deviceId: 'A'})).levelsCompleted, 0);
  assert.equal(send({...register(10), action: 'updateName', username: '0012'}).success, true);
  assert.equal(send(progress(10, 100)).success, true);
  assert.equal(send(progress(10, 18)).success, true);
  assert.equal(send(progress(10, '110')).error, 'invalidProgress');
  assert.deepEqual(send(register(10)), {
    success: true, deviceId: 'a', username: '0012', levelsCompleted: 100
  });
  assert.equal(rows.length, 2);
  assert.equal(send(register(11)).success, true);
  assert.equal(send(read(11)).totalPlayers, 2);
});

test('reinstallation exposes the public profile and requires the original credential for writes', () => {
  const {send, rows} = backend();
  send(register(1));
  send(progress(1, 100));
  assert.deepEqual(send(read(1)).myRank, {rank: 1, username: 'Rope_1', levelsCompleted: 100});
  assert.equal(send(progress(1, 120, '')).error, 'invalidCredentials');
  assert.equal(send(register(1, {playerToken: 'b'.repeat(64)})).error, 'RECOVERY_REQUIRED');
  assert.equal(send(progress(1, 120, 'b'.repeat(64))).error, 'RECOVERY_REQUIRED');
  assert.equal(send({...register(1), action: 'updateName',
    playerToken: 'b'.repeat(64), username: 'Stolen'}).error, 'RECOVERY_REQUIRED');
  assert.equal(send(register(1)).success, true);
  assert.equal(send(progress(1, 101)).success, true);
  assert.equal(rows.length, 2);
  assert.equal(send(read(1)).myRank.levelsCompleted, 101);
});

test('legacy migration binds an existing row only with its original token', () => {
  const {send, rows} = backend([headers, legacy(1, 100), legacy(2, 75)]);
  const migration = register(31, {playerId: id(1)});
  assert.equal(send(migration).error, 'RECOVERY_REQUIRED');
  assert.equal(send({...migration, playerId: id(999), playerToken: originalToken}).error,
    'RECOVERY_REQUIRED');
  assert.deepEqual(send({...migration, playerToken: originalToken}), {
    success: true, deviceId: '1f', username: 'Legacy_1', levelsCompleted: 100
  });
  assert.equal(send({...migration, playerToken: originalToken}).success, true);
  assert.equal(send({...migration, deviceId: '7f', playerToken: originalToken}).error,
    'RECOVERY_REQUIRED');
  assert.equal(send({...migration, playerId: id(2), playerToken: originalToken}).error,
    'RECOVERY_REQUIRED');
  assert.equal(rows.length, 3);
  assert.equal(send(read(31)).myRank.levelsCompleted, 100);
});

test('previously bound production rows still resolve by device hash', () => {
  const binding = digest('arrow-puzzle:device:1').toString('base64');
  const {send} = backend([[...headers, 'deviceHash'], legacy(1, 100, binding)]);
  assert.equal(send(read(1)).myRank.username, 'Legacy_1');
  assert.equal(send(register(1, {playerToken: originalToken})).levelsCompleted, 100);
});

test('rankings handle empty, partial and full podiums and ranks outside the top 100', () => {
  const {send} = backend();
  assert.deepEqual(send(read(1)), {
    success: true, totalPlayers: 0, topThree: [], leaderboard: [], myRank: null
  });
  send(register(1));
  assert.equal(send(read(1)).topThree.length, 1);
  for (let index = 2; index <= 110; index++) assert.equal(send(register(index)).success, true);
  const result = send(read(110));
  assert.equal(result.totalPlayers, 110);
  assert.equal(result.topThree.length, 3);
  assert.equal(result.leaderboard.length, 100);
  assert.equal(result.myRank.rank, 110);
  assert.deepEqual(Object.keys(result.topThree[0]), ['rank', 'username', 'levelsCompleted']);
  assert.doesNotMatch(JSON.stringify(result), /playerId|deviceId|token|hash/i);
});
