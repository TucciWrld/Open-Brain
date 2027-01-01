import { invoke } from '@tauri-apps/api/core';

export type DeviceState = {
  overlayAllowed: boolean;
  batteryExempt: boolean;
  bubbleRunning: boolean;
  assistantAvailable: boolean;
  assistantHeld: boolean;
  wakeAvailable: boolean;
  wakeListening: boolean;
};

export const deviceState = (): Promise<DeviceState> => invoke<DeviceState>('plugin:braindevice|state');
export const requestOverlay = (): Promise<void> => invoke('plugin:braindevice|requestOverlay');
export const requestBatteryExemption = (): Promise<void> => invoke('plugin:braindevice|requestBatteryExemption');
export const requestAssistant = (): Promise<void> => invoke('plugin:braindevice|requestAssistant');
export const setBubble = (enabled: boolean): Promise<void> => invoke('plugin:braindevice|setBubble', { enabled });
export const setWakeListening = (enabled: boolean): Promise<void> => invoke('plugin:braindevice|setWakeListening', { enabled });
export const takeLaunchAction = (): Promise<{ action: string; phrase: string }> =>
  invoke<{ action: string; phrase: string }>('plugin:braindevice|takeLaunchAction');
