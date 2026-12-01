import React, { useEffect, useState } from 'react';
import { signInWithPopup, signInWithRedirect, signOut } from 'firebase/auth';
import {
  ArrowRight,
  Calendar,
  Camera,
  CheckCircle2,
  Globe,
  Lock,
  Mail,
  ShieldCheck,
  Sparkles,
  Zap
} from 'lucide-react';
import { auth, googleProvider } from '../services/firebase';
import {
  isUsernameAvailable,
  saveProfileAndReserveUsername
} from '../services/connectroService';
import { compressImageToDataUri } from '../services/mediaUtils';
import {
  MONTH_NAMES,
  generateUsernameSuggestions,
  maxDaysInMonth,
  normalizeUsername,
  validateBirthDate,
  validateUsername
} from '../services/usernameUtils';
import {
  type AccountPrivacy,
  type UserProfile,
  daysUntilUsernameChange
} from '../types/models';
import { AvatarView, ErrorAlert } from './CommonUi';

const LAST_EMAIL_KEY = 'connectro_last_signed_in_email';

export const WelcomeScreen: React.FC<{ onGetStarted: () => void }> = ({ onGetStarted }) => (
  <div className="min-h-screen w-full bg-gradient-to-b from-[#071124] via-[#0B489B] to-[#090E1A] text-white flex items-center justify-center p-5">
    <div className="w-full max-w-xl flex flex-col justify-between gap-7 py-4">
      <div>
        <div className="flex items-center gap-3 mb-6">
          <img
            src="/assets/img_connectro_icon_fg.jpg"
            alt="Connectro"
            className="w-11 h-11 rounded-2xl object-cover shadow-lg"
          />
          <span className="text-2xl font-bold tracking-tight">Connectro</span>
          <span className="ml-auto text-xs px-2.5 py-1 rounded-full bg-white/10 border border-white/15 text-cyan-300 font-medium">
            Web &amp; Mobile Synced
          </span>
        </div>

        <img
          src="/assets/img_welcome_hero.jpg"
          alt="Connectro social messaging"
          className="w-full h-52 sm:h-60 object-cover rounded-3xl shadow-2xl border border-white/10 mb-7"
        />

        <h1 className="text-3xl sm:text-4xl font-extrabold leading-tight mb-3">
          Messaging built for fast, expressive connections.
        </h1>
        <p className="text-white/80 text-base mb-6">
          Real-time 1:1 &amp; group chats, crystal-clear voice notes, 24-hour HD stories, voice calls, and verified identities synced live across your phone &amp; browser.
        </p>

        <div className="space-y-3">
          {[
            {
              icon: Zap,
              title: 'Instant Real-Time Delivery',
              desc: 'Live typing, delivered/seen receipts, voice waveforms & media'
            },
            {
              icon: Sparkles,
              title: '24-Hour Ephemeral Stories',
              desc: 'Full HD stories with custom text & stickers, public or followers-only'
            },
            {
              icon: ShieldCheck,
              title: 'Privacy-First Controls',
              desc: 'Public or private accounts, unique @handles & verified badges'
            }
          ].map((item) => (
            <div
              key={item.title}
              className="flex items-center gap-3.5 p-3.5 rounded-2xl bg-white/10 backdrop-blur-sm border border-white/10"
            >
              <div className="w-10 h-10 rounded-full bg-[#00C2A8]/20 text-[#00C2A8] flex items-center justify-center shrink-0">
                <item.icon size={20} />
              </div>
              <div>
                <div className="font-semibold text-sm">{item.title}</div>
                <div className="text-xs text-white/75">{item.desc}</div>
              </div>
            </div>
          ))}
        </div>
      </div>

      <button
        type="button"
        onClick={onGetStarted}
        className="w-full h-14 rounded-2xl bg-[#1E6FFF] hover:bg-[#1558D6] font-semibold text-base flex items-center justify-center gap-2 shadow-xl shadow-blue-600/30 transition cursor-pointer"
      >
        <span>Get Started</span>
        <ArrowRight size={20} />
      </button>
    </div>
  </div>
);

