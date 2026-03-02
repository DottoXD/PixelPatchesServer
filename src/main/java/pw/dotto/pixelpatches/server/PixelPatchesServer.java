package pw.dotto.pixelpatches.server;

import android.annotation.SuppressLint;
import android.os.PersistableBundle;
import android.telephony.CarrierConfigManager;
import android.util.Log;
import java.util.HashSet;
import java.util.Set;

/**
 * PixelPatchesServer is a simple tool used to write changes to a carrier bundle given its active subscription's ID.
 * The tool currently supports changes about NR NSA, NR SA, VoLTE, VoWiFi, VoNR, 4G/LTE icons, signal bars inflation and cross SIM services.
 * Please do note that this must be ran with at least shell permissions as normal Android applications don't (and can't) have MODIFY_PHONE_STATE permissions.
 *
 * @author DottoXD
 * @version 0.0.1
 */
public class PixelPatchesServer {
    private static final String TAG = "pw.dotto.pixelpatches";

    public static void main(String[] args) {
        try {
            if (args.length < 2) {
                System.out.println("Correct usage: PixelPatchesServer <subId> [get|set] [option] [value]");
                return;
            }

            // A valid & active subscription ID from Telephony.
            int subId = Integer.parseInt(args[0]);
            Log.w(TAG, "Detected subscription ID: " + subId);

            // Fallback subscription ID for invalid IDs.
            if (subId <= 0) {
                subId = 1;
                Log.w(TAG, "Changed subscription ID to fallback value (1)");
            }

            String action = args[1];
            // Carrier bundle for the given subscription
            PersistableBundle bundle = getExistingConfig(subId);

            if (bundle == null) {
                System.out.println("Error; carrier config is null");
                return;
            }

            if ("get".equals(action)) {
                // Prints the bundle's PixelPatches state to stdout
                System.out.println(getState(bundle));
            } else if ("set".equals(action)) {
                if (args.length < 4) {
                    System.out.println(
                            "Correct usage: PixelPatchesServer <subId> set [5gnsa|5gsa|volte|vowifi|4gicon|signalinflate|crosssim] [true|false]");
                    return;
                }

                // Applies the requested change to the carrier bundle
                applyOption(bundle, args[2], Boolean.parseBoolean(args[3]));
                // Overrides the active carrier bundle
                override(subId, bundle);

                // Logs the bundle's PixelPatches state to both stdout and logcat
                Log.w(TAG, "Update successful; new state: " + getState(bundle));
                System.out.println(getState(bundle));
            }
        } catch (Exception e) {
            Log.e(TAG, "Critical error in PixelPatchesServer: " + e.getMessage());
            System.out.println("An unexpected exception occured; check logcat for more info");
        }
    }

    /**
     * Gets the carrier config Android service
     *
     * @return An object which should be the actual carrier config service.
     * @throws Exception If reflection fails.
     */
    static Object getCarrierConfigService() throws Exception {
        @SuppressLint("PrivateApi")
        Class<?> smClz = Class.forName("android.os.ServiceManager");
        // CarrierConfig's IBinder
        Object binder = smClz.getMethod("getService", String.class).invoke(null, "carrier_config");

        if (binder == null)
            throw new RuntimeException("Service carrier_config was not found");

        String descriptor = (String) binder.getClass().getMethod("getInterfaceDescriptor").invoke(binder);
        Class<?> stubClz = Class.forName(descriptor + "$Stub");

        return stubClz.getMethod("asInterface", Class.forName("android.os.IBinder")).invoke(null, binder);
    }

    /**
     * Gets the existing carrier bundle for the given subscription.
     *
     * @param subId A valid subscription ID.
     * @return A carrier bundle for the given subscription.
     * @throws Exception If reflection fails.
     */
    static PersistableBundle getExistingConfig(int subId) throws Exception {
        Object svc = getCarrierConfigService();

        try {
            // Old & broken method
            return (PersistableBundle) svc.getClass()
                    .getMethod("getConfigForSubId", int.class, String.class)
                    .invoke(svc, subId, "com.android.shell");
        } catch (NoSuchMethodException e) {
            // Newer & standard method
            return (PersistableBundle) svc.getClass()
                    .getMethod("getConfigForSubId", int.class)
                    .invoke(svc, subId);
        }
    }

    /**
     * Overrides the carrier bundle for the given subscription.
     *
     * @param subId A valid subscription ID.
     * @param bundle A carrier bundle.
     * @throws Exception If reflection (or the method's invocation) fails.
     */
    static void override(int subId, PersistableBundle bundle) throws Exception {
        Object svc = getCarrierConfigService();

        try {
            // Old & possibly broken method...
            svc.getClass().getMethod("overrideConfig", int.class, PersistableBundle.class, boolean.class, String.class)
                    .invoke(svc, subId, bundle, false, "com.android.shell");
        } catch (NoSuchMethodException e) {
            // Newer method
            // Persistence is set to false as Android 16+ straight up denies it
            svc.getClass().getMethod("overrideConfig", int.class, PersistableBundle.class, boolean.class)
                    .invoke(svc, subId, bundle, false);
        }
    }

