import { useEffect, useMemo, useState } from 'react';
import { ExternalLink, Search } from 'lucide-react';
import { filterDeviceApps, launchDeviceApp, listDeviceApps, openDeviceAppSettings, type DeviceApp } from '../lib/device';

export function PhoneAppManager() {
  const [apps, setApps] = useState<DeviceApp[]>([]);
  const [query, setQuery] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  useEffect(() => {
    let cancelled = false;
    listDeviceApps()
      .then((result) => {
        if (!cancelled) setApps(result);
      })
      .catch((reason: unknown) => {
        if (!cancelled) setError(reason instanceof Error ? reason.message : String(reason));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => { cancelled = true; };
  }, []);

  const filtered = useMemo(() => filterDeviceApps(apps, query), [apps, query]);

  const run = async (app: DeviceApp, action: () => Promise<void>) => {
    setBusy(app.packageName);
    setError('');
    setMessage('');
    try {
      await action();
      setMessage(`Android accepted the request for ${app.label}.`);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : String(reason));
    } finally {
      setBusy(null);
    }
  };

  return (
    <section aria-label="Installed apps">
      <p className="jv-hint">Apps shown here are launchable apps Android makes visible to Brain. Brain can open an app or its Android settings; it will not change or uninstall apps.</p>
      <label className="phone-app-search">
        <Search size={18} aria-hidden="true" />
        <span className="sr-only">Search apps</span>
        <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search installed apps" />
      </label>
      {loading && <p className="jv-hint" role="status">Loading apps…</p>}
      {!loading && !error && filtered.length === 0 && (
        <p className="jv-hint" role="status">{apps.length ? 'No apps match that search.' : 'Android did not report any launchable apps.'}</p>
      )}
      {error && <p className="jv-hint" role="alert">{error}</p>}
      {message && <p className="jv-hint" role="status">{message}</p>}
      <div className="phone-app-list">
        {filtered.map((app) => (
          <article className="phone-app-row" key={app.packageName}>
            <div className="phone-app-label">
              <strong>{app.label}</strong>
              <small>{app.packageName}</small>
            </div>
            <button
              type="button"
              className="jv-reset"
              disabled={busy !== null}
              onClick={() => void run(app, () => launchDeviceApp(app.packageName))}
            >
              Open
            </button>
            <button
              type="button"
              className="phone-app-settings"
              aria-label={`Open ${app.label} settings`}
              disabled={busy !== null}
              onClick={() => void run(app, () => openDeviceAppSettings(app.packageName))}
            >
              <ExternalLink size={16} aria-hidden="true" />
            </button>
          </article>
        ))}
      </div>
    </section>
  );
}
