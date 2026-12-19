import { useEffect, useState } from "react";
import {
  cosmeticPreview,
  moonvaleEquip,
  moonvaleLink,
  moonvaleLogin,
  moonvaleLogout,
  onCoins,
  onMoonvaleRefresh,
  moonvaleStatus,
  openShop,
  type CosmeticKind,
  type MoonvaleMe,
  type MoonvaleStatus,
  type OwnedCosmetic,
} from "../lib/launcher";

const card = "rounded-xl bg-night-800/70 p-5 ring-1 ring-white/5";
const input =
  "w-full rounded-lg border border-white/10 bg-night-900 px-3 py-2 text-moon-100 outline-none focus:border-lantern-400";
const primary = "rounded-lg bg-lantern-300 px-4 py-2 font-semibold text-night-950 hover:bg-lantern-200 disabled:opacity-50";
const quiet = "rounded-lg px-3 py-1.5 text-sm text-moon-100/80 ring-1 ring-white/10 hover:bg-white/5 disabled:opacity-50";

const KINDS: { kind: CosmeticKind; label: string }[] = [
  { kind: "cape", label: "Capes" },
  { kind: "hat", label: "Hats" },
  { kind: "wings", label: "Wings" },
];

export function Cosmetics({ signedInMicrosoft }: { signedInMicrosoft: boolean }) {
  const [state, setState] = useState<MoonvaleStatus | null>(null);
  const [error, setError] = useState("");

  const refresh = () =>
    moonvaleStatus()
      .then(setState)
      .catch((e) => setError(String(e)));

  useEffect(() => {
    refresh();
    const stopCoins = onCoins((c) =>
      setState((s) =>
        s?.me ? { ...s, me: { ...s.me, coins: c.coins, today_coins: c.today_coins, today_minutes: c.today_minutes } } : s,
      ),
    );
    const stopRefresh = onMoonvaleRefresh(refresh);
    return () => {
      stopCoins.then((f) => f());
      stopRefresh.then((f) => f());
    };
  }, []);

  if (!state) return <p className="text-moon-100/60">Loading…</p>;

  if (!state.available) {
    return (
      <div className="max-w-xl space-y-4">
        <h1 className="text-2xl font-bold text-moon-50">Cosmetics</h1>
        <div className={card}>
          <p className="text-moon-100/80">Cosmetics aren't set up in this copy of the launcher yet.</p>
        </div>
      </div>
    );
  }

  return (
    <div className="max-w-3xl space-y-4">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-bold text-moon-50">Cosmetics</h1>
        <button className={quiet} onClick={() => openShop().catch((e) => setError(String(e)))}>
          Open the shop ↗
        </button>
      </div>
      {error && <p className="text-sm text-red-300">{error}</p>}
      {state.me ? (
        <SignedIn
          me={state.me}
          signedInMicrosoft={signedInMicrosoft}
          onChange={(me) => setState({ ...state, me })}
          onError={setError}
          onLogout={() => moonvaleLogout().then(refresh)}
          onFailed={refresh}
        />
      ) : (
        <SignIn onDone={(s) => { setError(""); setState(s); }} onError={setError} />
      )}
    </div>
  );
}

function SignIn({ onDone, onError }: { onDone: (s: MoonvaleStatus) => void; onError: (e: string) => void }) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    try {
      onDone(await moonvaleLogin(username, password));
    } catch (err) {
      onError(String(err));
    } finally {
      setPassword("");
      setBusy(false);
    }
  }

  return (
    <form onSubmit={submit} className={card + " max-w-md space-y-3"}>
      <h2 className="font-semibold text-moon-50">Sign in to your Moonvale account</h2>
      <p className="text-sm text-moon-100/60">
        Earn coins while you play, then spend them on capes, hats and wings. No account yet? Make one in the shop.
      </p>
      <input className={input} placeholder="Username" value={username} maxLength={16} autoComplete="username"
        onChange={(e) => setUsername(e.target.value)} />
      <input className={input} placeholder="Password" type="password" value={password} maxLength={128}
        autoComplete="current-password" onChange={(e) => setPassword(e.target.value)} />
      <button className={primary} disabled={busy || !username || !password}>{busy ? "Signing in…" : "Sign in"}</button>
    </form>
  );
}

