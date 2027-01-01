import { useCallback, useEffect, useState } from 'react';
import { deviceState, requestAssistant, requestBatteryExemption, requestOverlay, setBubble, setWakeListening, type DeviceState } from '../lib/device';

const EMPTY: DeviceState = {
  overlayAllowed: false,
  batteryExempt: false,
  bubbleRunning: false,
  assistantAvailable: false,
  assistantHeld: false,
  wakeAvailable: false,
  wakeEnabled: false,
  wakeActive: false,
};

export function wakeStatusDetail(state: DeviceState): string {
  if (state.wakeEnabled && state.wakeActive) {
    return 'Microphone is active. Android shows its microphone indicator and ongoing notification.';
  }
  if (state.wakeEnabled) {
    return 'Enabled, but Android is not listening right now. It pauses while Brain is open or when Android suspends the service.';
  }
  if (state.wakeAvailable) {
    return 'Optional on-device speech recognition. Uses the microphone and more battery.';
  }
  return 'Requires Android 12+ with an on-device speech recognition service.';
}

export function PhoneDeviceSettings() {
  const [state, setState] = useState(EMPTY);
  const [error, setError] = useState('');
  const refresh = useCallback(async () => {
    try {
      setState(await deviceState());
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }, []);

  useEffect(() => {
    void refresh();
    const timer = window.setInterval(() => void refresh(), 1200);
    return () => window.clearInterval(timer);
  }, [refresh]);

  const run = async (action: () => Promise<void>) => {
    setError('');
    try {
      await action();
      await refresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  };

  return (
    <>
      <p className="jv-hint">These optional Android features keep Brain reachable outside the app. Android shows its own permission screens; you can turn each feature off here or in system settings.</p>
      <Card>
        <Row
          title="Draw over other apps"
          detail={state.overlayAllowed ? 'Allowed' : 'Needed for the floating Brain bubble'}
          action={state.overlayAllowed ? undefined : () => void run(requestOverlay)}
          actionLabel="Allow"
        />
        <Row
          title="Floating Brain bubble"
          detail={state.bubbleRunning ? 'On top of your other apps; tap it to open Brain or Pilot' : 'A draggable shortcut with Open Brain and Pilot controls'}
          action={() => void run(() => setBubble(!state.bubbleRunning))}
          actionLabel={state.bubbleRunning ? 'Turn off' : 'Turn on'}
          disabled={!state.overlayAllowed && !state.bubbleRunning}
        />
        <Row
          title="Allow background operation"
          detail={state.batteryExempt ? 'Battery optimization is not restricting Brain' : 'Android may pause background features to save battery'}
          action={state.batteryExempt ? undefined : () => void run(requestBatteryExemption)}
          actionLabel={state.batteryExempt ? 'Allowed' : 'Allow'}
        />
      </Card>
      <Card>
        <Row
          title="Default phone assistant"
          detail={state.assistantHeld ? 'Brain is your default assistant' : state.assistantAvailable ? 'Ask Android to make Brain your assistant' : 'This Android version does not support assistant selection'}
          action={state.assistantAvailable && !state.assistantHeld ? () => void run(requestAssistant) : undefined}
          actionLabel={state.assistantHeld ? 'Active' : 'Choose'}
          disabled={!state.assistantAvailable || state.assistantHeld}
        />
        <Row
          title="“Hey Brain” while the app is closed"
          detail={wakeStatusDetail(state)}
          action={() => void run(() => setWakeListening(!state.wakeEnabled))}
          actionLabel={state.wakeEnabled ? 'Turn off' : 'Turn on'}
          disabled={!state.wakeAvailable && !state.wakeEnabled}
        />
      </Card>
      {error && <p className="jv-hint" role="alert">{error}</p>}
      <p className="jv-hint">Background wake is off by default. When enabled, Android displays a microphone indicator and a persistent notification. Speech recognition stays on-device; Brain does not store ambient audio.</p>
    </>
  );
}

function Card({ children }: { children: React.ReactNode }) {
  return <div className="ps-card">{children}</div>;
}

function Row({ title, detail, action, actionLabel, disabled = false }: {
  title: string;
  detail: string;
  action?: () => void;
  actionLabel: string;
  disabled?: boolean;
}) {
  return (
    <div className="ps-row">
      <span><b>{title}</b><small>{detail}</small></span>
      {action && <button type="button" className="jv-reset" disabled={disabled} onClick={action}>{actionLabel}</button>}
    </div>
  );
}
