// Bound to a private Google Sheet. Run setup once from the Apps Script editor.
const TAB = 'rope-escape';
const HEADERS = ['playerId', 'username', 'levelsCompleted', 'tokenHash'];
const DEVICE_COLUMN = 5;
const DEVICE_HEADER = 'deviceHash';
const SCORE_COLUMN = 6;
const SCORE_HEADERS = ['bestLevel', 'bestTimeMs', 'weekStart', 'weeklyLevel', 'weeklyTimeMs'];
const WEEK_MS = 7 * 24 * 60 * 60 * 1000;
const MONDAY_OFFSET_MS = 3 * 24 * 60 * 60 * 1000;
const MAX_LEVELS = 1000; // Keep in sync with LevelManager.FINAL_LEVEL.
const UUID_V4 = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;

function setup() {
  const book = SpreadsheetApp.getActiveSpreadsheet();
  let sheet = book.getSheetByName(TAB);
  if (!sheet) {
    const legacy = book.getSheetByName('Players');
    if (legacy && legacy.getLastRow() > 0 && validHeader_(legacy)) {
      legacy.setName(TAB);
      sheet = legacy;
    } else {
      sheet = book.insertSheet(TAB);
    }
  }
  if (sheet.getLastRow() === 0) {
    sheet.getRange(1, 1, 1, HEADERS.length).setValues([HEADERS]);
    sheet.setFrozenRows(1);
  } else if (!validHeader_(sheet)) {
    throw new Error('Use an empty rope-escape tab or the existing leaderboard schema.');
  }
  PropertiesService.getScriptProperties().setProperty('BOOK_ID', book.getId());
}

function validHeader_(sheet) {
  const row = sheet.getRange(1, 1, 1, HEADERS.length).getValues()[0];
  return HEADERS.every((key, i) => row[i] === key);
}

function fail_(error) {
  return error === 'USERNAME_TAKEN'
      ? {success: false, error: error, message: 'This username is already taken.'}
      : {success: false, error: error};
}

function json_(response) {
  return ContentService.createTextOutput(JSON.stringify(response))
      .setMimeType(ContentService.MimeType.JSON);
}

function doPost(e) {
  try {
    const body = e && e.postData;
    if (!body || !/^application\/json(?:\s*;|$)/i.test(body.type) ||
        typeof body.contents !== 'string' || body.contents.length > 2048) {
      return json_(fail_('INVALID_REQUEST'));
    }
    let request;
    try {
      request = JSON.parse(body.contents);
    } catch (_) {
      return json_(fail_('INVALID_REQUEST'));
    }
    if (request && request.sheetName === 'arrow-puzzle') return json_(arrowDispatch_(request));
    return json_(dispatch_(request));
  } catch (_) {
    // Never include request data, credentials or internal exceptions in output.
    return json_(fail_('SERVER_ERROR'));
  }
}

function cleanName_(value) {
  if (typeof value !== 'string' || /[^a-zA-Z0-9_ ]/.test(value)) return null;
  const name = value.trim().replace(/ +/g, ' ');
  return /^[A-Za-z0-9][A-Za-z0-9_ ]{2,19}$/.test(name) ? name : null;
}

function hash_(token) {
  const bytes = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256,
      token, Utilities.Charset.UTF_8);
  return Utilities.base64Encode(bytes);
}

function matches_(expected, supplied) {
  if (typeof expected !== 'string' || expected.length !== supplied.length) return false;
  let diff = 0;
  for (let i = 0; i < supplied.length; i++) {
    diff |= expected.charCodeAt(i) ^ supplied.charCodeAt(i);
  }
  return diff === 0;
}

