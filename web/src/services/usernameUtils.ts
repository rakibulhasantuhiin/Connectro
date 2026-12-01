const ALLOWED_REGEX = /^[a-z0-9_]{3,30}$/;

export const MONTH_NAMES = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December'
];

export function normalizeUsername(input: string): string {
  return input
    .toLowerCase()
    .replace(/ /g, '_')
    .replace(/[^a-z0-9_]/g, '')
    .slice(0, 30);
}

export function validateUsername(username: string): string | null {
  if (username.length < 3) return 'Username must be at least 3 characters.';
  if (username.length > 30) return 'Username must be 30 characters or less.';
  if (/[A-Z]/.test(username)) return 'Usernames must be lowercase only.';
  if (username.includes(' ')) return 'Usernames cannot contain spaces.';
  if (!ALLOWED_REGEX.test(username)) {
    return 'Only lowercase letters (a-z), numbers (0-9), and underscores (_) are allowed.';
  }
  return null;
}

export function generateUsernameSuggestions(displayName?: string | null, seedUid = ''): string[] {
  const raw = (displayName || 'connectro_user').trim();
  const parts = raw
    .toLowerCase()
    .replace(/[^a-z0-9\s]/g, '')
    .split(/\s+/)
    .filter(Boolean);

  const first = (parts[0] || 'user').slice(0, 12) || 'user';
  const last = parts[1]?.slice(0, 12);
  const joined = parts.join('').slice(0, 18) || 'connectro_user';
  const underscored = parts.join('_').slice(0, 20) || 'connectro_user';
  const uidSuffix = seedUid.toLowerCase().replace(/[^a-z0-9]/g, '').slice(0, 3) || '01';

  const rand = (min: number, max: number) => Math.floor(Math.random() * (max - min)) + min;

  const candidates = new Set<string>();
  if (underscored.length >= 3) candidates.add(underscored);
  if (joined.length >= 3) candidates.add(joined);
  if (last) {
    candidates.add(`${first}_${last}_1`);
    candidates.add(`${first.slice(0, 1)}_${last}`);
    candidates.add(`${last}_${first}`);
  }
  candidates.add(`${first}_${rand(10, 99)}`);
  candidates.add(`${underscored}_${rand(100, 999)}`);
  candidates.add(`real_${first}_${uidSuffix}`);
  candidates.add(`${first}_connect`);
  candidates.add(`its_${underscored}`.slice(0, 26));
  candidates.add(`${first}_${rand(1000, 9999)}`);

  return Array.from(candidates)
    .map(normalizeUsername)
    .filter((u) => validateUsername(u) === null)
    .slice(0, 8);
}

export function maxDaysInMonth(month: number, year: number): number {
  if ([1, 3, 5, 7, 8, 10, 12].includes(month)) return 31;
  if ([4, 6, 9, 11].includes(month)) return 30;
  if (month === 2) {
    const isLeap = (year % 4 === 0 && year % 100 !== 0) || year % 400 === 0;
    return isLeap ? 29 : 28;
  }
  return 31;
}

export function validateBirthDate(day: number, month: number, year: number): string | null {
  if (year < 1900 || year > 2025) return 'Enter a valid birth year (1900–2025).';
  if (month < 1 || month > 12) return 'Select a valid birth month (1–12).';
  const maxDay = maxDaysInMonth(month, year);
  if (day < 1 || day > maxDay) {
    return `${MONTH_NAMES[month - 1]} ${year} has at most ${maxDay} days.`;
  }
  return null;
}
