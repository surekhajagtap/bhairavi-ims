import Constants, { ExecutionEnvironment } from 'expo-constants';
import * as Notifications from 'expo-notifications';

import { api, unwrap } from '../../api/client';

export type PushSetup = 'registered' | 'expo-go' | 'denied' | 'failed';

/** Show alerts as a pop-up with sound even while the app is open. */
Notifications.setNotificationHandler({
  handleNotification: async () => ({ shouldShowBanner: true, shouldShowList: true, shouldPlaySound: true, shouldSetBadge: false }),
});

/**
 * NTF-01 Android push: asks permission, makes the "Alerts" channel and sends this phone's Firebase token to the
 * server (POST /devices). Expo Go cannot receive push on Android, so there it does nothing; the installed app built
 * with EAS (Phase 4 Step 4, needs the client's Expo and Firebase accounts) does.
 */
export async function registerForPush(): Promise<PushSetup> {
  if (Constants.executionEnvironment === ExecutionEnvironment.StoreClient) {
    return 'expo-go';
  }
  try {
    await Notifications.setNotificationChannelAsync('alerts', {
      name: 'Alerts',
      importance: Notifications.AndroidImportance.HIGH,
      sound: 'default',
    });
    const current = await Notifications.getPermissionsAsync();
    const status = current.granted ? 'granted' : (await Notifications.requestPermissionsAsync()).status;
    if (status !== 'granted') return 'denied';
    const token = await Notifications.getDevicePushTokenAsync();
    await unwrap(api.POST('/api/v1/devices', { body: { token: String(token.data), platform: 'ANDROID' } }));
    return 'registered';
  } catch {
    return 'failed';
  }
}