function dispatch_(request) {
  if (!request || request.sheetName !== TAB ||
      !['register', 'updateName', 'updateProgress', 'leaderboard'].includes(request.action)) {
    return fail_('INVALID_REQUEST');
  }
  const action = request.action;
  const modern = request.deviceId !== undefined;
  if (modern ? !validDevice_(request.deviceId) : !validLegacy_(request.playerId)) return fail_('INVALID_REQUEST');
  if (modern && request.playerId !== undefined &&
      (action !== 'register' || !validLegacy_(request.playerId))) return fail_('INVALID_REQUEST');
  const name = cleanName_(request.username);
  if ((action === 'register' || action === 'updateName') && !name) {
    return fail_('INVALID_NAME');
  }
  if (action === 'updateProgress' && (!Number.isInteger(request.levelsCompleted) ||
      request.levelsCompleted < 0 || request.levelsCompleted > MAX_LEVELS)) {
    return fail_('INVALID_PROGRESS');
  }
  const hasScore = action === 'updateProgress' && request.bestLevel !== undefined;
  if (hasScore && !validScore_(request)) return fail_('INVALID_PROGRESS');
  if (action === 'leaderboard' && request.friendIds !== undefined &&
      (!Array.isArray(request.friendIds) || request.friendIds.length > 30 ||
       !request.friendIds.every(validLegacy_))) return fail_('INVALID_REQUEST');
  if (action !== 'leaderboard' && (typeof request.playerToken !== 'string' ||
      !/^[A-Za-z0-9_-]{32,128}$/.test(request.playerToken))) {
    return fail_('INVALID_TOKEN');
  }
  const id = PropertiesService.getScriptProperties().getProperty('BOOK_ID');
  if (!id) return fail_('NOT_CONFIGURED');
  const sheet = SpreadsheetApp.openById(id).getSheetByName(TAB);
  if (!sheet || !validHeader_(sheet)) return fail_('NOT_CONFIGURED');
  const deviceHash = modern ? hash_(TAB + ':device:' + request.deviceId) : '';
  if (action === 'leaderboard') {
    const match = modern ? findPlayer_(sheet, DEVICE_COLUMN, deviceHash) : null;
    const id = modern ? (match ? String(sheet.getRange(match.getRow(), 1).getValue()) : '') : request.playerId;
    return rankings_(sheet, id, request.friendIds);
  }

  // Protect the entire find + insert / read + maximum + write sequence across devices.
  const lock = LockService.getScriptLock();
  if (!lock.tryLock(8000)) return fail_('BUSY');
  try {
    const end = sheet.getLastRow();
    const byDevice = modern ? findPlayer_(sheet, DEVICE_COLUMN, deviceHash) : null;
    const byLegacy = request.playerId ? findPlayer_(sheet, 1, request.playerId) : null;
    if (modern && request.playerId && byDevice &&
        (!byLegacy || byDevice.getRow() !== byLegacy.getRow())) return fail_('RECOVERY_REQUIRED');
    const cell = byDevice || byLegacy;
    const publicId = cell ? String(sheet.getRange(cell.getRow(), 1).getValue())
        : (request.playerId || Utilities.getUuid());
    const digest = hash_(request.playerToken);
    let registeredName = name;
    let levelsCompleted = 0;
    const nameTaken = () => {
      if (end <= 1) return false;
      const wanted = name.toLowerCase();
      return sheet.getRange(2, 1, end - 1, 2).getValues().some(row =>
          row[0] !== publicId &&
          String(row[1]).trim().replace(/ +/g, ' ').toLowerCase() === wanted);
    };
    if (!cell) {
      if (action !== 'register') return fail_('UNKNOWN_PLAYER');
      if (nameTaken()) return fail_('USERNAME_TAKEN');
      if (end >= sheet.getMaxRows()) sheet.insertRowsAfter(end, 100);
      // Numeric names such as 007 must survive a round trip unchanged.
      if (modern) initializeDeviceColumn_(sheet);
      const values = [publicId, name, 0, digest];
      if (modern) values.push(deviceHash);
      sheet.getRange(end + 1, 1, 1, values.length)
          .setNumberFormats([modern ? ['@', '@', '0', '@', '@'] : ['@', '@', '0', '@']])
          .setValues([values]);
    } else {
      const row = cell.getRow();
      const current = sheet.getRange(row, 1, 1, 4).getValues()[0];
      if (!matches_(current[3], digest)) return fail_(modern ? 'RECOVERY_REQUIRED' : 'UNAUTHORIZED');
      registeredName = String(current[1]);
      levelsCompleted = Number(current[2]);
      if (modern && action === 'register') {
        initializeDeviceColumn_(sheet);
        const binding = sheet.getRange(row, DEVICE_COLUMN);
        if (binding.getValue() && binding.getValue() !== deviceHash) return fail_('RECOVERY_REQUIRED');
        binding.setValue(deviceHash);
      }
      // A lost registration response can be replayed without undoing a name change.
      if (action === 'updateName' && current[1] !== name) {
        if (nameTaken()) return fail_('USERNAME_TAKEN');
        sheet.getRange(row, 2).setNumberFormat('@').setValue(name);
      } else if (action === 'updateProgress') {
        if (hasScore) writeScore_(sheet, row, request, Number(current[2]), weekStart_(Date.now()));
        if (request.levelsCompleted > Number(current[2])) {
          sheet.getRange(row, 3).setValue(request.levelsCompleted);
        }
      }
    }
    SpreadsheetApp.flush();
    return action === 'register'
        ? (modern
          ? {success: true, deviceId: request.deviceId, username: registeredName, levelsCompleted}
          : {success: true, playerId: publicId, username: registeredName, levelsCompleted})
        : (hasScore ? {success: true, scoreAccepted: true} : {success: true});
  } finally {
    lock.releaseLock();
  }
}

