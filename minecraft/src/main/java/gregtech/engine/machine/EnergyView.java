package gregtech.engine.machine;

/** Storage inspection does not grant access to the machine's packet gate. */
public interface EnergyView {
    long stored();

    long capacity();

    interface Output extends EnergyView {
        long packetSize();
    }

    /** Fuel processing may deposit a whole charge, but cannot drain or dispatch the stock. */
    interface Refill {
        long needed();

        boolean canGenerate(long energy);

        boolean generate(long energy);
    }
}
