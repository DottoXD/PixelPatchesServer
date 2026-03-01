package pw.dotto.pixelpatches.server;

import android.annotation.SuppressLint;
import android.os.PersistableBundle;
import android.telephony.CarrierConfigManager;
import android.util.Log;
import java.util.HashSet;
import java.util.Set;

public class PixelPatchesServer {
    private static final String TAG = "pw.dotto.pixelpatches";

    public static void main(String[] args) {
        try {
            if (args.length < 2) {
                System.out.println("Correct usage: PixelPatchesServer <subId> [get|set] [option] [value]");
                return;
            }

            int subId = Integer.parseInt(args[0]);
            Log.w(TAG, "Detected subscription ID: " + subId);

            if (subId <= 0) {
                subId = 1;
                Log.w(TAG, "Changed subscription ID to fallback value (1)");
            }

            String action = args[1];
            PersistableBundle bundle = getExistingConfig(subId);

            if (bundle == null) {
                System.out.println("Error; carrier config is null");
                return;
            }

            if ("get".equals(action)) {
                System.out.println(getState(bundle));
            } else if ("set".equals(action)) {
                if (args.length < 4) {
                    System.out.println(
                            "Correct usage: PixelPatchesServer <subId> set [5gnsa|5gsa|volte|vowifi|4gicon|signalinflate|crosssim] [true|false]");
                    return;
                }

                applyOption(bundle, args[2], Boolean.parseBoolean(args[3]));
                override(subId, bundle);
                Log.w(TAG, "Update successful; new state: " + getState(bundle));
                System.out.println(getState(bundle));
            }
        } catch (Exception e) {
            Log.e(TAG, "Critical error in PixelPatchesServer: " + e.getMessage());
            System.out.println("An unexpected exception occured; check logcat for more info");
        }
    }

    static Object getCarrierConfigService() throws Exception {
        @SuppressLint("PrivateApi")
        Class<?> smClz = Class.forName("android.os.ServiceManager");
        Object binder = smClz.getMethod("getService", String.class).invoke(null, "carrier_config");
        if (binder == null)
            throw new RuntimeException("Service carrier_config was not found");

        String descriptor = (String) binder.getClass().getMethod("getInterfaceDescriptor").invoke(binder);
        Class<?> stubClz = Class.forName(descriptor + "$Stub");

        return stubClz.getMethod("asInterface", Class.forName("android.os.IBinder")).invoke(null, binder);
    }

    static PersistableBundle getExistingConfig(int subId) throws Exception {
        Object svc = getCarrierConfigService();

        try {
            return (PersistableBundle) svc.getClass()
                    .getMethod("getConfigForSubId", int.class, String.class)
                    .invoke(svc, subId, "com.android.shell");
        } catch (NoSuchMethodException e) {
            return (PersistableBundle) svc.getClass()
                    .getMethod("getConfigForSubId", int.class)
                    .invoke(svc, subId);
        }
    }

    static void override(int subId, PersistableBundle bundle) throws Exception {
        Object svc = getCarrierConfigService();

        try {
            svc.getClass().getMethod("overrideConfig", int.class, PersistableBundle.class, boolean.class, String.class)
                    .invoke(svc, subId, bundle, false, "com.android.shell");
        } catch (NoSuchMethodException e) {
            svc.getClass().getMethod("overrideConfig", int.class, PersistableBundle.class, boolean.class)
                    .invoke(svc, subId, bundle, false);
        }
    }

    static void applyOption(PersistableBundle bundle, String option, boolean value) {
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
                bundle.putBoolean("inflate_signal_strength_bool", value);
                break;
            case "crosssim":
                bundle.putBoolean(CarrierConfigManager.KEY_CARRIER_CROSS_SIM_IMS_AVAILABLE_BOOL, value);
                bundle.putBoolean(CarrierConfigManager.KEY_ENABLE_CROSS_SIM_CALLING_ON_OPPORTUNISTIC_DATA_BOOL, value);
                break;
        }
    }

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

    static String getState(PersistableBundle bundle) {
        boolean nsa = false;
        boolean sa = false;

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