function validLegacy_(value) {
  return typeof value === 'string' && UUID_V4.test(value);
}

function validDevice_(value) {
  return typeof value === 'string' && /^[0-9a-f]{1,16}$/.test(value) && !/^0+$/.test(value);
}

function findPlayer_(sheet, column, value) {
  const count = sheet.getLastRow() - 1;
  return count > 0 ? sheet.getRange(2, column, count, 1)
      .createTextFinder(value).matchCase(true).matchEntireCell(true).findNext() : null;
}

function initializeDeviceColumn_(sheet) {
  const header = sheet.getRange(1, DEVICE_COLUMN);
  const value = header.getValue();
  if (value === '') header.setValue(DEVICE_HEADER);
  else if (value !== DEVICE_HEADER) throw new Error('Unexpected device column');
}

function weekStart_(now) {
  return Math.floor((now + MONDAY_OFFSET_MS) / WEEK_MS) * WEEK_MS - MONDAY_OFFSET_MS;
}

function validScore_(request) {
  const time = value => Number.isSafeInteger(value) && value >= 0 && value <= WEEK_MS;
  return Number.isInteger(request.bestLevel) && request.bestLevel >= request.levelsCompleted &&
      request.bestLevel <= MAX_LEVELS && time(request.bestTimeMs) &&
      (request.bestLevel > 0 || request.bestTimeMs === 0) &&
      Number.isSafeInteger(request.weekStart) && request.weekStart >= 0 &&
      Number.isInteger(request.weeklyLevel) && request.weeklyLevel >= 0 &&
      request.weeklyLevel <= request.bestLevel && time(request.weeklyTimeMs) &&
      ((request.weeklyLevel === 0) === (request.weeklyTimeMs === 0));
}

function initializeScoreColumns_(sheet) {
  const last = SCORE_COLUMN + SCORE_HEADERS.length - 1;
  if (sheet.getMaxColumns() < last) {
    sheet.insertColumnsAfter(sheet.getMaxColumns(), last - sheet.getMaxColumns());
  }
  const range = sheet.getRange(1, SCORE_COLUMN, 1, SCORE_HEADERS.length);
  const header = range.getValues()[0];
  if (header.every(value => value === '')) range.setValues([SCORE_HEADERS]);
  else if (!SCORE_HEADERS.every((key, i) => key === header[i])) throw new Error('Unexpected ranking columns');
}