export const GoogleSignInScreen: React.FC<{
  onBack: () => void;
  externalError?: string | null;
  onClearExternalError?: () => void;
}> = ({ onBack, externalError, onClearExternalError }) => {
  const [quickEmail, setQuickEmail] = useState(() => localStorage.getItem(LAST_EMAIL_KEY) || '');
  const [loading, setLoading] = useState(false);
  const [quickLoading, setQuickLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [popupBlockedHint, setPopupBlockedHint] = useState(false);

  const displayError = error || externalError || null;

  const launchGoogleAuth = async (loginHint?: string) => {
    setError(null);
    setPopupBlockedHint(false);
    onClearExternalError?.();
    const provider = googleProvider;
    if (loginHint) {
      provider.setCustomParameters({ prompt: 'select_account', login_hint: loginHint });
    } else {
      provider.setCustomParameters({ prompt: 'select_account' });
    }

    try {
      const cred = await signInWithPopup(auth, provider);
      sessionStorage.removeItem('connectro_redirect_pending');
      if (cred.user.email) {
        localStorage.setItem(LAST_EMAIL_KEY, cred.user.email.toLowerCase());
      }
      if (loginHint && cred.user.email && cred.user.email.toLowerCase() !== loginHint.toLowerCase()) {
        await signOut(auth);
        setError(
          `You selected "${cred.user.email}" instead of "${loginHint}". Please select "${loginHint}" or use Continue with Google.`
        );
      }
    } catch (err: unknown) {
      const code = (err as { code?: string })?.code || '';
      const msg = err instanceof Error ? err.message : 'Google Sign-In failed.';
      if (code === 'auth/popup-blocked') {
        setPopupBlockedHint(true);
        setError(
          'Your browser blocked the Google sign-in popup. Please allow popups for this site (click the popup icon in the address bar) and tap "Continue with Google" again.'
        );
      } else if (code === 'auth/unauthorized-domain') {
        setError(
          `Domain "${window.location.hostname}" is not yet authorized in Firebase Auth. Add "${window.location.hostname}" under Firebase Console -> Authentication -> Settings -> Authorized domains.`
        );
      } else if (code === 'auth/popup-closed-by-user' || code === 'auth/cancelled-popup-request') {
        setError('Sign-in popup was closed. Click Continue with Google to try again.');
      } else {
        setError(msg);
      }
    }
  };

  const handleExplicitRedirect = async () => {
    setError(null);
    onClearExternalError?.();
    sessionStorage.setItem('connectro_redirect_pending', '1');
    try {
      await signInWithRedirect(auth, googleProvider);
    } catch (redErr: unknown) {
      sessionStorage.removeItem('connectro_redirect_pending');
      setError(redErr instanceof Error ? redErr.message : 'Redirect sign-in failed.');
    }
  };

  const handleContinueGoogle = async () => {
    setLoading(true);
    await launchGoogleAuth();
    setLoading(false);
  };

  const handleQuickLogin = async (e: React.FormEvent) => {
    e.preventDefault();
    const normalized = quickEmail.trim().toLowerCase();
    setError(null);
    onClearExternalError?.();
    if (!normalized || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(normalized)) {
      setError('Please enter a valid Gmail address.');
      return;
    }
    setQuickLoading(true);
    // Keep popup triggered synchronously on form submit so mobile/Safari/Chrome never blocks it!
    await launchGoogleAuth(normalized);
    setQuickLoading(false);
  };

  return (
    <div className="min-h-screen w-full flex items-center justify-center p-5 bg-[var(--bg-app)]">
      <div className="w-full max-w-md bg-[var(--bg-surface)] border border-[var(--border-subtle)] rounded-3xl p-6 sm:p-8 shadow-xl space-y-5">
        <button
          type="button"
          onClick={onBack}
          className="text-sm font-semibold text-slate-500 hover:text-slate-800 dark:hover:text-slate-200 cursor-pointer"
        >
          &larr; Back
        </button>

        <div className="flex items-center gap-3.5">
          <img
            src="/assets/img_connectro_icon_fg.jpg"
            alt="Connectro"
            className="w-14 h-14 rounded-2xl object-cover"
          />
          <div>
            <h2 className="text-2xl font-bold">Sign in to Connectro</h2>
            <p className="text-xs sm:text-sm text-[var(--text-secondary)]">
              One account across Android &amp; Web
            </p>
          </div>
        </div>

        <button
          type="button"
          disabled={loading || quickLoading}
          onClick={handleContinueGoogle}
          className="w-full h-13 rounded-2xl bg-[#1E6FFF] hover:bg-[#1558D6] disabled:opacity-60 text-white font-semibold flex items-center justify-center gap-2.5 shadow-lg shadow-blue-600/20 transition cursor-pointer"
        >
          {loading ? (
            <span>Connecting to Google...</span>
          ) : (
            <>
              <span className="w-6 h-6 rounded-full bg-white text-[#1E6FFF] font-black text-sm flex items-center justify-center">
                G
              </span>
              <span>Continue with Google</span>
            </>
          )}
        </button>

        <div className="flex items-center gap-3 text-[11px] font-semibold text-[var(--text-secondary)]">
          <div className="flex-1 h-px bg-[var(--border-subtle)]" />
          <span>OR QUICK GMAIL LOGIN</span>
          <div className="flex-1 h-px bg-[var(--border-subtle)]" />
        </div>

        <form
          onSubmit={handleQuickLogin}
          className="p-4 rounded-2xl bg-[var(--bg-surface-variant)]/60 border border-[var(--border-subtle)] space-y-3"
        >
          <div>
            <div className="text-sm font-semibold">Sign in directly with your Gmail</div>
            <p className="text-xs text-[var(--text-secondary)] mt-0.5">
              Loads all your chats, profile, stories &amp; database instantly.
            </p>
          </div>
          <div className="relative">
            <Mail size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--text-secondary)]" />
            <input
              type="email"
              value={quickEmail}
              onChange={(e) => {
                setQuickEmail(e.target.value);
                setError(null);
                onClearExternalError?.();
              }}
              placeholder="example@gmail.com"
              className="w-full pl-10 pr-3.5 py-2.5 rounded-xl bg-[var(--bg-surface)] border border-[var(--border-subtle)] text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
            />
          </div>
          <button
            type="submit"
            disabled={loading || quickLoading}
            className="w-full py-2.5 rounded-xl border border-[#1E6FFF] text-[#1E6FFF] hover:bg-[#1E6FFF]/10 font-semibold text-sm transition cursor-pointer"
          >
            {quickLoading ? 'Connecting...' : 'Login with Gmail'}
          </button>
        </form>

        {displayError && (
          <ErrorAlert
            message={displayError}
            onDismiss={() => {
              setError(null);
              setPopupBlockedHint(false);
              onClearExternalError?.();
            }}
          />
        )}

        {popupBlockedHint && (
          <button
            type="button"
            onClick={handleExplicitRedirect}
            className="w-full py-2.5 rounded-xl bg-[var(--bg-surface-variant)] hover:bg-[var(--bg-surface-variant)]/80 text-xs font-semibold text-[var(--text-primary)] transition cursor-pointer"
          >
            Still blocked? Try Redirect Sign-In instead
          </button>
        )}
      </div>
    </div>
  );
};

