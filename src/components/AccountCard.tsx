import { useState } from "react";
import { loginCancel, loginFinish, loginStart, logout, openLoginPage, type LoginCode, type Profile } from "../lib/launcher";

type Props = {
  account: Profile | null;
  onChange: (account: Profile | null) => void;
};

const card = "rounded-xl bg-night-800/70 p-5 ring-1 ring-white/5";
const button =
  "rounded-lg px-4 py-2 text-sm font-semibold transition hover:brightness-110 active:scale-[0.98] disabled:opacity-60";

/**
 * Microsoft sign-in ("device code" flow):
 * Moonvale shows a short code, the player types it at microsoft.com/link and signs in there.
 * Moonvale never sees their password.
 */
export function AccountCard({ account, onChange }: Props) {
  const [code, setCode] = useState<LoginCode | null>(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [copied, setCopied] = useState(false);

  async function signIn() {
    setError("");
    setBusy(true);
    try {
      const c = await loginStart();
      setCode(c);
      await navigator.clipboard.writeText(c.userCode).then(() => setCopied(true), () => {});
      await openLoginPage().catch(() => {}); // they can still type the address themselves
      onChange(await loginFinish());
    } catch (e) {
      if (String(e) !== "Sign-in cancelled") setError(String(e));
    } finally {
      setCode(null);
      setCopied(false);
      setBusy(false);
    }
  }

  async function cancel() {
    await loginCancel();
    setCode(null);
    setBusy(false);
  }

  async function signOut() {
    await logout();
    onChange(null);
  }

  if (account) {
    return (
      <div className={card + " flex items-center justify-between"}>
        <div>
          <div className="font-semibold text-moon-50">{account.name}</div>
          <div className="text-sm text-moon-100/50">Signed in with Microsoft</div>
        </div>
        <button onClick={signOut} className={button + " bg-night-700 text-moon-100"}>
          Sign out
        </button>
      </div>
    );
  }

  return (
    <div className={card}>
      <div className="font-semibold text-moon-50">Microsoft account</div>

      {code ? (
        <div className="mt-3 space-y-3">
          <p className="text-sm text-moon-100/70">
            Your browser opened <span className="text-glow-200">microsoft.com/link</span>. Enter this code there
            {copied ? " (it's already copied)" : ""}:
          </p>
          <div className="rounded-lg bg-night-900 py-3 text-center font-mono text-3xl font-bold tracking-[0.3em] text-glow-200 select-all">
            {code.userCode}
          </div>
          <div className="flex items-center gap-3">
            <span className="flex-1 text-sm text-moon-100/50">Waiting for you to finish signing in…</span>
            <button onClick={openLoginPage} className={button + " bg-night-700 text-moon-100"}>
              Open page again
            </button>
            <button onClick={cancel} className={button + " bg-night-700 text-moon-100"}>
              Cancel
            </button>
          </div>
        </div>
      ) : (
        <>
          <p className="mt-1 text-sm text-moon-100/50">
            Sign in to play online. You sign in on Microsoft's own website — Moonvale never sees your password.
          </p>
          <button
            onClick={signIn}
            disabled={busy}
            className={button + " mt-4 bg-gradient-to-b from-glow-300 to-glow-400 text-night-950"}
          >
            {busy ? "Starting…" : "Sign in with Microsoft"}
          </button>
        </>
      )}

      {error && <p className="mt-3 text-sm text-red-300">{error}</p>}
    </div>
  );
}