function betterScore_(level, time, oldLevel, oldTime) {
  return level > oldLevel || (level === oldLevel && time > 0 && (!oldTime || time < oldTime));
}

function writeScore_(sheet, row, request, historicalCount, week) {
  initializeScoreColumns_(sheet);
  const range = sheet.getRange(row, SCORE_COLUMN, 1, SCORE_HEADERS.length);
  const previous = range.getValues()[0].map(Number);
  const updated = previous.slice();
  const storedLevel = Math.max(historicalCount, previous[0]);
  const storedTime = storedLevel === previous[0] ? previous[1] : 0;
  if (betterScore_(request.bestLevel, request.bestTimeMs, storedLevel, storedTime)) {
    updated[0] = request.bestLevel;
    updated[1] = request.bestTimeMs;
  } else {
    updated[0] = storedLevel;
    updated[1] = storedTime;
  }
  if (request.weekStart === week && request.weeklyLevel > 0 &&
      (previous[2] !== week || betterScore_(request.weeklyLevel, request.weeklyTimeMs, previous[3], previous[4]))) {
    updated[2] = week;
    updated[3] = request.weeklyLevel;
    updated[4] = request.weeklyTimeMs;
  }
  if (updated.some((value, index) => value !== previous[index])) range.setValues([updated]);
}

function rankings_(sheet, playerId, friendIds) {
  const count = sheet.getLastRow() - 1;
  const rows = count > 0 ? sheet.getRange(2, 1, count, 3).getValues() : [];
  const scoreEnd = SCORE_COLUMN + SCORE_HEADERS.length - 1;
  const header = sheet.getMaxColumns() >= scoreEnd
      ? sheet.getRange(1, SCORE_COLUMN, 1, SCORE_HEADERS.length).getValues()[0] : [];
  const hasScores = SCORE_HEADERS.every((name, i) => header[i] === name);
  const scores = count > 0 && hasScores
      ? sheet.getRange(2, SCORE_COLUMN, count, SCORE_HEADERS.length).getValues() : [];
  const week = weekStart_(Date.now());
  const players = [];
  rows.forEach((row, i) => {
    if (!validLegacy_(row[0])) return;
    const score = (scores[i] || [0, 0, 0, 0, 0]).map(Number);
    const levelsCompleted = Number(row[2]) || 0;
    const bestLevel = Math.max(levelsCompleted, score[0] || 0);
    players.push({
      playerId: row[0], username: String(row[1]), levelsCompleted,
      bestLevel, bestTimeMs: bestLevel === score[0] ? score[1] || 0 : 0,
      weeklyLevel: score[2] === week ? score[3] || 0 : 0,
      weeklyTimeMs: score[2] === week ? score[4] || 0 : 0
    });
  });
  const global = makeBoard_(players, playerId, false);
  if (friendIds === undefined) return Object.assign({success: true}, global);
  const friends = new Set(friendIds.filter(id => id !== playerId));
  const friendPlayers = players.filter(player => friends.has(player.playerId));
  if (friendPlayers.length) {
    const self = players.find(player => player.playerId === playerId);
    if (self) friendPlayers.push(self);
  }
  return Object.assign({
    success: true, weekStart: week,
    weekly: makeBoard_(players.filter(player => player.weeklyLevel > 0), playerId, true),
    friends: makeBoard_(friendPlayers, playerId, false)
  }, global);
}