export const BannedScreen: React.FC = () => (
  <div className="min-h-screen flex items-center justify-center p-6 bg-[var(--bg-app)]">
    <div className="max-w-md w-full bg-[var(--bg-surface)] border border-red-500/30 rounded-3xl p-7 text-center space-y-4">
      <div className="w-14 h-14 mx-auto rounded-full bg-red-500/15 text-red-500 flex items-center justify-center">
        <Lock size={28} />
      </div>
      <h2 className="text-xl font-bold">Account Suspended</h2>
      <p className="text-sm text-[var(--text-secondary)]">
        Your Connectro account has been suspended by moderation administrators due to policy violations.
      </p>
      <button
        type="button"
        onClick={() => signOut(auth)}
        className="w-full py-3 rounded-xl bg-red-500 hover:bg-red-600 text-white font-semibold cursor-pointer"
      >
        Sign Out
      </button>
    </div>
  </div>
);

export const ProfileSetupForm: React.FC<{
  user: UserProfile;
  isEditing: boolean;
  onSaved: () => void;
  onCancel?: () => void;
}> = ({ user, isEditing, onSaved, onCancel }) => {
  const [displayName, setDisplayName] = useState(user.displayName || '');
  const [username, setUsername] = useState(user.username || '');
  const [birthDay, setBirthDay] = useState(Math.min(31, Math.max(1, user.birthDay || 1)));
  const [birthMonth, setBirthMonth] = useState(Math.min(12, Math.max(1, user.birthMonth || 1)));
  const [birthYear, setBirthYear] = useState(String(user.birthYear || 2000));
  const [bio, setBio] = useState(user.bio || '');
  const [privacy, setPrivacy] = useState<AccountPrivacy>(user.accountPrivacy || 'PUBLIC');
  const [avatarData, setAvatarData] = useState(user.avatarData || '');

  const [checkingUsername, setCheckingUsername] = useState(false);
  const [usernameStatus, setUsernameStatus] = useState<string | null>(null);
  const [usernameAvailable, setUsernameAvailable] = useState<boolean | null>(null);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const cooldownDays = isEditing ? daysUntilUsernameChange(user) : 0;
  const canEditUsername = !isEditing || !user.username || cooldownDays === 0;

  const [suggestions] = useState(() =>
    !isEditing ? generateUsernameSuggestions(user.displayName, user.uid) : []
  );

  const numericYear = Math.min(2025, Math.max(1900, parseInt(birthYear, 10) || 2000));
  const maxDay = maxDaysInMonth(birthMonth, numericYear);

  useEffect(() => {
    if (birthDay > maxDay) setBirthDay(maxDay);
  }, [birthMonth, numericYear, maxDay, birthDay]);

  useEffect(() => {
    if (!canEditUsername) {
      setUsernameAvailable(true);
      setUsernameStatus(null);
      return;
    }
    const clean = normalizeUsername(username);
    if (!clean) {
      setUsernameStatus(null);
      setUsernameAvailable(null);
      return;
    }
    const err = validateUsername(clean);
    if (err) {
      setUsernameStatus(err);
      setUsernameAvailable(false);
      return;
    }
    let cancelled = false;
    const timer = setTimeout(async () => {
      setCheckingUsername(true);
      try {
        const ok = await isUsernameAvailable(clean, user.uid);
        if (!cancelled) {
          setUsernameAvailable(ok);
          setUsernameStatus(ok ? `@${clean} is available` : `@${clean} is already taken`);
        }
      } catch {
        if (!cancelled) {
          setUsernameAvailable(null);
          setUsernameStatus('Could not verify availability');
        }
      } finally {
        if (!cancelled) setCheckingUsername(false);
      }
    }, 350);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [username, user.uid, canEditUsername]);

  const handleAvatarPick = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setError(null);
    try {
      const encoded = await compressImageToDataUri(file, 512, 140_000);
      setAvatarData(encoded.dataUri);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not process image');
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    const yr = parseInt(birthYear, 10);
    if (!Number.isFinite(yr)) {
      setError('Enter a valid birth year (1900–2025).');
      return;
    }
    const dobErr = validateBirthDate(birthDay, birthMonth, yr);
    if (dobErr) {
      setError(dobErr);
      return;
    }
    setSaving(true);
    try {
      await saveProfileAndReserveUsername({
        displayName,
        newUsername: canEditUsername ? username : user.username,
        oldUsername: user.username,
        birthDay,
        birthMonth,
        birthYear: yr,
        bio,
        avatarData,
        privacy,
        isBanned: user.banned
      });
      onSaved();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to save profile');
    } finally {
      setSaving(false);
    }
  };

  return (
    <form onSubmit={handleSubmit} className="space-y-5">
      <div className="flex flex-col items-center gap-2">
        <div className="relative">
          <AvatarView avatarData={avatarData} displayName={displayName || 'User'} size="xl" />
          <label className="absolute bottom-0 right-0 w-9 h-9 rounded-full bg-[#1E6FFF] text-white flex items-center justify-center shadow-lg cursor-pointer hover:bg-[#1558D6]">
            <Camera size={16} />
            <input type="file" accept="image/*" className="hidden" onChange={handleAvatarPick} />
          </label>
        </div>
        <span className="text-xs text-[var(--text-secondary)]">Tap camera to upload photo</span>
      </div>

      <div>
        <label className="block text-xs font-semibold mb-1.5">Display Name</label>
        <input
          type="text"
          value={displayName}
          onChange={(e) => setDisplayName(e.target.value.slice(0, 80))}
          required
          className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
        />
      </div>

      <div>
        <label className="block text-xs font-semibold mb-1.5">Unique Username</label>
        <div className="relative">
          <span className="absolute left-3.5 top-1/2 -translate-y-1/2 text-sm text-[var(--text-secondary)] font-semibold">
            @
          </span>
          <input
            type="text"
            value={username}
            disabled={!canEditUsername}
            onChange={(e) => canEditUsername && setUsername(normalizeUsername(e.target.value))}
            placeholder="username"
            className="w-full pl-8 pr-3.5 py-2.5 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm disabled:opacity-60 focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
          />
        </div>
        {!canEditUsername ? (
          <p className="text-xs text-amber-600 dark:text-amber-400 mt-1.5">
            Username can be changed once every 60 days ({cooldownDays} day{cooldownDays > 1 ? 's' : ''} remaining).
          </p>
        ) : (
          <>
            {checkingUsername && <p className="text-xs text-[var(--text-secondary)] mt-1">Checking availability...</p>}
            {usernameStatus && !checkingUsername && (
              <p
                className={`text-xs mt-1 flex items-center gap-1 ${
                  usernameAvailable ? 'text-emerald-600 dark:text-emerald-400' : 'text-red-500'
                }`}
              >
                {usernameAvailable && <CheckCircle2 size={13} />}
                <span>{usernameStatus}</span>
              </p>
            )}
            {!isEditing && suggestions.length > 0 && (
              <div className="mt-2.5">
                <div className="text-[11px] font-semibold text-[var(--text-secondary)] mb-1.5">
                  Suggested usernames
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {suggestions.map((sug) => (
                    <button
                      key={sug}
                      type="button"
                      onClick={() => setUsername(sug)}
                      className="px-2.5 py-1 rounded-full text-xs font-medium bg-[#1E6FFF]/10 text-[#1E6FFF] hover:bg-[#1E6FFF]/20 transition cursor-pointer"
                    >
                      @{sug}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </>
        )}
      </div>

      <div>
        <label className="flex items-center gap-1.5 text-xs font-semibold mb-1.5">
          <Calendar size={14} className="text-[#1E6FFF]" />
          <span>Birth Date (Day / Month / Year)</span>
        </label>
        <div className="grid grid-cols-3 gap-2">
          <select
            value={birthDay}
            onChange={(e) => setBirthDay(Number(e.target.value))}
            aria-label="Birth Day"
            className="px-2.5 py-2.5 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
          >
            {Array.from({ length: maxDay }, (_, i) => i + 1).map((d) => (
              <option key={d} value={d}>
                {d}
              </option>
            ))}
          </select>
          <select
            value={birthMonth}
            onChange={(e) => setBirthMonth(Number(e.target.value))}
            aria-label="Birth Month"
            className="px-2.5 py-2.5 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
          >
            {MONTH_NAMES.map((m, i) => (
              <option key={m} value={i + 1}>
                {m}
              </option>
            ))}
          </select>
          <input
            type="number"
            min={1900}
            max={2025}
            value={birthYear}
            onChange={(e) => setBirthYear(e.target.value.slice(0, 4))}
            placeholder="Year"
            aria-label="Birth Year"
            className="px-3 py-2.5 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm"
          />
        </div>
      </div>

      <div>
        <label className="block text-xs font-semibold mb-1.5">Bio</label>
        <textarea
          rows={3}
          value={bio}
          onChange={(e) => setBio(e.target.value.slice(0, 300))}
          placeholder="Tell people a little about you..."
          className="w-full px-3.5 py-2.5 rounded-xl bg-[var(--bg-surface-variant)]/50 border border-[var(--border-subtle)] text-sm resize-none focus:outline-none focus:ring-2 focus:ring-[#1E6FFF]"
        />
      </div>

      <div>
        <label className="block text-xs font-semibold mb-1.5">Account Privacy</label>
        <div className="grid grid-cols-2 gap-2.5">
          {(['PUBLIC', 'PRIVATE'] as AccountPrivacy[]).map((mode) => {
            const active = privacy === mode;
            return (
              <button
                key={mode}
                type="button"
                onClick={() => setPrivacy(mode)}
                className={`p-3 rounded-2xl border text-left transition cursor-pointer ${
                  active
                    ? 'border-[#1E6FFF] bg-[#1E6FFF]/10'
                    : 'border-[var(--border-subtle)] hover:bg-[var(--bg-surface-variant)]/40'
                }`}
              >
                <div className="flex items-center gap-2 font-semibold text-sm">
                  {mode === 'PUBLIC' ? <Globe size={16} /> : <Lock size={16} />}
                  <span>{mode === 'PUBLIC' ? 'Public' : 'Private'}</span>
                </div>
                <div className="text-[11px] text-[var(--text-secondary)] mt-1">
                  {mode === 'PUBLIC' ? 'Anyone can follow & see stories' : 'Approve follow requests'}
                </div>
              </button>
            );
          })}
        </div>
      </div>

      {error && <ErrorAlert message={error} onDismiss={() => setError(null)} />}

      <div className="flex gap-2.5 pt-2">
        {onCancel && (
          <button
            type="button"
            onClick={onCancel}
            className="flex-1 py-3 rounded-xl border border-[var(--border-subtle)] font-semibold text-sm cursor-pointer"
          >
            Cancel
          </button>
        )}
        <button
          type="submit"
          disabled={saving}
          className="flex-1 py-3 rounded-xl bg-[#1E6FFF] hover:bg-[#1558D6] disabled:opacity-60 text-white font-semibold text-sm shadow-lg shadow-blue-600/20 cursor-pointer"
        >
          {saving ? 'Saving...' : isEditing ? 'Save Changes' : 'Complete Setup'}
        </button>
      </div>
    </form>
  );
};
