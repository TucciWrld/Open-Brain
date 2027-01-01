import { renderToStaticMarkup } from 'react-dom/server';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';

vi.mock('@tauri-apps/api/core', () => ({ Channel: class {}, invoke: async () => ({ state: 'none', done: 0 }) }));
vi.mock('./PhoneVision', () => ({ CAM_CSS: '', openCam: vi.fn() }));
import { loadLink } from '../lib/phone';
import { pageBefore, PhoneSettings, WhatsNew, type SettingsPage } from './PhoneSettings';
import { NOTES } from '../lib/releaseNotes';

type Props = Parameters<typeof PhoneSettings>[0];
const settings: Props['settings'] = {
  accent: 'brainBlue', ears: 'browser', lang: 'en-IN', engine: 'ultron', browserVoice: '', kokoroVoice: 'bf_emma', rate: 1, model: 'ultron-free',
  replyStyle: 'short', callMe: 'sir', creator: '', autoListen: false, wakeWord: true, sensitivity: 3, pauseMs: 1600, bargeIn: true, look: 'orb', orb: 'neural',
};
const quiet: Props['updates'] = { mine: '1.0.6', update: null, step: 'none', percent: 0, error: '', open: false, close: vi.fn(), go: vi.fn(), show: vi.fn(), check: vi.fn() };
const color = (label: string) => ({ label, c: '#f00' });
const html = (page: SettingsPage, more: Partial<Props> = {}) =>
  renderToStaticMarkup(
    <PhoneSettings page={page} onPage={vi.fn()} settings={settings} update={vi.fn()} onReset={vi.fn()} onLook={vi.fn()}
      accents={{ brainBlue: color('Brain blue'), neon: color('Neon'), arc: color('Arc'), gold: color('Gold'), emerald: color('Emerald'), violet: color('Violet') }}
      pcVoices={[['bm_george', 'George'], ['bf_emma', 'Emma']]} phoneVoices={[]} link={loadLink()} linked={false} onLink={vi.fn()} onSave={vi.fn()}
      onScan={vi.fn()} onForget={vi.fn()} adhd={null} onAdhd={vi.fn()}
      updates={quiet} {...more} />,
  ).replace(/<style>.*?<\/style>/gs, '');

beforeEach(() => {
  const kept = new Map<string, string>();
  vi.stubGlobal('localStorage', { getItem: (k: string) => kept.get(k) ?? null, setItem: (k: string, v: string) => kept.set(k, v), removeItem: (k: string) => kept.delete(k) });
});
afterEach(() => vi.unstubAllGlobals());

it('lists every topic with its value now, About and help last', () => {
  const menu = html('menu');
  const names = [...menu.matchAll(/<b>(.*?)<\/b>/g)].map((m) => m[1]);
  expect(names).toEqual(['AI and keys', 'Your PC', 'Voice and language', 'Conversation', 'Look and theme', 'Background &amp; bubble', 'App Manager', 'About and help']);
  for (const now of ['Add a free key', 'Female, English (India)', 'Short replies, calls you sir', 'Neural orb, Brain blue', 'Version 1.0.6']) expect(menu).toContain(now);
});

it('marks About and help when a new version is out', () => {
  const update = { version: '1.0.6', url: '', sha256: '', mb: 38, news: [] } as unknown as Props['updates']['update'];
  expect(html('menu', { updates: { ...quiet, update } })).toContain('Version 1.0.6 is ready for you');
});

it('keeps every setting reachable', () => {
  const linked = { linked: true, adhd: false };
  const on: [SettingsPage, string[], Partial<Props>?][] = [
    ['ai', ['OpenRouter', 'NVIDIA', 'Google', 'Claude', 'OpenAI', 'Gemma on this phone', 'Another AI']],
    ['gemma', ['Download (2.5 GB']],
    ['other', ['API key', 'Model', 'API address']],
    ['pc', ['Standalone', 'Linked to my PC']],
    ['pc', ['Your PC answers with'], linked],
    ['voice', ['Language you speak', 'Male', 'Female', 'Speaking speed', 'Hey Brain']],
    ['voice', ['Voice engine', 'Emma'], linked],
    ['talk', ['Replies', 'Ultron calls you']],
    ['talk', ['ADHD mode'], linked],
    ['look', ['Neural orb', 'Web orb', 'Humanoid', 'aria-label="Violet"']],
    ['device', ['Floating Brain bubble', 'Default phone assistant', 'Hey Brain', 'Allow background operation']],
    ['apps', ['Installed apps', 'Search installed apps']],
    ['about', ['Check for updates', 'What’s new', 'What you can say', 'Report a problem', 'Privacy', 'Brain source code', 'Credits', 'Open-source notices', 'Reset settings']],
    ['notes', NOTES.map((n) => `Version ${n.version}`)],
  ];
  for (const [page, texts, more] of on) for (const t of texts) expect(html(page, more), page).toContain(t);
  expect(html('talk')).not.toContain('ADHD');
});

it('brands native Android settings as Brain and has no donation settings page', () => {
  vi.stubGlobal('window', { __TAURI_INTERNALS__: {} });
  vi.stubGlobal('navigator', { userAgent: 'Android' });
  expect(html('menu')).toContain('Background &amp; bubble');
  expect(html('voice')).toContain('Hey Brain');
  expect(html('about')).not.toContain('Nitish');
  expect(html('about')).not.toContain('donat');
});

it('goes back one page at a time', () => {
  expect(pageBefore('notes')).toBe('about');
  expect(pageBefore('gemma')).toBe('ai');
  expect(pageBefore('look')).toBe('menu');
  expect(pageBefore('apps')).toBe('menu');
  expect(pageBefore('menu')).toBeNull();
});

it('tells what is new after an update', () => {
  const card = renderToStaticMarkup(<WhatsNew notes={NOTES[0]} onClose={vi.fn()} />);
  expect(card).toContain(`What’s new in ${NOTES[0].version}`);
  for (const [name] of NOTES[0].items) expect(card).toContain(name);
});