function makeBoard_(players, playerId, weekly) {
  const ranked = players.map(player => ({
    playerId: player.playerId, username: player.username, levelsCompleted: player.levelsCompleted,
    bestLevel: weekly ? player.weeklyLevel : player.bestLevel,
    bestTimeMs: weekly ? player.weeklyTimeMs : player.bestTimeMs
  }));
  const orderTime = p => p.bestTimeMs > 0 ? p.bestTimeMs : Infinity;
  ranked.sort((a, b) => b.bestLevel - a.bestLevel || orderTime(a) - orderTime(b) ||
      (a.playerId < b.playerId ? -1 : a.playerId > b.playerId ? 1 : 0));
  ranked.forEach((player, i) => { player.rank = i + 1; });
  return {
    totalPlayers: ranked.length, topThree: ranked.slice(0, 3), leaderboard: ranked.slice(3, 100),
    myRank: ranked.find(player => player.playerId === playerId) || null
  };
}

// Arrow Puzzle keeps its existing sheet and token hashes.
const ARROW_TAB_NAME = 'LeaderboardPlayers';
const ARROW_MAX_CLASSIFICATION = 100;
const ARROW_HEADERS = ['Player ID', 'Token hash', 'Username', 'Levels completed'];

function arrowDispatch_(input) {
  try {
    const modern = input.deviceId !== undefined;
    if (modern ? !validDevice_(input.deviceId) : !arrowValidId_(input.playerId)) {
      return {success: false, error: 'invalidPlayer'};
    }
    if (modern && input.playerId !== undefined &&
        (input.action !== 'register' || !arrowValidId_(input.playerId))) {
      return {success: false, error: 'invalidPlayer'};
    }
    switch (input.action) {
      case 'leaderboard':
        return arrowWithPlayers_(sheet => {
          const row = modern ? findPlayer_(sheet, DEVICE_COLUMN, arrowDeviceHash_(input.deviceId)) : null;
          const id = modern ? (row ? String(sheet.getRange(row.getRow(), 1).getValue()) : '') : input.playerId;
          return arrowRankings_(sheet, id);
        });
      case 'register':
      case 'updateName':
      case 'updateProgress':
        if (typeof input.playerToken !== 'string' || !/^[A-Za-z0-9_-]{32,128}$/.test(input.playerToken)) {
          return {success: false, error: 'invalidCredentials'};
        }
        return arrowWithPlayers_(sheet => arrowWritePlayer_(sheet, input));
      default: return {success: false, error: 'invalidAction'};
    }
  } catch (_) {
    return {success: false, error: 'unavailable'};
  }
}

function arrowDeviceHash_(device) {
  return hash_('arrow-puzzle:device:' + device);
}

function arrowWithPlayers_(operation) {
  const lock = LockService.getScriptLock();
  lock.waitLock(10000);
  try {
    const id = PropertiesService.getScriptProperties().getProperty('SPREADSHEET_ID');
    if (!id) throw new Error('Missing spreadsheet configuration');
    const spreadsheet = SpreadsheetApp.openById(id);
    const sheet = spreadsheet.getSheetByName(ARROW_TAB_NAME) || spreadsheet.insertSheet(ARROW_TAB_NAME);
    if (!sheet.getLastRow()) sheet.appendRow(ARROW_HEADERS);
    const result = operation(sheet);
    SpreadsheetApp.flush();
    return result;
  } finally {
    lock.releaseLock();
  }
}

