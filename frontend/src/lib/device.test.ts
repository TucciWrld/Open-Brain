import { describe, expect, it } from 'vitest';
import { filterDeviceApps, type DeviceApp } from './device';

const apps: DeviceApp[] = [
  { label: 'Chrome', packageName: 'com.android.chrome' },
  { label: 'Brain', packageName: 'com.tuccicybernation.brian' },
  { label: 'Files', packageName: 'com.google.android.documentsui' },
];

describe('filterDeviceApps', () => {
  it('matches app names and package IDs without case sensitivity', () => {
    expect(filterDeviceApps(apps, '  CHRO ')).toEqual([apps[0]]);
    expect(filterDeviceApps(apps, 'TUCCICYBERNATION')).toEqual([apps[1]]);
  });

  it('returns every app for a blank query and no apps for an unknown query', () => {
    expect(filterDeviceApps(apps, '  ')).toBe(apps);
    expect(filterDeviceApps(apps, 'missing')).toEqual([]);
  });
});
