const SHEET_NAME = 'rope-escape';
const LEGACY_TAB_NAME = 'LeaderboardPlayers';
const DEVICE_COLUMN = 5;
const DEVICE_HEADER = 'deviceHash';
const MAX_CLASSIFICATION = 100;
const HEADERS = ['Player ID', 'Token hash', 'Username', 'Levels completed', DEVICE_HEADER];

function doPost(e) {
  const body = e && e.postData && e.postData.contents;
  if (!body || body.length > 2048) return json_({success: false, error: 'invalidRequest'});
  let input;
  try {
    input = JSON.parse(body);
  } catch (_) {
    return json_({success: false, error: 'invalidRequest'});
  }
  if (!input || input.sheetName !== SHEET_NAME) {
    return json_({success: false, error: 'invalidRequest'});
  }
  if (typeof input.deviceId !== 'string' || !/^[a-fA-F0-9]{1,16}$/.test(input.deviceId)) {
    return json_({success: false, error: 'invalidPlayer'});
  }
  input.deviceId = input.deviceId.toLowerCase();
  return json_(dispatch_(input));
}

function json_(value) {
  return ContentService.createTextOutput(JSON.stringify(value)).setMimeType(ContentService.MimeType.JSON);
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

function hash_(token) {
  const bytes = Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256,
      token, Utilities.Charset.UTF_8);
  return Utilities.base64Encode(bytes);
}

function dispatch_(input) {
  if (input.playerId !== undefined &&
      (input.action !== 'register' || !arrowValidId_(input.playerId))) {
    return {success: false, error: 'invalidPlayer'};
  }
  switch (input.action) {
    case 'leaderboard':
      return withPlayers_(sheet => {
        const cell = findPlayer_(sheet, DEVICE_COLUMN, arrowDeviceHash_(input.deviceId));
        const id = cell ? String(sheet.getRange(cell.getRow(), 1).getValue()) : '';
        return arrowRankings_(sheet, id);
      });
    case 'register':
    case 'updateName':
    case 'updateProgress':
      if (typeof input.playerToken !== 'string' || !/^[A-Za-z0-9_-]{32,128}$/.test(input.playerToken)) {
        return {success: false, error: 'invalidCredentials'};
      }
      return withPlayers_(sheet => arrowWritePlayer_(sheet, input));
    default:
      return {success: false, error: 'invalidAction'};
  }
}

function arrowDeviceHash_(device) {
  // Existing rows use this digest namespace. Keep their device bindings valid.
  return hash_('arrow-puzzle:device:' + device);
}

function withPlayers_(operation) {
  const lock = LockService.getScriptLock();
  try {
    lock.waitLock(10000);
    try {
      const id = PropertiesService.getScriptProperties().getProperty('SPREADSHEET_ID');
      if (!id) return {success: false, error: 'sheetUnavailable'};
      const spreadsheet = SpreadsheetApp.openById(id);
      const sheet = spreadsheet.getSheetByName(SHEET_NAME);
      // Require an explicit migration of existing rows. A fresh empty tab could hide real accounts.
      if (!sheet || spreadsheet.getSheetByName(LEGACY_TAB_NAME)) {
        return {success: false, error: 'sheetUnavailable'};
      }
      if (!sheet.getLastRow()) sheet.appendRow(HEADERS);
      const headers = sheet.getRange(1, 1, 1, HEADERS.length).getValues()[0];
      if (!HEADERS.slice(0, 4).every((header, index) => header === headers[index])
          || (headers[4] && headers[4] !== DEVICE_HEADER)) {
        return {success: false, error: 'sheetUnavailable'};
      }
      const result = operation(sheet);
      SpreadsheetApp.flush();
      return result;
    } finally {
      lock.releaseLock();
    }
  } catch (_) {
    return {success: false, error: 'unavailable'};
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
  const deviceHash = arrowDeviceHash_(input.deviceId);
  const byDevice = findPlayer_(sheet, DEVICE_COLUMN, deviceHash);
  const byLegacy = input.playerId ? findPlayer_(sheet, 1, input.playerId) : null;
  if (input.playerId && (!byLegacy || (byDevice && byDevice.getRow() !== byLegacy.getRow()))) {
    return {success: false, error: 'RECOVERY_REQUIRED'};
  }
  const row = byDevice || byLegacy;
  const id = row ? String(sheet.getRange(row.getRow(), 1).getValue())
      : Utilities.getUuid();
  const hash = arrowHash_(id, input.playerToken);
  if (row) {
    const storedHash = sheet.getRange(row.getRow(), 2).getValue();
    if (!arrowEquals_(String(storedHash), hash)) return {success: false, error: 'RECOVERY_REQUIRED'};
  }
  if ((!row && input.action === 'register') || input.action === 'updateName') {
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
    initializeDeviceColumn_(sheet);
    const values = [id, hash, input.username, 0, deviceHash];
    sheet.getRange(index, 1, 1, values.length).setValues([values]);
    return {success: true, deviceId: input.deviceId, username: input.username, levelsCompleted: 0};
  }
  const index = row.getRow();
  const record = sheet.getRange(index, 2, 1, 3).getValues()[0];
  if (input.action === 'register') {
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
  const sorted = records.filter(row => arrowValidId_(row[0])).sort((a, b) =>
    Number(b[3]) - Number(a[3]) || (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0));
  const current = sorted.findIndex(row => row[0] === id);
  const publicRow = (row, index) => ({
    rank: index + 1, username: String(row[2]), levelsCompleted: Number(row[3])
  });
  const ranked = sorted.slice(0, MAX_CLASSIFICATION).map(publicRow);
  return {success: true, totalPlayers: sorted.length, topThree: ranked.slice(0, 3),
    leaderboard: ranked, myRank: current < 0 ? null : publicRow(sorted[current], current)};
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