function arrowWritePlayer_(sheet, input) {
  if (input.action !== 'updateProgress' && !arrowValidName_(input.username)) {
    return {success: false, error: 'invalidUsername'};
  }
  if (input.action === 'updateProgress' && (!Number.isInteger(input.levelsCompleted)
      || input.levelsCompleted < 0 || input.levelsCompleted > 2147483647)) {
    return {success: false, error: 'invalidProgress'};
  }
  const count = sheet.getLastRow() - 1;
  const modern = input.deviceId !== undefined;
  const deviceHash = modern ? arrowDeviceHash_(input.deviceId) : '';
  const byDevice = modern ? findPlayer_(sheet, DEVICE_COLUMN, deviceHash) : null;
  const byLegacy = input.playerId ? findPlayer_(sheet, 1, input.playerId) : null;
  if (modern && input.playerId && byDevice &&
      (!byLegacy || byDevice.getRow() !== byLegacy.getRow())) {
    return {success: false, error: 'RECOVERY_REQUIRED'};
  }
  const row = byDevice || byLegacy;
  const id = row ? String(sheet.getRange(row.getRow(), 1).getValue())
      : (input.playerId || Utilities.getUuid());
  const hash = arrowHash_(id, input.playerToken);
  if (input.action !== 'updateProgress' && (input.action !== 'register' || !row)) {
    const names = count > 0 ? sheet.getRange(2, 1, count, 3).getValues() : [];
    if (names.some(player => player[0] !== id &&
        String(player[2]).toLowerCase() === input.username.toLowerCase())) {
      return {success: false, error: 'usernameTaken'};
    }
  }
  if (!row) {
    if (input.action !== 'register') return {success: false, error: 'unknownPlayer'};
    const index = sheet.getLastRow() + 1;
    if (index > sheet.getMaxRows()) sheet.insertRowsAfter(sheet.getMaxRows(), 100);
    sheet.getRange(index, 3).setNumberFormat('@');
    if (modern) initializeDeviceColumn_(sheet);
    const values = [id, hash, input.username, 0];
    if (modern) values.push(deviceHash);
    sheet.getRange(index, 1, 1, values.length).setValues([values]);
    return modern ? {success: true, deviceId: input.deviceId, username: input.username,
      levelsCompleted: 0} : {success: true};
  }
  const index = row.getRow();
  const record = sheet.getRange(index, 2, 1, 3).getValues()[0];
  if (!arrowEquals_(String(record[0]), hash)) {
    return {success: false, error: modern ? 'RECOVERY_REQUIRED' : 'invalidCredentials'};
  }
  if (modern && input.action === 'register') {
    initializeDeviceColumn_(sheet);
    const binding = sheet.getRange(index, DEVICE_COLUMN);
    if (binding.getValue() && binding.getValue() !== deviceHash) return {success: false, error: 'RECOVERY_REQUIRED'};
    binding.setValue(deviceHash);
    return {success: true, deviceId: input.deviceId, username: String(record[1]),
      levelsCompleted: Number(record[2])};
  }
  if (input.action === 'updateName' && record[1] !== input.username) {
    sheet.getRange(index, 3).setNumberFormat('@').setValue(input.username);
  }
  if (input.action === 'updateProgress' && input.levelsCompleted > Number(record[2])) {
    sheet.getRange(index, 4).setValue(input.levelsCompleted);
  }
  return {success: true};
}

function arrowRankings_(sheet, id) {
  const count = sheet.getLastRow() - 1;
  const records = count > 0 ? sheet.getRange(2, 1, count, 4).getValues() : [];
  const ranked = records.filter(row => arrowValidId_(row[0])).sort((a, b) =>
    Number(b[3]) - Number(a[3]) || (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
    .map((row, i) => ({rank: i + 1, playerId: row[0], username: String(row[2]), levelsCompleted: Number(row[3])}));
  return {success: true, totalPlayers: ranked.length, topThree: ranked.slice(0, 3),
    leaderboard: ranked.slice(3, ARROW_MAX_CLASSIFICATION), myRank: ranked.find(player => player.playerId === id) || null};
}

function arrowValidId_(value) {
  return typeof value === 'string' && /^[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}$/.test(value);
}

function arrowValidName_(value) {
  return typeof value === 'string' && value === value.trim() && /^[A-Za-z0-9][A-Za-z0-9_ ]{2,19}$/.test(value);
}

function arrowHash_(id, token) {
  return Utilities.base64EncodeWebSafe(Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, id + ':' + token));
}

function arrowEquals_(a, b) {
  if (a.length !== b.length) return false;
  let difference = 0;
  for (let i = 0; i < a.length; i++) difference |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return difference === 0;
}