function SignedIn(p: {
  me: MoonvaleMe;
  signedInMicrosoft: boolean;
  onChange: (me: MoonvaleMe) => void;
  onError: (e: string) => void;
  onLogout: () => void;
  /** an action failed: re-check the account (the sign-in may have expired) */
  onFailed: () => void;
}) {
  const { me } = p;
  const [busy, setBusy] = useState(false);

  async function link() {
    setBusy(true);
    try {
      const name = await moonvaleLink();
      p.onChange({ ...me, minecraft: { uuid: me.minecraft?.uuid ?? "", name } });
    } catch (e) {
      p.onError(String(e));
      p.onFailed();
    } finally {
      setBusy(false);
    }
  }

  async function wear(item: OwnedCosmetic, on: boolean) {
    setBusy(true);
    try {
      const updated = await moonvaleEquip(item.kind, on ? item.id : null);
      p.onChange({ ...updated, username: me.username });
    } catch (e) {
      p.onError(String(e));
      p.onFailed();
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <div className="grid grid-cols-3 gap-3">
        <div className={card}>
          <div className="text-3xl font-bold text-lantern-300">{me.coins}</div>
          <div className="text-sm text-moon-100/60">coins</div>
        </div>
        <div className={card}>
          <div className="text-3xl font-bold text-moon-50">{me.today_coins}</div>
          <div className="text-sm text-moon-100/60">earned today · {me.today_minutes} min played</div>
        </div>
        <div className={card}>
          <div className="truncate text-lg font-bold text-moon-50">{me.username}</div>
          <button className="text-sm text-moon-100/60 hover:text-moon-100" onClick={p.onLogout}>Sign out</button>
        </div>
      </div>

      <div className={card + " flex items-center justify-between gap-4"}>
        {me.minecraft ? (
          <p className="text-sm text-moon-100/80">
            Other Moonvale players see your cosmetics on <b className="text-moon-50">{me.minecraft.name}</b>.
          </p>
        ) : (
          <>
            <p className="text-sm text-moon-100/80">
              Link your Minecraft account so others can see your cosmetics.
              {!p.signedInMicrosoft && " Sign in with Microsoft in Settings first."}
            </p>
            <button className={primary} disabled={busy || !p.signedInMicrosoft} onClick={link}>Link</button>
          </>
        )}
      </div>

      {KINDS.map(({ kind, label }) => {
        const items = me.owned.filter((o) => o.kind === kind);
        return (
          <section key={kind}>
            <h2 className="mb-2 mt-4 text-sm font-semibold uppercase tracking-wider text-moon-100/50">{label}</h2>
            {items.length === 0 ? (
              <p className="text-sm text-moon-100/40">None yet.</p>
            ) : (
              <div className="grid grid-cols-4 gap-3">
                {items.map((item) => (
                  <Item key={item.id} item={item} busy={busy} onWear={(on) => wear(item, on)} />
                ))}
              </div>
            )}
          </section>
        );
      })}
      <p className="pt-2 text-xs text-moon-100/40">
        Cosmetics show in Minecraft 1.21.11 for now. Coins: earned while Minecraft is open through Moonvale.
      </p>
    </>
  );
}

function Item({ item, busy, onWear }: { item: OwnedCosmetic; busy: boolean; onWear: (on: boolean) => void }) {
  const [src, setSrc] = useState("");
  useEffect(() => {
    cosmeticPreview(item.preview).then(setSrc).catch(() => setSrc(""));
  }, [item.preview]);
  return (
    <div className={"flex flex-col items-center gap-2 rounded-xl bg-night-800/70 p-3 ring-1 " +
      (item.equipped ? "ring-lantern-400/60" : "ring-white/5")}>
      <div className="flex h-24 w-24 items-center justify-center rounded-lg bg-night-950/60">
        {src && <img src={src} alt="" className="max-h-24 max-w-24 [image-rendering:pixelated]" />}
      </div>
      <div className="text-center text-sm font-semibold text-moon-50">{item.name}</div>
      <button className={item.equipped ? quiet : primary + " !px-3 !py-1.5 text-sm"} disabled={busy}
        onClick={() => onWear(!item.equipped)}>
        {item.equipped ? "Take off" : "Wear"}
      </button>
    </div>
  );
}