    /**
     * Applies the requested changes (based on the option chosen by the user) to the given carrier bundle.
     *
     * @param bundle A carrier bundle.
     * @param option The option which shall be modified.
     * @param value A new boolean value of the option which shall be modified.
     */
    static void applyOption(PersistableBundle bundle, String option, boolean value) {
        // Current NR availabilities
        int[] currentNr = bundle.getIntArray(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY);
        if (currentNr == null)
            currentNr = new int[] { CarrierConfigManager.CARRIER_NR_AVAILABILITY_NSA,
                    CarrierConfigManager.CARRIER_NR_AVAILABILITY_SA };

        switch (option) {
            case "5gnsa":
                bundle.putIntArray(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY,
                        updateArray(currentNr, CarrierConfigManager.CARRIER_NR_AVAILABILITY_NSA, value));
                break;
            case "5gsa":
                bundle.putIntArray(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY,
                        updateArray(currentNr, CarrierConfigManager.CARRIER_NR_AVAILABILITY_SA, value));
                break;
            case "volte":
                bundle.putBoolean(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, value);
                break;
            case "vowifi":
                bundle.putBoolean(CarrierConfigManager.KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL, value);
                break;
            case "vonr":
                bundle.putBoolean(CarrierConfigManager.KEY_VONR_ENABLED_BOOL, value);
                bundle.putBoolean(CarrierConfigManager.KEY_VONR_SETTING_VISIBILITY_BOOL, value);
                break;
            case "4gicon":
                bundle.putBoolean(CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL, value);
                bundle.putBoolean(CarrierConfigManager.KEY_HIDE_LTE_PLUS_DATA_ICON_BOOL, !value);
                break;
            case "signalinflate":
                // CarrierConfigManager.KEY_INFLATE_SIGNAL_STRENGTH_BOOL
                bundle.putBoolean("inflate_signal_strength_bool", value);
                break;
            case "crosssim":
                bundle.putBoolean(CarrierConfigManager.KEY_CARRIER_CROSS_SIM_IMS_AVAILABLE_BOOL, value);
                bundle.putBoolean(CarrierConfigManager.KEY_ENABLE_CROSS_SIM_CALLING_ON_OPPORTUNISTIC_DATA_BOOL, value);
                break;
        }
    }

    /**
     * Adds or removes NR NSA/NR SA from the NR availabilities array.
     *
     * @param old The starting NR availabilities array.
     * @param target Either CarrierConfigManager.CARRIER_NR_AVAILABILITY_NSA or CarrierConfigManager.CARRIER_NR_AVAILABILITY_SA.
     * @param add If 'target' shall be added or removed (to 'old[]').
     * @return The updated array.
     */
    static int[] updateArray(int[] old, int target, boolean add) {
        Set<Integer> set = new HashSet<>();
        if (old != null) {
            for (int i : old)
                set.add(i);
        }

        if (add) {
            set.add(target);
        } else {
            set.remove(target);
        }

        int[] res = new int[set.size()];

        int i = 0;
        for (Integer n : set) {
            res[i++] = n;
        }

        return res;
    }

    /**
     * Returns a PixelPatches state based on the provided carrier bundle.
     * The state only contains the various params which can be changed through PixelPatches, such as NR NSA/NR SA availability...
     *
     * @param bundle A carrier bundle.
     * @return A string containing the PixelPatches state.
     */
    static String getState(PersistableBundle bundle) {
        boolean nsa = false;
        boolean sa = false;

        // NR capabilities array
        int[] nr = bundle.getIntArray(CarrierConfigManager.KEY_CARRIER_NR_AVAILABILITIES_INT_ARRAY);

        if (nr != null) {
            for (int m : nr) {
                if (m == CarrierConfigManager.CARRIER_NR_AVAILABILITY_NSA)
                    nsa = true;
                if (m == CarrierConfigManager.CARRIER_NR_AVAILABILITY_SA)
                    sa = true;
            }
        }

        return "{" + "\"nsa\":" + nsa + ",\"sa\":" + sa +
                ",\"volte\":" + bundle.getBoolean(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, false) +
                ",\"vowifi\":" + bundle.getBoolean(CarrierConfigManager.KEY_CARRIER_WFC_IMS_AVAILABLE_BOOL, false) +
                ",\"vonr\":" + bundle.getBoolean(CarrierConfigManager.KEY_VONR_ENABLED_BOOL, false) +
                ",\"4gicon\":" + bundle.getBoolean(CarrierConfigManager.KEY_SHOW_4G_FOR_LTE_DATA_ICON_BOOL, false) +
                ",\"crosssim\":"
                + bundle.getBoolean(CarrierConfigManager.KEY_CARRIER_CROSS_SIM_IMS_AVAILABLE_BOOL, false) +
                ",\"signalinflate\":" + bundle.getBoolean("inflate_signal_strength_bool", true) + "}";
    }
}
