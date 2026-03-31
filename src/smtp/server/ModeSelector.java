package smtp.server;

import smtp.common.DeviceState;
import smtp.common.EnergyMode;

/**
 * Five-mode finite state machine.
 * Selects the correct energy delivery mode based on verified device state.
 *
 * This is the core novel logic of the invention:
 * a formally defined set of named states with precise trigger conditions.
 */
public class ModeSelector {

    public EnergyMode select(DeviceState state) {

        int     battery = state.battery;
        String  network = state.network;
        boolean roaming = state.roaming;

        // CRITICAL — battery nearly dead, absolute minimum transmission
        if (battery < 5) {
            return EnergyMode.CRITICAL;
        }

        // PREVIEW — very low battery OR on expensive roaming data
        if (battery < 10 || roaming) {
            return EnergyMode.PREVIEW;
        }

        // DEFER — low battery, send body only, queue attachment
        if (battery < 20) {
            return EnergyMode.DEFER;
        }

        // COMPRESS — moderate battery or weak signal, reduce size
        if (battery < 50 || "weak".equalsIgnoreCase(network)) {
            return EnergyMode.COMPRESS;
        }

        // FULL — good battery and good network, normal delivery
        return EnergyMode.FULL;
    }
}