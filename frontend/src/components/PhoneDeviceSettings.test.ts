import { describe, expect, it } from 'vitest';
import { wakeStatusDetail } from './PhoneDeviceSettings';
import type { DeviceState } from '../lib/device';

const base: DeviceState = {
  overlayAllowed: false,
  batteryExempt: false,
  bubbleRunning: false,
  assistantAvailable: false,
  assistantHeld: false,
  wakeAvailable: true,
  wakeEnabled: false,
  wakeActive: false,
};

describe('wakeStatusDetail', () => {
  it('does not claim the microphone is active just because background wake is enabled', () => {
    expect(wakeStatusDetail({ ...base, wakeEnabled: true })).toMatch(/not listening right now/i);
  });

  it('reports active microphone status only when Android reports the recognizer ready', () => {
    expect(wakeStatusDetail({ ...base, wakeEnabled: true, wakeActive: true })).toMatch(/microphone is active/i);
  });

  it('explains unavailable on-device recognition when wake is disabled', () => {
    expect(wakeStatusDetail({ ...base, wakeAvailable: false })).toMatch(/requires Android 12/i);
  });
});
