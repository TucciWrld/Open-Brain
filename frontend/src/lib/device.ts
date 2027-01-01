import { invoke } from '@tauri-apps/api/core';

export type DeviceState = {
  overlayAllowed: boolean;
  batteryExempt: boolean;
  bubbleRunning: boolean;
  assistantAvailable: boolean;
  assistantHeld: boolean;
  wakeAvailable: boolean;
  wakeEnabled: boolean;
  wakeActive: boolean;
};

export type DeviceApp = {
  label: string;
  packageName: string;
};

export const filterDeviceApps = (apps: DeviceApp[], query: string): DeviceApp[] => {
  const needle = query.trim().toLowerCase();
  return needle
    ? apps.filter((app) => `${app.label} ${app.packageName}`.toLowerCase().includes(needle))
    : apps;
};

export const deviceState = (): Promise<DeviceState> => invoke<DeviceState>('plugin:braindevice|state');
export const listDeviceApps = async (): Promise<DeviceApp[]> => {
  const result = await invoke<{ apps: DeviceApp[] }>('plugin:braindevice|apps');
  return result.apps;
};
export const launchDeviceApp = (packageName: string): Promise<void> =>
  invoke('plugin:braindevice|launchApp', { packageName });
export const openDeviceAppSettings = (packageName: string): Promise<void> =>
  invoke('plugin:braindevice|openAppSettings', { packageName });
export const requestOverlay = (): Promise<void> => invoke('plugin:braindevice|requestOverlay');
export const requestBatteryExemption = (): Promise<void> => invoke('plugin:braindevice|requestBatteryExemption');
export const requestAssistant = (): Promise<void> => invoke('plugin:braindevice|requestAssistant');
export const setBubble = (enabled: boolean): Promise<void> => invoke('plugin:braindevice|setBubble', { enabled });
export const setWakeListening = (enabled: boolean): Promise<void> => invoke('plugin:braindevice|setWakeListening', { enabled });
export const takeLaunchAction = (): Promise<{ action: string; phrase: string }> =>
  invoke<{ action: string; phrase: string }>('plugin:braindevice|takeLaunchAction');
